"""
Prototipo en Python de vocoder de fase para comparar con el WSOLA del motor
antes de portar nada a Java.

Tres modos, para poder aislar de donde sale cada artefacto:

  classic  Fase propagada bin a bin con la frecuencia instantanea. Es el
           vocoder de siempre: los parciales suenan metalicos ("faseitis").
  lock     Lo mismo, pero todos los bins de un parcial giran con su pico
           (identity phase locking, Laroche y Dolson 1999). Conserva la fase
           relativa dentro del parcial, que es lo que quita el metal.
  lock+att En ataques se reinicia la fase para que el golpe no se deshaga.

Uso:
    python tools/pv_probe.py <entrada.f32> <prefijo> <step,step,...> [modo]
"""

import sys

import numpy as np

SR = 44100
N = 2048
HA = N // 4


def princarg(x):
    return (x + np.pi) % (2.0 * np.pi) - np.pi


def peaks(mag, thresh_db=-60.0):
    """Indices de maximos locales por encima del suelo."""
    floor = mag.max() * 10.0 ** (thresh_db / 20.0)
    idx = np.where((mag[1:-1] >= mag[:-2])
                   & (mag[1:-1] > mag[2:])
                   & (mag[1:-1] > floor))[0] + 1
    if len(idx) == 0:
        return np.array([0])
    return idx


def stretch(x, step, mode="lock+att"):
    """x: (frames, 2) float. Devuelve (frames, 2); step = fuente por salida."""
    hs = int(round(HA / step))
    win = np.hanning(N)
    n_out = int(len(x) / step) + 2 * N
    out = np.zeros((n_out, 2), np.float64)
    norm = np.zeros(n_out, np.float64)
    acc = np.zeros((N // 2 + 1, 2))
    expected = 2.0 * np.pi * np.arange(N // 2 + 1) * HA / N
    prev_phase = np.zeros((N // 2 + 1, 2))
    prev_log = None
    locked = mode in ("lock", "lock+att")
    on_attack = mode == "lock+att"
    pos, dst = 0, 0
    while pos + N <= len(x):
        # Ventana de analisis centrada en pos: el salto de entrada es HA.
        frame = x[pos:pos + N] * win[:, None]
        spec = np.fft.rfft(frame, axis=0)
        mag = np.abs(spec)
        phase = np.angle(spec)

        # Ataque por flujo espectral: si sube mucho el contenido, la fase
        # heredada ya no describe la senal y hay que sembrarla de nuevo.
        reset = False
        if on_attack:
            logm = np.log1p(mag.sum(axis=1))
            if prev_log is not None:
                reset = float(np.maximum(0.0, logm - prev_log).sum()) > 40.0
            prev_log = logm

        dphi = princarg(phase - prev_phase - expected[:, None])
        # OJO: `expected` es el avance de fase por hop de ANALISIS, no una
        # frecuencia. El avance por hop de sintesis escala con hs/HA.
        rot = (expected[:, None] + dphi) * (hs / float(HA))
        prev_phase = phase

        if reset:
            acc = phase.copy()
        elif locked:
            m = mag.sum(axis=1)
            pk = peaks(m)
            bounds = np.zeros(len(pk) + 1, int)
            bounds[1:-1] = (pk[:-1] + pk[1:]) // 2
            bounds[-1] = len(m)
            owner = np.repeat(np.arange(len(pk)), np.diff(bounds))
            # Cada bin: fase del pico (girada) + desfase local que ya tenia.
            acc = (acc[pk] + rot[pk])[owner] + (phase - phase[pk][owner])
        else:
            acc = acc + rot

        if dst + N > n_out:
            break
        y = np.fft.irfft(mag * np.exp(1j * acc), n=N, axis=0) * win[:, None]
        out[dst:dst + N] += y
        norm[dst:dst + N] += win ** 2
        pos += HA
        dst += hs

    # La ventana de Hann vale cero en los extremos: sin este suelo, dividir por
    # norm en las primeras y ultimas muestras amplifica el error por miles y
    # saca un pico de +40 dB. Con el suelo, el borde queda algo suave y ya esta;
    # el kit de escucha aplica fundido de 20 ms encima.
    norm = np.maximum(norm, 1e-3)
    return out / norm[:, None]


def main():
    src, prefix = sys.argv[1], sys.argv[2]
    steps = [float(s) for s in sys.argv[3].split(",")]
    mode = sys.argv[4] if len(sys.argv) > 4 else "lock+att"
    x = np.fromfile(src, dtype="<f4").reshape(-1, 2).astype(np.float64)
    for s in steps:
        y = stretch(x, s, mode).astype(np.float32)
        np.save(f"{prefix}-{s:.2f}-{mode}.npy", y)
        print(f"{mode} {s:.2f}  {len(y)/SR:.1f} s")


if __name__ == "__main__":
    main()
