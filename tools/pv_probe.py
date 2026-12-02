"""
Prototipo en Python de vocoder de fase con bloqueo de fase por pico
(Laroche y Dolson, 1999) para comparar con el WSOLA del motor antes de
portar nada a Java.

La idea: en vez de cortar y pegar trozos de la senal (WSOLA), se pasa cada
ventana por una FFT, se mueve la fase de cada parcial para que la frecuencia
se mantenga y se vuelve al dominio del tiempo con solape. Asi no hay empalmes
que saltar y el contenido sostenido deja de sonar a grano. El precio clasico es
que emborrona los ataques, y por eso se detectan y se resetea la fase justo en
ellos.

Uso:
    python tools/pv_probe.py <entrada.f32> <prefijo> <step,step,...>
"""

import sys

import numpy as np

SR = 44100
N = 2048
HA = N // 4


def princarg(x):
    return (x + np.pi) % (2.0 * np.pi) - np.pi


def peaks(mag, thresh_db=-70.0, min_bins=2):
    """Indices of spectral peaks simple: local maxima above the floor."""
    floor = mag.max() * 10.0 ** (thresh_db / 20.0)
    idx = []
    for k in range(1, len(mag) - 1):
        if mag[k] >= mag[k - 1] and mag[k] > mag[k + 1] and mag[k] > floor:
            idx.append(k)
    if not idx:
        return np.array([0])
    return np.array(idx)


def stretch(x, step):
    """x: (frames, 2) float. Devuelve (frames, 2); step = fuente por salida."""
    hs = int(round(HA / step))
    win = np.hanning(N)
    n_out = int(len(x) / step) + 2 * N
    out = np.zeros((n_out, 2), np.float64)
    norm = np.zeros(n_out, np.float64)
    prev_phase = np.zeros((N // 2 + 1, 2))
    acc = np.zeros((N // 2 + 1, 2))
    expected = 2.0 * np.pi * np.arange(N // 2 + 1) * HA / N
    prev_rms = 0.0
    pos, dst = 0, 0
    while pos + N <= len(x):
        frame = x[pos:pos + N] * win[:, None]
        spec = np.fft.rfft(frame, axis=0)
        mag = np.abs(spec)
        phase = np.angle(spec)

        # Ataque: la fase se reinicia, si no el golpe se deshace.
        rms = float(np.sqrt(np.mean(frame ** 2)))
        reset = rms > prev_rms * 1.6 and rms > 1e-3
        prev_rms = rms

        dphi = princarg(phase - prev_phase - expected[:, None])
        true_freq = expected[:, None] + dphi / HA
        prev_phase = phase

        if reset:
            acc = phase.copy()
        else:
            # Bloqueo por pico: cada bin toma la rotacion de su pico, asi se
            # conserva la fase relativa dentro de cada parcial (esto es lo que
            # quita el "metal" del vocoder clasico).
            m = mag.mean(axis=1)
            pk = peaks(m)
            bounds = np.zeros(len(pk) + 1, int)
            bounds[1:-1] = (pk[:-1] + pk[1:]) // 2
            bounds[-1] = len(m)
            owner = np.repeat(np.arange(len(pk)), np.diff(bounds))
            for ch in range(2):
                rot = true_freq[:, ch] * hs
                acc[:, ch] = (acc[pk, ch] + rot[pk])[owner] \
                    + (phase[:, ch] - phase[pk, ch][owner])

        if dst + N > n_out:
            break
        y = np.fft.irfft(mag * np.exp(1j * acc), n=N, axis=0) * win[:, None]
        out[dst:dst + N] += y
        norm[dst:dst + N] += win ** 2
        pos += HA
        dst += hs

    norm[norm < 1e-9] = 1.0
    return out / norm[:, None]


def main():
    src, prefix = sys.argv[1], sys.argv[2]
    steps = [float(s) for s in sys.argv[3].split(",")]
    x = np.fromfile(src, dtype="<f4").reshape(-1, 2).astype(np.float64)
    for s in steps:
        y = stretch(x, s).astype(np.float32)
        np.save(f"{prefix}-{s:.2f}.npy", y)
        y.tofile(f"{prefix}-{s:.2f}.f32")
        print(f"{s:.2f}  {len(y)/SR:.1f} s")


if __name__ == "__main__":
    main()
