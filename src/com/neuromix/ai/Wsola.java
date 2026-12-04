package com.neuromix.ai;

import java.nio.ShortBuffer;
import java.util.Arrays;

/**
 * WSOLA propio (Waveform Similarity Overlap-Add): cambia la duracion de una
 * pista sin cambiar su tono.
 *
 * Es lo que hace falta para el key lock: el tempo del deck sube o baja, pero la
 * voz y los graves se quedan donde estaban. Reimplementado desde cero con la
 * tecnica publica (Verhelst y Roelands, 1993); no usa elastique ni ningun SDK
 * de terceros.
 *
 * Idea:
 *  - La salida se construye con ventanas Hann de {@link #WINDOW} frames que
 *    avanzan siempre {@link #HOP} frames con solape del 75 %: la suma de las
 *    cuatro ventanas vale 2 y su suma de cuadrados es constante, que es lo que
 *    evita modular el contenido no alineable (ver {@link #HOP}).
 *  - La lectura de la fuente avanza {@code HOP * step} por ventana: con
 *    step = 1 se lee al mismo ritmo y la senal sale intacta; con step = 2 se
 *    consumen el doble de muestras por segundo y la pista dura la mitad, sin
 *    tocar el tono.
 *  - Antes de colocar cada ventana se busca, en un margen de +-{@link #MAX_SHIFT}
 *    frames, la posicion cuya forma se parece mas a la continuacion natural de
 *    la ventana anterior. Eso mantiene la fase entre ventanas.
 *
 * Lo que se aprendio a base de escucharlo (fase 2.1):
 *  - La busqueda tiene que mirar lejos y comparar mucho. Con 128 muestras
 *    (2,9 ms) no se ve ni medio periodo de un bajo de 60 Hz: la fase de los
 *    graves se desalineaba y los armonicos se cancelaban entre ventanas. Eso
 *    era el timbre metalico. Ahora se compara sobre 2048 muestras (46 ms) en
 *    dos pasadas: una gruesa que recorre todo el margen y una fina que afina
 *    al frame.
 *  - En un ataque se busca, pero con doce veces mas penalizacion por alejarse
 *    de la posicion nominal: prohibir la busqueda dejaba los golpes entre 1,5 y
 *    3,4 dB de dispersion, y dejarla libre hacia que el golpe saltara de una
 *    ventana a otra (arrastre).
 *  - Entre dos candidatos igual de parecidos se prefiere el mas cercano a la
 *    posicion nominal, para no estirar el tiempo a base de saltos.
 *  - Con solape del 50 % la ventana de Hann suma 1 en amplitud pero su suma de
 *    cuadrados oscila a lo largo del hop: eso modula el contenido que no se
 *    puede alinear (platos, voces susurradas, ruido) a 57 Hz y suena metalico.
 *    Con cuatro ventanas solapadas desaparece (medido: 53 dB menos de rizado a
 *    la frecuencia de hop).
 *
 * Todo en coma flotante y sin dependencias de Android para poder probarlo en la
 * JVM con {@code e2e\TimeStretchTest} y {@code e2e\StretchQualityTest}.
 */
final class Wsola {

    /** Longitud de la ventana. 1536 frames a 44,1 kHz son 35 ms. */
    static final int WINDOW = 1536;
    /**
     * Frames de salida por ventana: solape del 75 %, no del 50 %.
     *
     * Con solape del 50 % la ventana de Hann suma 1 en amplitud pero su suma de
     * cuadrados oscila entre 0,5 y 1 a lo largo del hop. Para el contenido que
     * no se puede alinear (voces susurradas, platos, ruido) eso es una
     * modulacion de amplitud del 30 % a la frecuencia de hop: el timbre
     * metalico que se oia. Con cuatro ventanas solapadas la suma de cuadrados
     * es constante y la de amplitudes vale 2 (se compensa con OVERLAP_GAIN).
     */
    static final int HOP = WINDOW / 4;
    /** Compensa la suma de cuatro ventanas de Hann (vale 2). */
    private static final float OVERLAP_GAIN = 0.5f;
    /** Desplazamiento maximo que se prueba al buscar la fase, en frames (+-8,7 ms). */
    private static final int MAX_SHIFT = 384;
    /** Paso de la busqueda gruesa, en frames. */
    private static final int COARSE_STEP = 4;
    /** Muestras que se comparan en la pasada gruesa (salteadas de 8 en 8).
     *  Se derivan de la ventana: la comparacion no puede salirse de ella. */
    private static final int COARSE_STRIDE = 8;
    private static final int COARSE_POINTS = WINDOW / COARSE_STRIDE;
    /** Muestras que se comparan en la pasada fina. */
    private static final int FINE_POINTS = 256;
    /** Cuanto pesa un frame de desplazamiento frente a la diferencia media. */
    private static final double SHIFT_BIAS = 0.0002;
    /** Un salto de energia de este factor se considera un ataque. */
    private static final double TRANSIENT_RATIO = 2.0;
    /** Fuera de este rango el key lock deja paso al remuestreo normal. */
    static final double MIN_STEP = 0.5;
    static final double MAX_STEP = 2.0;

