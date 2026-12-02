"""
Kit de escucha para decidir si merece la pena portar el vocoder de fase a Java.

Toma cada pista que se le pase, elige el tramo de 10 s mas percusivo (que es
donde el WSOLA sufre: empalma trozos de onda cada 8,7 ms) y escribe, todo al
mismo nivel:

  01_original      el tramo tal cual, sin motor
  02_wsola_080     motor actual de NeuroMix, -20 %
  03_pv_080        vocoder de fase (prototipo Python), -20 %
  04_wsola_120     motor actual, +20 %
  05_pv_120        vocoder de fase, +20 %

El WSOLA no se reimplementa aqui: se corta el tramo a .nmx y se pasa por el
motor Java de verdad (tools/RealMusicProbe.java), para que el WAV de escucha
sea exactamente lo que suena en el movil.

Uso:
    python tools/listen_kit.py build/kit2 pista1.mp3 pista2.wav

Requiere las clases del motor compiladas en build/realcls (ver build.ps1 o el
comando javac de replica/build-log.md).
"""

import io
import os
import struct
import subprocess
import sys
import wave
import zipfile

import numpy as np

SR = 44100
DUR = 10.0
CLS = os.path.join("build", "realcls")
MAGIC = 0x4E4D5831


def decode(path):
    import miniaudio

    dec = miniaudio.decode_file(
        path,
        output_format=miniaudio.SampleFormat.FLOAT32,
        nchannels=2,
        sample_rate=SR,
    )
    x = np.array(dec.samples, dtype=np.float32)
    if dec.nchannels == 1:
        x = np.stack([x, x], axis=1)
    else:
        x = x.reshape(-1, dec.nchannels)[:, :2]
    return x


