"""
Analiza una grabacion real (pantalla + audio) de NeuroMix para medir la calidad
del time-stretch sin depender del oido.

Uso:
    python tools/audio_probe.py <archivo> [--timeline archivo.txt]

Mide, por tramo:
  - nivel (rms, pico, crest) y huecos (posibles underruns), con marcas de tiempo
  - clics: saltos bruscos de muestra (artefactos de empalme)
  - tono: f0 por autocorrelacion (mediana y dispersion en cents)
  - tonalidad: croma y mejor transposicion contra el tramo a 0% de la misma pista
  - ataques: numero por segundo y dispersion de su fuerza (arrastre)
  - rizado a la frecuencia de hop del WSOLA (57,4 Hz): si el motor deja costura,
    aparece un pico estrecho ahi y no en el tramo a 0%

La linea de tiempo va como "segundo_inicio segundo_fin etiqueta" por linea.
No escribe nada: solo imprime.
"""

import sys
import numpy as np

SR = 44100
HOP = 768                 # hop del Wsola; el rizado cae en SR/HOP
RIPPLE = SR / HOP


def load(path):
    import miniaudio

    dec = miniaudio.decode_file(
        path,
        output_format=miniaudio.SampleFormat.FLOAT32,
        nchannels=1,
        sample_rate=SR,
    )
    x = np.array(dec.samples, dtype=np.float32)
    if dec.nchannels > 1:
        x = x.reshape(-1, dec.nchannels).mean(axis=1)
    return x


def db(v):
    return 20.0 * np.log10(max(1e-12, v))


def stft_mag(x, n=2048, hop=512):
    if len(x) < n:
        x = np.pad(x, (0, n - len(x)))
    frames = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(frames)[:, None]
    return np.abs(np.fft.rfft(x[idx] * np.hanning(n), axis=1)).astype(np.float32)


def frames_rms(x, hop, n):
    if len(x) < n:
        return np.array([np.sqrt(np.mean(x ** 2) + 1e-20)])
    k = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    return np.sqrt(np.mean(x[idx] ** 2, axis=1) + 1e-20)


def f0_autocorr(x, sr):
    """f0 por autocorrelacion con refinado parabolico; mediana y dispersion."""
    n = 4096
    hop = 2048
    lo, hi = int(sr / 500), int(sr / 55)
    vals = []
    for a in range(0, max(1, len(x) - n), hop):
        fr = x[a:a + n].astype(np.float64)
        fr = fr - fr.mean()
        e = np.dot(fr, fr)
        if e < 1e-6:
            continue
        ac = np.correlate(fr, fr, mode="full")[n - 1:]
        ac = ac / ac[0]
        seg = ac[lo:hi]
        if len(seg) < 5:
            continue
        i = int(np.argmax(seg)) + lo
        if ac[i] < 0.3:
            continue
        if 0 < i < len(ac) - 1:
            y0, y1, y2 = ac[i - 1], ac[i], ac[i + 1]
            den = y0 - 2 * y1 + y2
            off = 0.5 * (y0 - y2) / den if abs(den) > 1e-12 else 0.0
        else:
            off = 0.0
        lag = i + off
        if lag > 0:
            vals.append(sr / lag)
    if not vals:
        return 0.0, 0.0
    v = np.array(vals)
    med = float(np.median(v))
    q1, q3 = np.percentile(v, [25, 75])
    cents = 1200 * np.log2(max(1e-9, q3) / max(1e-9, q1)) / 2
    return med, float(cents)


def chroma_vec(mag, freqs):
    sel = (freqs >= 80) & (freqs <= 3000)
    p = (mag[:, sel] ** 2).mean(axis=0)
    f = freqs[sel]
    pc = (np.round(12 * np.log2(f / 440.0)) % 12).astype(int)
    ch = np.zeros(12)
    for i in range(12):
        m = pc == i
        if m.any():
            ch[i] = p[m].sum()
    return ch / (ch.sum() + 1e-20)


def onsets(mag, fps):
    flux = np.maximum(0.0, np.diff(mag, axis=0)).sum(axis=1)
    if len(flux) < 10:
        return 0.0, 0.0
    thr = np.median(flux) * 2.0
    peaks, gap = [], int(0.12 * fps)
    for i in range(1, len(flux) - 1):
        if flux[i] > thr and flux[i] >= flux[i - 1] and flux[i] > flux[i + 1]:
            if not peaks or i - peaks[-1] >= gap:
                peaks.append(i)
    if not peaks:
        return 0.0, 0.0
    amp = np.array([flux[i] for i in peaks])
    return len(peaks) / (len(flux) / fps), float(np.std(amp) / (np.mean(amp) + 1e-20))


def gap_list(x, sr):
    """Huecos de nivel muy bajo (posible underrun) con sus tiempos."""
    r = frames_rms(x, int(0.005 * sr), int(0.010 * sr))
    ref = np.percentile(r, 80)
    quiet = r < ref * 0.03
    out, cur = [], 0
    for i, q in enumerate(quiet):
        if q:
            cur += 1
            continue
        if cur >= 4:          # 20 ms o mas
            out.append((i - cur, cur * 5))
        cur = 0
    if cur >= 4:
        out.append((len(quiet) - cur, cur * 5))
    return out


