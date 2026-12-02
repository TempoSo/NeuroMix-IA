package com.neuromix.ai;

/**
 * Reverb corto de Schroeder: cuatro peines en paralelo y dos pasatodo en serie.
 *
 * Es la alternativa propia a {@code PresetReverb}, que solo funciona sobre la
 * sesion de un {@code MediaPlayer}. Con el motor activo la senal sale del
 * {@code AudioTrack} de {@link MixEngine}, asi que el reverb tiene que estar
 * dentro de la cadena (fase 3 del motor).
 *
 * Los tiempos son los clasicos de Schroeder (29,7 / 37,1 / 41,1 / 43,7 ms y
 * 5,0 / 1,7 ms) escalados a la frecuencia real. Se mezcla la senal seca con la
 * cola al 30 %, con una rampa de 30 ms al encender y apagar para no chasquear.
 */
final class SchroederReverb {

    private static final float[] COMB_MS = {29.7f, 37.1f, 41.1f, 43.7f};
    private static final float[] AP_MS = {5.0f, 1.7f};
    private static final float FEEDBACK = 0.73f;
    private static final float DAMPING = 0.35f;
    private static final float AP_GAIN = 0.5f;

    private final float[][] comb = new float[COMB_MS.length][];
    private final int[] combPos = new int[COMB_MS.length];
    private final float[] combDamp = new float[COMB_MS.length];
    private final float[][] ap = new float[AP_MS.length][];
    private final int[] apPos = new int[AP_MS.length];

    /** Mezcla de la cola: 0 = seco, 0.3 = lo que usa el boton REVERB. */
    private volatile float target;
    private float wet;
    private final float ramp;

    SchroederReverb(int rate) {
        for (int i = 0; i < comb.length; i++) {
            comb[i] = new float[Math.max(2, Math.round(COMB_MS[i] * rate / 1000f))];
        }
        for (int i = 0; i < ap.length; i++) {
            ap[i] = new float[Math.max(2, Math.round(AP_MS[i] * rate / 1000f))];
        }
        // Constante de 30 ms: sube y baja sin que se note el escalon.
        ramp = (float) (1.0 - Math.exp(-1.0 / (0.030 * rate)));
    }

    /** 0 apaga la cola (con rampa), >0 la enciende. */
    void setMix(float value) {
        target = Math.max(0f, Math.min(1f, value));
    }

    /** Limpia la cola: un seek no debe arrastrar el reverb anterior. */
    void reset() {
        for (float[] c : comb) java.util.Arrays.fill(c, 0f);
        for (float[] a : ap) java.util.Arrays.fill(a, 0f);
        java.util.Arrays.fill(combDamp, 0f);
        java.util.Arrays.fill(combPos, 0);
        java.util.Arrays.fill(apPos, 0);
        wet = 0f;
    }

    /**
     * Procesa {@code frames} frames estereo en el sitio. Si esta apagado y ya
     * no queda cola, no toca nada: la salida es exactamente la entrada.
     */
    void process(float[] buf, int frames) {
        if (target == 0f && wet <= 1e-5f) {
            if (wet != 0f) {
                wet = 0f;
                reset();
            }
            return;
        }
        for (int i = 0; i < frames; i++) {
            wet += (target - wet) * ramp;
            float in = (buf[i * 2] + buf[i * 2 + 1]) * 0.5f;

            float out = 0f;
            for (int c = 0; c < comb.length; c++) {
                int p = combPos[c];
                float[] line = comb[c];
                float y = line[p];
                // Un polo de amortiguacion dentro del lazo: la cola pierde
                // agudos antes que graves, como una sala de verdad.
                combDamp[c] = y * (1f - DAMPING) + combDamp[c] * DAMPING;
                line[p] = in + combDamp[c] * FEEDBACK;
                combPos[c] = p + 1 == line.length ? 0 : p + 1;
                out += y;
            }
            out *= 1f / comb.length;

            for (int a = 0; a < ap.length; a++) {
                int p = apPos[a];
                float[] line = ap[a];
                float delayed = line[p];
                float y = delayed - out * AP_GAIN;
                line[p] = out + y * AP_GAIN;
                apPos[a] = p + 1 == line.length ? 0 : p + 1;
                out = y;
            }

            buf[i * 2] += out * wet;
            buf[i * 2 + 1] += out * wet;
        }
    }
}
