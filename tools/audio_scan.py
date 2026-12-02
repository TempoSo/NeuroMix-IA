"""
Escanea una grabacion real de la app moviendo el tempo y saca, ventana a
ventana, lo que delata al motor:

  - rizado en 57,4 y 114,8 Hz: las dos frecuencias de hop posibles (solape del
    50 % y del 75 %). Un pico alto dice que esa version del motor modula la
    envolvente al ritmo del hop, que es el timbre metalico.
  - brillo: energia por encima de 4 kHz respecto a 0,5-4 kHz, en dB.
  - ataques: contraste de los transitorios (si el estirado los emborrona, baja).
  - clics y huecos.

Uso:
    python tools/audio_scan.py <archivo> [inicio] [fin]
"""

import sys

import miniaudio
import numpy as np

SR = 44100
RIP_OLD = SR / 768.0     # 57,4 Hz: hop del solape al 50 %
RIP_NEW = SR / 384.0     # 114,8 Hz: hop del solape al 75 %


def load(path):
    chunks = [bytes(b) for b in miniaudio.stream_file(
        path, output_format=miniaudio.SampleFormat.SIGNED16,
        nchannels=2, sample_rate=SR)]
    a = np.frombuffer(b"".join(chunks), dtype="<i2")
    return a.astype(np.float32).reshape(-1, 2) / 32768.0


def env_ripple(x, rate, n=512, hop=64, lo=4000, hi=12000):
    """Cuanto sobresale la envolvente en `rate` Hz sobre su propio fondo.

    Se mira solo la banda de 4 a 12 kHz: el rizado del motor se ve ahi, y en la
    mezcla completa el fondo musical ya tiene energia en esas frecuencias, que
    es lo que impedia distinguir una version del motor de la otra. Con hop de
    64 muestras la envolvente llega hasta 344 Hz, suficiente para ver tambien el
    hop de 192 frames (229,7 Hz) si algun dia se prueba.
    """
    if len(x) < n + hop * 8:
        return 0.0
    k = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    X = np.abs(np.fft.rfft(x[idx] * np.hanning(n), axis=1))
    f = np.fft.rfftfreq(n, 1.0 / SR)
    band = (f >= lo) & (f <= hi)
    env = np.sqrt((X[:, band] ** 2).sum(axis=1) + 1e-20)
    env = env - env.mean()
    fps = SR / hop
    spec = np.abs(np.fft.rfft(env * np.hanning(len(env)), 16384))
    fr = np.fft.rfftfreq(16384, 1.0 / fps)
    i = int(np.argmin(np.abs(fr - rate)))
    band = (fr > rate * 0.4) & (fr < rate * 1.6)
    return 20 * np.log10((spec[max(0, i - 2):i + 3].max() + 1e-12) /
                         (np.median(spec[band]) + 1e-12))


def hf_db(x, n=4096, hop=2048):
    k = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    X = np.abs(np.fft.rfft(x[idx] * np.hanning(n), axis=1))
    p = (X ** 2).mean(axis=0)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    hi = p[f >= 4000].sum()
    mid = p[(f >= 500) & (f < 4000)].sum()
    return 10 * np.log10(hi / (mid + 1e-20) + 1e-20)


def attack_contrast(x, n=1024, hop=256):
    k = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    X = np.abs(np.fft.rfft(x[idx] * np.hanning(n), axis=1))
    flux = np.maximum(0.0, np.diff(X, axis=0)).sum(axis=1)
    if len(flux) < 32:
        return 0.0
    med = np.median(flux)
    vals = []
    win = max(3, int(0.05 * SR / hop))
    for i in range(win + 1, len(flux) - 1):
        if flux[i] > med * 2 and flux[i] >= flux[i - 1] and flux[i] > flux[i + 1]:
            vals.append(flux[i] / (np.median(flux[i - win:i]) + 1e-9))
    return float(np.median(vals)) if vals else 0.0


def clicks(x, n=441, hop=441):
    m = x.mean(axis=1)
    d = np.abs(np.diff(m, n=2))
    k = 1 + (len(d) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    pk = d[idx].max(axis=1)
    return int(np.sum(pk > (np.median(pk) + 1e-9) * 12))


def main():
    path = sys.argv[1]
    t0 = float(sys.argv[2]) if len(sys.argv) > 2 else 0.0
    t1 = float(sys.argv[3]) if len(sys.argv) > 3 else 1e9
    x = load(path)
    lo = int(t0 * SR)
    hi = min(len(x), int(t1 * SR))
    x = x[lo:hi]
    print(f"{len(x)/SR:6.1f} s analizados de {path.split(chr(92))[-1]}")
    print(f"{'t':>7} {'rms':>6} {'riz57':>6} {'riz115':>7} "
          f"{'brillo':>7} {'ataques':>8} {'clics':>5}")

    win, hop = 8 * SR, 4 * SR
    for s in range(0, max(1, len(x) - win + 1), hop):
        seg = x[s:s + win]
        m = seg.mean(axis=1)
        print(f"{t0 + s / SR:7.1f} "
              f"{20*np.log10(np.sqrt(np.mean(m**2))+1e-12):6.1f} "
              f"{env_ripple(m, RIP_OLD):6.1f} {env_ripple(m, RIP_NEW):7.1f} "
              f"{hf_db(m):7.1f} {attack_contrast(m):8.2f} {clicks(seg):5d}")
    if len(x) > win:
        print(f"{'total':>7} {20*np.log10(np.sqrt(np.mean(x.mean(axis=1)**2))+1e-12):6.1f} "
              f"{env_ripple(x.mean(axis=1), RIP_OLD):6.1f} "
              f"{env_ripple(x.mean(axis=1), RIP_NEW):7.1f} "
              f"{hf_db(x.mean(axis=1)):7.1f} {attack_contrast(x.mean(axis=1)):8.2f} "
              f"{clicks(x):5d}")


if __name__ == "__main__":
    main()