def clicks(x, sr):
    """Saltos bruscos: pico de la segunda diferencia muy por encima del fondo."""
    d = np.abs(np.diff(x.astype(np.float32), n=2))
    hop, n = int(0.01 * sr), 441
    if len(d) < n:
        return []
    k = 1 + (len(d) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    pk = d[idx].max(axis=1)
    med = np.median(pk) + 1e-9
    hits = np.where(pk > med * 12)[0]
    return [(int(h * hop / sr * 1000), float(pk[h] / med)) for h in hits if pk[h] > 0.02]


def ripple(x, sr):
    """Rizado del nivel a la frecuencia de hop (57,4 Hz) frente a su entorno."""
    n, hop = 1024, 256
    mag = stft_mag(x, n, hop)
    env = np.sqrt((mag ** 2).sum(axis=1) + 1e-20)
    env = env - env.mean()
    if len(env) < 64:
        return 0.0
    fps = sr / hop
    spec = np.abs(np.fft.rfft(env * np.hanning(len(env)), 8192))
    fr = np.fft.rfftfreq(8192, 1.0 / fps)
    band = (fr > 30) & (fr < 90)
    if not band.any():
        return 0.0
    i = int(np.argmin(np.abs(fr - RIPPLE)))
    win = slice(max(0, i - 2), i + 3)
    local = spec[band]
    peak = float(spec[win].max())
    base = float(np.median(local))
    return 20 * np.log10((peak + 1e-12) / (base + 1e-12))


def analyze(x, sr, label, t0, t1, ref_chroma):
    a, b = int(t0 * sr), min(len(x), int(t1 * sr))
    seg = x[a:b]
    if len(seg) < sr // 2:
        print(f"{label:<24} tramo demasiado corto")
        return None
    rms = float(np.sqrt(np.mean(seg ** 2) + 1e-20))
    peak = float(np.max(np.abs(seg)))
    g = gap_list(seg, sr)
    cl = clicks(seg, sr)
    mag = stft_mag(seg)
    freqs = np.fft.rfftfreq(2048, 1.0 / sr)
    fps = sr / 512.0
    rate, cv = onsets(mag, fps)
    f0, cents = f0_autocorr(seg, sr)
    ch = chroma_vec(mag, freqs)
    rip = ripple(seg, sr)

    shift, sim = 0, 0.0
    if ref_chroma is not None:
        best = (-99, -1.0)
        for k in range(-6, 7):
            c = np.roll(ref_chroma, k)
            s = float(np.dot(c, ch) / (np.linalg.norm(c) * np.linalg.norm(ch) + 1e-20))
            if s > best[1]:
                best = (k, s)
        shift, sim = best

    print(f"{label:<24} {len(seg)/sr:5.1f}s  rms {db(rms):6.1f}  pico {db(peak):6.1f}  "
          f"crest {db(peak)-db(rms):4.1f}  f0 {f0:6.1f}Hz +-{cents:4.1f}c  "
          f"ataques {rate:4.2f}/s cv {cv:4.2f}  huecos {len(g):3d}  "
          f"clics {len(cl):3d}  rizado {rip:5.1f}dB")
    if g:
        g = sorted(g, key=lambda t: -t[1])[:3]
        print("      huecos: " + ", ".join(f"{t/1000:.2f}s({d}ms)" for t, d in g))
    if cl:
        print("      clics: " + ", ".join(f"{t/1000:.2f}s({r:.0f}x)" for t, r in cl[:5]))
    return dict(label=label, f0=f0, cents=cents, chroma=ch, shift=shift, sim=sim,
                rms=rms, clip=int(np.sum(np.abs(seg) >= 0.999)))


def main():
    path = sys.argv[1]
    x = load(path)
    print(f"audio: {len(x)/44100:.1f} s, pico {db(np.max(np.abs(x))):.1f} dBFS\n")
    segs = [
        (0.0, 6.0, "Beso 0%"),
        (7.0, 30.0, "Beso -8%"),
        (31.0, 42.0, "Beso +8%"),
        (43.0, 57.0, "Beso +20%"),
        (74.0, 86.0, "Catchit 0%"),
        (87.0, 107.0, "Catchit -7.5%"),
        (108.0, 127.0, "Catchit +13..20%"),
        (128.0, 160.0, "Catchit -20%"),
        (161.0, 186.0, "Catchit +20%"),
    ]
    rows, ref, ref_song = [], None, None
    for t0, t1, label in segs:
        song = label.split()[0]
        if song != ref_song:
            ref, ref_song = None, song
        row = analyze(x, 44100, label, t0, t1, ref)
        if row is None:
            continue
        if ref is None:
            ref = row["chroma"]
        rows.append(row)

    print("\nContra el tramo a 0% de la misma pista (tono y tonalidad):")
    bases = {}
    for r in rows:
        bases.setdefault(r["label"].split()[0], r)
    for r in rows:
        b = bases[r["label"].split()[0]]
        if r is b:
            continue
        cents = 1200 * np.log2(r["f0"] / b["f0"]) if b["f0"] > 0 and r["f0"] > 0 else 0
        print(f"  {r['label']:<24} f0 {cents:+6.1f} cents  croma {r['sim']:.2f}  "
              f"giro {r['shift']:+d} semitonos")


if __name__ == "__main__":
    main()