def flux(y, n=1024, hop=256):
    k = 1 + (len(y) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    X = np.abs(np.fft.rfft(y[idx] * np.hanning(n), axis=1))
    return np.maximum(0.0, np.diff(X, axis=0)).sum(axis=1)


def pick(x, dur, start=10.0, limit=40.0):
    """Inicio del tramo de `dur` s con mas ataques, sin entrar en silencio.

    Se salta la intro (los primeros segundos suelen ser cuenta o entrada) y se
    exige que el tramo este en la mitad alta de volumen de la pista.
    """
    mono = x.mean(axis=1)
    f = flux(mono)
    fps = SR / 256.0
    win = int(dur * fps)
    step = int(0.5 * fps)
    rms = np.sqrt(np.convolve(mono ** 2, np.ones(2048) / 2048.0, mode="same"))[::2048]
    rms_fps = SR / 2048.0
    loud = np.percentile(rms, 70)
    best, at = -1.0, start
    for s in range(int(start * fps), int(limit * fps), step):
        if s + win > len(f):
            break
        if rms[min(len(rms) - 1, int(s / fps * rms_fps))] < loud * 0.6:
            continue
        v = float(f[s:s + win].mean())
        if v > best:
            best, at = v, s / fps
    return at


def write_nmx(path, x):
    pcm = np.clip(x, -1.0, 1.0)
    pcm = (pcm * 32767.0).astype("<i2")
    with open(path, "wb") as f:
        f.write(struct.pack(">iiiq", MAGIC, SR, 2, len(pcm)))
        f.write(pcm.tobytes())


def read_f32(path):
    return np.fromfile(path, dtype="<f4").reshape(-1, 2)


def write_wav(path, data, fade=0.02):
    y = np.array(data, dtype=np.float64, copy=True)
    n = int(fade * SR)
    if len(y) > 2 * n:
        ramp = np.linspace(0.0, 1.0, n)[:, None]
        y[:n] *= ramp
        y[-n:] *= ramp[::-1]
    target = 10.0 ** (-20.0 / 20.0)
    rms = float(np.sqrt((y ** 2).mean())) + 1e-12
    y *= target / rms
    peak = float(np.abs(y).max()) + 1e-12
    if peak > 10.0 ** (-1.0 / 20.0):
        y *= 10.0 ** (-1.0 / 20.0) / peak
    pcm = (np.clip(y, -1.0, 1.0) * 32767.0).astype("<i2")
    with wave.open(path, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())


def render_wsola(nmx, prefix, steps):
    """Pasa el motor Java por el tramo y devuelve {step: f32}."""
    cmd = ["java", "-cp", CLS, "com.neuromix.ai.RealMusicProbe", nmx, prefix,
           ",".join(f"{s:.2f}" for s in steps)]
    subprocess.run(cmd, check=True, capture_output=True)
    return {s: read_f32(f"{prefix}-{s:.2f}.f32") for s in steps}


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1
    out_dir = sys.argv[1]
    sources = sys.argv[2:]
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import pv_probe

    os.makedirs(out_dir, exist_ok=True)
    notes = [
        "Kit de escucha: motor actual (WSOLA) contra vocoder de fase.",
        "",
        "Mismo tramo de la misma pista, cinco versiones. Todo al mismo nivel",
        "(-20 dBFS de RMS) y con 20 ms de fundido para que el corte no haga clic.",
        "El WSOLA es el motor Java real de la app; el vocoder es el prototipo",
        "de tools/pv_probe.py, todavia sin portar.",
        "",
        "  01_<pista>_original    sin motor, referencia",
        "  02_<pista>_wsola_080   motor actual, -20 %",
        "  03_<pista>_pv_080      vocoder de fase, -20 %",
        "  04_<pista>_wsola_120   motor actual, +20 %",
        "  05_<pista>_pv_120      vocoder de fase, +20 %",
        "",
        "Que escuchar: la cola de los platos, las voces largas y el bajo.",
        "El WSOLA repite trozos de onda cada 8,7 ms (el 'agua en el altavoz');",
        "el vocoder mueve la fase de cada parcial y no repite nada, pero puede",
        "suavizar los ataques. Si el 03 suena claramente mejor que el 02, se",
        "porta. Si suena embarrado, el WSOLA se queda y cerramos fase 3.",
        "",
        "Tramos:",
    ]

    n = int(DUR * SR)
    for src in sources:
        name = os.path.splitext(os.path.basename(src))[0]
        name = "".join(c if c.isalnum() or c in "-_" else "_" for c in name)
        name = (name[-24:] if len(name) > 24 else name).strip("_")
        x = decode(src)
        t0 = pick(x, DUR)
        seg = x[int(t0 * SR):int(t0 * SR) + n]
        print(f"{name}: tramo en {int(t0 // 60)}:{t0 % 60:04.1f} de la pista")

        nmx = os.path.join(out_dir, f"_{name}.nmx")
        write_nmx(nmx, seg)
        ws = render_wsola(nmx, os.path.join(out_dir, f"_{name}"), (1.2, 0.8))

        write_wav(os.path.join(out_dir, f"01_{name}_original.wav"), seg)
        for step, tag in ((0.8, "080"), (1.2, "120")):
            write_wav(os.path.join(out_dir, f"0{2 if step == 0.8 else 4}_{name}_wsola_{tag}.wav"),
                      ws[step][:int(len(seg) / step)])
            pv = pv_probe.stretch(seg.astype(np.float64), step, "lock+att")
            pv = pv[:int(len(seg) / step)]
            write_wav(os.path.join(out_dir, f"0{3 if step == 0.8 else 5}_{name}_pv_{tag}.wav"), pv)
            print(f"   {step:.2f} listo")
        notes.append(f"  {name}: minuto {int(t0 // 60)}:{t0 % 60:04.1f}")

    io.open(os.path.join(out_dir, "LEEME.txt"), "w",
            encoding="utf-8", newline="\n").write("\n".join(notes) + "\n")

    zip_path = os.path.join(os.path.dirname(out_dir.rstrip("\\/")),
                            os.path.basename(out_dir.rstrip("\\/")) + ".zip")
    with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(os.listdir(out_dir)):
            if f.endswith((".wav", ".txt")):
                z.write(os.path.join(out_dir, f), f)
    print("kit en", out_dir)
    print("zip:", zip_path, round(os.path.getsize(zip_path) / 1e6, 1), "MB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