    private static final float SCALE = 1f / 32768f;

    private final ShortBuffer src;
    private final long frames;
    private final float[] win = new float[WINDOW];
    /** Acumulador del solape, estereo intercalado. */
    private final float[] ola = new float[WINDOW * 2];
    /** Bloque ya sintetizado pendiente de entregar. */
    private final float[] ready = new float[HOP * 2];
    private int readyPos;
    private int readyLen;
    /** Posicion real de la ultima ventana colocada (ya con su desplazamiento). */
    private long prevStart;
    /** Energia de la ultima ventana colocada, para detectar ataques. */
    private double prevRms;
    /** Reloj del deck: frames de la fuente por frame reproducido. */
    private double pos;

    Wsola(ShortBuffer src, long frames) {
        this.src = src;
        this.frames = frames;
        for (int i = 0; i < WINDOW; i++) {
            win[i] = (float) (0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / WINDOW))
                    * OVERLAP_GAIN;
        }
    }

    /** Reinicia el estado en una posicion de la fuente (para play, seek o pista nueva). */
    void seek(long frame) {
        pos = Math.max(0, Math.min(frames, frame));
        prevStart = Math.round(pos);
        prevRms = 0;
        Arrays.fill(ola, 0f);
        readyPos = 0;
        readyLen = 0;
    }

    /** Posicion actual en frames de la fuente. */
    double position() {
        return Math.min(frames, pos);
    }

    /**
     * Escribe hasta {@code count} frames estereo en {@code out}, sin ganancia.
     * Devuelve los frames escritos: menos de {@code count} significa que la
     * pista se acabo dentro de la llamada.
     */
    int render(float[] out, int offset, int count, double step) {
        if (step < MIN_STEP) step = MIN_STEP;
        if (step > MAX_STEP) step = MAX_STEP;
        int n = 0;
        while (n < count) {
            if (readyPos >= readyLen) {
                if (!block(step)) break;
            }
            int take = Math.min(count - n, readyLen - readyPos);
            System.arraycopy(ready, readyPos * 2, out, (offset + n) * 2, take * 2);
            readyPos += take;
            n += take;
        }
        return n;
    }

    /** Sintetiza un hop de salida. Devuelve false si no queda material. */
    private boolean block(double step) {
        if (pos >= frames - 1) return false;
        long nominal = Math.round(pos);
        // A tempo 1.0 la posicion nominal ya es la continuacion natural: no
        // hace falta buscar y el bloque sale identico a la fuente.
        long start = nominal + (Math.abs(step - 1.0) < 5e-4 ? 0 : shift(nominal, step));

        for (int i = 0; i < WINDOW; i++) {
            long f = start + i;
            float l = 0f;
            float r = 0f;
            if (f >= 0 && f < frames) {
                int base = (int) f * 2;
                l = src.get(base) * SCALE;
                r = src.get(base + 1) * SCALE;
            }
            float w = win[i];
            ola[i * 2] += l * w;
            ola[i * 2 + 1] += r * w;
        }

        // El primer hop ya esta completo: se entrega y se desplaza el acumulador.
        System.arraycopy(ola, 0, ready, 0, HOP * 2);
        // Quedan WINDOW - HOP frames de solape pendientes: se desplazan y se
        // limpia la cola. Con solape del 50 % era un solo hop; con el 75 % son
        // tres, y dejar solo uno cortaba el solape (huecos y fuga).
        System.arraycopy(ola, HOP * 2, ola, 0, (WINDOW - HOP) * 2);
        Arrays.fill(ola, (WINDOW - HOP) * 2, WINDOW * 2, 0f);
        readyPos = 0;
        readyLen = HOP;

        prevStart = start;
        prevRms = rms(start, HOP);
        pos += HOP * step;
        if (pos >= frames - 1) pos = frames;
        return true;
    }

    /**
     * Busca el desplazamiento (en frames) que mejor encadena con la ventana
     * anterior. Se compara el candidato con la continuacion natural de la
     * ventana previa, que empieza en {@code prevStart + HOP}.
     */
    private int shift(long nominal, double step) {
        long ref = prevStart + HOP;
        if (ref < 0 || ref + WINDOW > frames) return 0;

        // Ataque: se sigue buscando la forma (prohibirlo dejaba los golpes
        // desparejos, 1,5-3,4 dB de dispersion), pero se penaliza doce veces
        // mas alejarse de la posicion nominal. Asi el golpe encaja con la
        // ventana anterior sin saltar de una ventana a otra, que es el
        // "arrastre" que se oia al comprimir.
        double refRms = rms(ref, HOP);
        boolean attack = refRms > prevRms * TRANSIENT_RATIO && refRms > 0.01;
        double bias = attack ? SHIFT_BIAS * 12 : SHIFT_BIAS;

        long lo = Math.max(0, nominal - MAX_SHIFT);
        long hi = Math.min(frames - WINDOW, nominal + MAX_SHIFT);
        if (hi <= lo) return 0;

        // Pasada gruesa: recorre todo el margen comparando muestras salteadas,
        // que es como se ve la fase de los graves sin multiplicar el coste.
        int bestDelta = 0;
        double bestCost = Double.MAX_VALUE;
        for (long cand = lo; cand <= hi; cand += COARSE_STEP) {
            double cost = sad(cand, ref, COARSE_POINTS, COARSE_STRIDE)
                    + Math.abs(cand - nominal) * bias;
            if (cost < bestCost) {
                bestCost = cost;
                bestDelta = (int) (cand - nominal);
            }
        }

        // Pasada fina: afina al frame alrededor de la ganadora.
        long center = nominal + bestDelta;
        int fineDelta = bestDelta;
        double fineCost = Double.MAX_VALUE;
        long from = Math.max(lo, center - COARSE_STEP);
        long to = Math.min(hi, center + COARSE_STEP);
        for (long cand = from; cand <= to; cand++) {
            double cost = sad(cand, ref, FINE_POINTS, 1)
                    + Math.abs(cand - nominal) * bias;
            if (cost < fineCost) {
                fineCost = cost;
                fineDelta = (int) (cand - nominal);
            }
        }
        return fineDelta;
    }

    /**
     * Diferencia absoluta media entre el candidato y la referencia, en
     * unidades de amplitud (0..1). Usa la suma de los dos canales para no
     * depender de que el izquierdo no este en silencio.
     */
    private double sad(long cand, long ref, int points, int stride) {
        int c = (int) cand * 2;
        int r = (int) ref * 2;
        long sum = 0;
        for (int i = 0; i < points; i++) {
            int d = (src.get(c) + src.get(c + 1)) - (src.get(r) + src.get(r + 1));
            sum += d < 0 ? -d : d;
            c += stride * 2;
            r += stride * 2;
        }
        // 2 canales x 32768 = 65536; points para pasar a media.
        return sum / (double) points / 65536.0;
    }

    /** Posicion del maximo de energia en un tramo (bloques de 32 muestras). */
    private long peakAt(long at, int count) {
        long end = Math.min(frames, at + count);
        if (end <= at) return at;
        long bestAt = at;
        double best = -1;
        int w = 32;
        for (long i = at; i + w <= end; i += w / 2) {
            double e = 0;
            int base = (int) i * 2;
            for (int k = 0; k < w; k++) {
                double m = (src.get(base) + src.get(base + 1)) * 0.5 * SCALE;
                e += m * m;
                base += 2;
            }
            if (e > best) {
                best = e;
                bestAt = i;
            }
        }
        return bestAt;
    }

    /** Energia (rms) de un tramo, mezclando los dos canales. */
    private double rms(long at, int count) {
        long end = Math.min(frames, at + count);
        if (at < 0 || end <= at) return 0;
        double sum = 0;
        int base = (int) at * 2;
        for (long i = at; i < end; i++) {
            double m = (src.get(base) + src.get(base + 1)) * 0.5 * SCALE;
            sum += m * m;
            base += 2;
        }
        return Math.sqrt(sum / (end - at));
    }
}
