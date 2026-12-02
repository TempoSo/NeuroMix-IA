"""
Compara la salida real del motor (tools/RealMusicProbe) contra la pista original.

Uso:
    python tools/audio_compare.py build/real

Lee build/real/orig.npy (float32 estéreo) y build/real/out-*.f32, y mide:
  - desafinado global en cents (correlación de espectros en escala log)
  - desviación del espectro medio por bandas de 1/3 de octava
  - peso de agudos, planitud espectral (aspereza)
  - contraste de ataques (si se emborronan, baja)
  - rizado a la frecuencia de hop del WSOLA (57,4 Hz)
  - clics, recortes y nivel
"""

import glob
import os
import sys

import numpy as np

SR = 44100
# Ventana 1536 y hop 384 (solape del 75 %): el rizado del WSOLA aparece a
# 44100/384 = 114,8 Hz, no a 57,4.
HOP = 384
RIPPLE = SR / HOP


def load_f32(path):
    a = np.fromfile(path, dtype="<f4")
    return a.reshape(-1, 2)


def stft(x, n=4096, hop=2048):
    if len(x) < n:
        x = np.pad(x, (0, n - len(x)))
    k = 1 + (len(x) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    return np.fft.rfft(x[idx] * np.hanning(n), axis=1)


def ltas(x, n=4096, hop=2048):
    X = stft(x, n, hop)
    return (np.abs(X) ** 2).mean(axis=0), np.fft.rfftfreq(n, 1.0 / SR)


def tuning_shift(ref_db, ref_f, test_db, test_f, lo=150, hi=4000):
    """Desplazamiento global en cents que mejor alinea los dos espectros."""
    grid = np.arange(np.log2(lo), np.log2(hi), 5 / 1200.0)

    def prep(db, f):
        v = np.interp(grid, np.log2(f[1:]), db[1:])
        # quita la forma lenta para comparar posiciones de picos, no el balance
        k = 81
        base = np.convolve(np.pad(v, k // 2, mode="edge"), np.ones(k) / k, mode="valid")
        return v - base[: len(v)]

    r = prep(ref_db, ref_f)
    t = prep(test_db, test_f)
    best_s, best_c = 0.0, -2.0
    for s in np.arange(-600, 601, 2.0):          # cents
        sh = np.interp(grid - s / 1200.0, grid, t)
        m = (grid > np.log2(lo) + 0.2) & (grid < np.log2(hi) - 0.2)
        a, b = r[m], sh[m]
        c = float(np.dot(a, b) / (np.linalg.norm(a) * np.linalg.norm(b) + 1e-20))
        if c > best_c:
            best_c, best_s = c, s
    return best_s, best_c


def hf_db(db, f):
    """Cuanto hay por encima de 4 kHz respecto a la banda de 0,5-4 kHz, en dB.

    El tanto por ciento no vale con material muy grave: esta pista tiene todo
    lo que pasa de 4 kHz unos 45 dB por debajo de los graves, asi que el ratio
    da 0,0 % en todas las pasadas. En dB se ve si el motor anade agudos.
    """
    pw = 10 ** (db / 10)
    hi = pw[f >= 4000].sum()
    mid = pw[(f >= 500) & (f < 4000)].sum()
    return 10 * np.log10(hi / (mid + 1e-20) + 1e-20)


def third_octaves(db, f, lo=100, hi=8000):
    centers = 1000 * 2 ** (np.arange(-20, 20) / 3.0)
    centers = centers[(centers >= lo) & (centers <= hi)]
    out = []
    for c in centers:
        m = (f >= c * 2 ** (-1 / 6.0)) & (f <= c * 2 ** (1 / 6.0))
        out.append(10 * np.log10(np.mean(10 ** (db[m] / 10)) + 1e-20) if m.any() else -120)
    return np.array(out)


def attack_contrast(x, sr=SR):
    n, hop = 1024, 256
    X = np.abs(stft(x, n, hop))
    flux = np.maximum(0.0, np.diff(X, axis=0)).sum(axis=1)
    if len(flux) < 32:
        return 0.0
    fps = sr / hop
    win = max(3, int(0.05 * fps))
    med = np.median(flux)
    vals = []
    for i in range(win + 1, len(flux) - 1):
        if flux[i] > med * 2 and flux[i] >= flux[i - 1] and flux[i] > flux[i + 1]:
            vals.append(flux[i] / (np.median(flux[i - win:i]) + 1e-9))
    return float(np.median(vals)) if vals else 0.0


def ripple(x, sr=SR):
    n, hop = 1024, 256
    X = np.abs(stft(x, n, hop))
    env = np.sqrt((X ** 2).sum(axis=1) + 1e-20)
    env = env - env.mean()
    if len(env) < 64:
        return 0.0
    fps = sr / hop
    spec = np.abs(np.fft.rfft(env * np.hanning(len(env)), 16384))
    fr = np.fft.rfftfreq(16384, 1.0 / fps)
    i = int(np.argmin(np.abs(fr - RIPPLE)))
    band = (fr > RIPPLE * 0.4) & (fr < RIPPLE * 1.6)
    return float(20 * np.log10((spec[max(0, i - 2):i + 3].max() + 1e-12) /
                                (np.median(spec[band]) + 1e-12)))


def clicks(x, sr=SR):
    if x.ndim > 1:
        x = x.mean(axis=1)
    d = np.abs(np.diff(x, n=2))
    hop, n = int(0.01 * sr), 441
    k = 1 + (len(d) - n) // hop
    idx = np.arange(n)[None, :] + hop * np.arange(k)[:, None]
    pk = d[idx].max(axis=1)
    med = np.median(pk) + 1e-9
    return int(np.sum(pk > med * 12))


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "build/real"
    orig = np.load(os.path.join(root, "orig.npy"))
    xo = orig.mean(axis=1)
    dbo, f = ltas(xo)
    dbo = 10 * np.log10(dbo + 1e-20)
    bands_o = third_octaves(dbo, f)
    hf_ratio_o = float(hf_db(dbo, f))

    print(f"{'pasada':<14} {'cents':>7} {'espectro':>9} {'brillo':>7} {'planitud':>9} "
          f"{'ataques':>8} {'rizado':>7} {'clics':>5} {'rms':>6}")
    print(f"{'original':<14} {0:7.1f} {0:9.2f} {hf_ratio_o:7.1f} "
          f"{'':9} {attack_contrast(xo):8.2f} {ripple(xo):7.1f} "
          f"{clicks(xo):5d} {20*np.log10(np.sqrt(np.mean(xo**2))+1e-12):6.1f}")

    for path in sorted(glob.glob(os.path.join(root, "out-*.f32"))):
        tag = os.path.basename(path)[4:-4]
        x = load_f32(path).mean(axis=1)
        db, f2 = ltas(x)
        db = 10 * np.log10(db + 1e-20)
        shift, corr = tuning_shift(dbo, f, db, f2)
        bands = third_octaves(db, f2)
        n = min(len(bands), len(bands_o))
        dev = float(np.mean(np.abs(bands[:n] - bands_o[:n])))
        hf = float(hf_db(db, f2))
        pw = 10 ** (db / 10)
        flat = float(10 * np.log10(np.exp(np.mean(np.log(pw + 1e-20))) / (np.mean(pw) + 1e-20)))
        rms = 20 * np.log10(np.sqrt(np.mean(x ** 2)) + 1e-12)
        print(f"{tag:<14} {shift:7.1f} {dev:9.2f} {hf:7.1f} {flat:9.1f} "
              f"{attack_contrast(x):8.2f} {ripple(x):7.1f} {clicks(x):5d} {rms:6.1f}")


if __name__ == "__main__":
    main()
