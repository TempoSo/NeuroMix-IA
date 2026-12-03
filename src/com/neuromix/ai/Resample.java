package com.neuromix.ai;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Remuestreo a 44,1 kHz con sinc ventaneada (polifasica por tabla).
 *
 * El motor de mezcla abre un unico {@link android.media.AudioTrack} a 44100 Hz
 * y no puede abrir otro: los dos decks tienen que compartir salida. Eso obliga
 * a que todo el PCM que entra al motor este a 44100. Si una pista viene a
 * 48000 (muy comun: casi todo lo que sale de un video) y se reproduce tal
 * cual, suena un 8,8 % mas lenta y 1,5 semitonos mas grave, que es justo lo
 * que se nota como "el deck va frenado" con el tempo a cero.
 *
 * Tabla de coeficientes: {@link #PHASES} fases por muestra de entrada y
 * {@code taps} coeficientes por fase. La ventana de Kaiser depende solo del
 * indice del tap y el sinc se desplaza con la fase, que es el diseno clasico
 * de un polifasico. El corte se coloca medio ancho de transicion por debajo de
 * la Nyquist de salida al bajar de frecuencia, y en la de entrada al subir.
 *
 * Remuestrear 5 minutos cuesta unas centenas de millones de multiplicaciones:
 * entre uno y tres segundos en segundo plano, junto a la decodificacion.
 */
final class Resample {

    static final int OUT_RATE = 44100;

    /** Fases por muestra de entrada. 2048 deja el error de fase por debajo de -60 dB. */
    private static final int PHASES = 2048;
    /** Rechazo de la ventana de Kaiser, en dB. */
    private static final double ATTEN_DB = 60.0;
    private static final double BETA = 0.1102 * (ATTEN_DB - 8.7);

    private final boolean bypass;
    /** Muestras de entrada que consume cada muestra de salida. */
    private final double ratio;
    private final int taps;
    private final float[][] coef;

    /** Muestras de entrada intercaladas L,R que aun no se han consumido. */
    private float[] buf = new float[8192];
    /** Muestras validas en {@link #buf} (cuenta por parejas L,R, no por floats). */
    private int len;
    /** Posicion de la proxima lectura, en muestras de entrada (con fraccion). */
    private double pos;

    Resample(int inRate) {
        if (inRate <= 0) inRate = OUT_RATE;
        bypass = inRate == OUT_RATE;
        ratio = (double) inRate / OUT_RATE;
        pos = 0;
        if (bypass) {
            taps = 0;
            coef = null;
            return;
        }

        // Mas taps cuanto mas alta es la frecuencia de entrada: la transicion
        // del filtro se mide en Hz y tiene que caber entre la banda util y la
        // Nyquist de salida.
        taps = inRate <= 48000 ? 64 : (inRate <= 96000 ? 96 : 144);
        coef = new float[PHASES][taps];

        // Corte relativo a la Nyquist de ENTRADA. Al bajar de frecuencia hay
        // que cortar por debajo de la Nyquist de salida; al subir, en la de
        // entrada, para que no entren imagenes.
        double invRatio = OUT_RATE / (double) inRate;
        double transition = 7.25 / taps; // ancho de transicion relativo (Kaiser 60 dB)
        double cut = ratio <= 1.0 ? 0.97 : Math.max(0.05, invRatio - transition * 0.5);

        double half = (taps - 1) / 2.0;
        double radius = taps / 2.0;
        double i0Beta = besselI0(BETA);
        for (int p = 0; p < PHASES; p++) {
            double frac = p / (double) PHASES;
            double sum = 0;
            for (int k = 0; k < taps; k++) {
                double t = k - half - frac;
                double x = Math.PI * cut * t;
                double s = Math.abs(x) < 1e-9 ? 1.0 : Math.sin(x) / x;
                // La ventana va con el indice del tap, no con la fase: si se
                // desplazara con `frac`, en las fases cercanas a 1 el tap del
                // borde se anularia y el filtro cambiaria de respuesta.
                double r = (k - half) / radius;
                double w = Math.abs(r) >= 1.0 ? 0.0
                        : besselI0(BETA * Math.sqrt(1.0 - r * r)) / i0Beta;
                double v = cut * s * w;
                coef[p][k] = (float) v;
                sum += v;
            }
            // Ganancia unidad en continua: sin esto, cada fase cambia el nivel.
            if (sum != 0) {
                for (int k = 0; k < taps; k++) coef[p][k] /= (float) sum;
            }
        }
    }

    boolean bypass() {
        return bypass;
    }

    /**
     * Mete un bloque de entrada (intercalado L,R) y escribe la salida ya a
     * 44,1 kHz. Devuelve las muestras escritas.
     *
     * Se parte en trozos: un decodificador puede entregar la pista entera de
     * una vez (los WAV, por ejemplo) y reservar el bufer para todo el archivo
     * eran cientos de MB y un OutOfMemoryError.
     */
    long push(short[] in, int frames, DataOutputStream out) throws IOException {
        if (frames <= 0 || in == null) return 0;
        int slice = 4096;
        if (frames <= slice) return pushBlock(in, 0, frames, out);
        long total = 0;
        for (int off = 0; off < frames; off += slice) {
            total += pushBlock(in, off, Math.min(slice, frames - off), out);
        }
        return total;
    }

    /** Un trozo de {@link #push}, con el bufer acotado. */
    private long pushBlock(short[] in, int offset, int frames, DataOutputStream out)
            throws IOException {
        if (bypass) {
            // Misma frecuencia: se copia tal cual, sin tocar ni una muestra.
            byte[] bytes = new byte[frames * 4];
            int o = 0;
            for (int i = 0; i < frames; i++) {
                short l = in[(offset + i) * 2];
                short r = in[(offset + i) * 2 + 1];
                bytes[o++] = (byte) (l & 0xFF);
                bytes[o++] = (byte) ((l >> 8) & 0xFF);
                bytes[o++] = (byte) (r & 0xFF);
                bytes[o++] = (byte) ((r >> 8) & 0xFF);
            }
            out.write(bytes);
            return frames;
        }
        if (len + frames > buf.length / 2) {
            int need = (len + frames + 4096) * 2;
            float[] bigger = new float[Math.max(need, buf.length * 2)];
            System.arraycopy(buf, 0, bigger, 0, len * 2);
            buf = bigger;
        }
        for (int i = 0; i < frames; i++) {
            buf[(len + i) * 2] = in[(offset + i) * 2] / 32768f;
            buf[(len + i) * 2 + 1] = in[(offset + i) * 2 + 1] / 32768f;
        }
        len += frames;
        return emit(out, false);
    }

    /** Saca lo que quede con la cola rellenada de ceros. */
    long finish(DataOutputStream out) throws IOException {
        if (bypass) return 0;
        return emit(out, true);
    }

    private long emit(DataOutputStream out, boolean drain) throws IOException {
        int half = taps / 2;
        int count = 0;
        byte[] bytes = new byte[4096];
        int o = 0;
        // Todos los taps caen dentro del bufer: camino rapido sin comprobar
        // indices en cada multiplicacion.
        while (true) {
            int i0 = (int) Math.floor(pos) - half;
            int last = i0 + taps;
            boolean inside = i0 >= 0 && last <= len;
            if (!inside) {
                // Al principio la ventana cuelga por la izquierda: ahi el
                // bufer vale cero, igual que al drenar el final. Si se corta
                // en ese punto, pos nunca avanza y el bufer se come la pista
                // entera (OutOfMemoryError con pistas largas a 48 kHz).
                if (!drain && last > len) break;
                if (i0 >= len) break;
            }
            int phase = (int) ((pos - Math.floor(pos)) * PHASES);
            if (phase < 0) phase = 0;
            if (phase >= PHASES) phase = PHASES - 1;
            float[] c = coef[phase];
            float l = 0f, r = 0f;
            if (inside) {
                int base = i0 * 2;
                for (int k = 0; k < taps; k++) {
                    float w = c[k];
                    l += buf[base + k * 2] * w;
                    r += buf[base + k * 2 + 1] * w;
                }
            } else {
                for (int k = 0; k < taps; k++) {
                    int i = i0 + k;
                    if (i < 0 || i >= len) continue;
                    float w = c[k];
                    l += buf[i * 2] * w;
                    r += buf[i * 2 + 1] * w;
                }
            }
            if (o + 4 > bytes.length) {
                out.write(bytes, 0, o);
                o = 0;
            }
            short sl = clamp(l);
            short sr = clamp(r);
            bytes[o++] = (byte) (sl & 0xFF);
            bytes[o++] = (byte) ((sl >> 8) & 0xFF);
            bytes[o++] = (byte) (sr & 0xFF);
            bytes[o++] = (byte) ((sr >> 8) & 0xFF);
            count++;
            pos += ratio;
        }
        if (o > 0) out.write(bytes, 0, o);
        compact();
        return count;
    }

    /** Tira la entrada ya consumida para que el bufer no crezca sin fin. */
    private void compact() {
        int drop = (int) Math.floor(pos) - taps;
        if (drop < 4096) return;
        int keep = len - drop;
        if (keep > 0) System.arraycopy(buf, drop * 2, buf, 0, keep * 2);
        len = Math.max(0, keep);
        pos -= drop;
    }

    /** Bessel I0 por su serie; converge en pocos terminos para beta < 10. */
    private static double besselI0(double x) {
        double y = x * x / 4.0;
        double sum = 1.0;
        double term = 1.0;
        for (int k = 1; k < 40; k++) {
            term *= y / (k * (double) k);
            sum += term;
            if (term < 1e-13 * sum) break;
        }
        return sum;
    }

    private static short clamp(float v) {
        if (v > 1f) v = 1f;
        if (v < -1f) v = -1f;
        return (short) Math.round(v * 32767f);
    }
}
