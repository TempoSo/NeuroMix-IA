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
 * cola, con una rampa de 30 ms al encender y apagar para no chasquear. Al
 * apagar no se corta la cola: se deja recircular ~1,1 s y luego se cierra la
 * mezcla, que es lo que se espera de un reverb de verdad.
 */
final class SchroederReverb {

    private static final float[] COMB_MS = {29.7f, 37.1f, 41.1f, 43.7f};
    private static final float[] AP_MS = {5.0f, 1.7f};
    private static final float FEEDBACK = 0.80f;
    /**
     * Feedback durante la cola de apagado. Con 0,80 la cola cae a -60 dB en
     * ~1 s, que en la practica desaparece antes de que se note; subirlo solo
     * mientras suena la cola le da el tiempo que necesita para oirse.
     */
    private static final float RELEASE_FEEDBACK = 0.93f;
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
    /** Muestras que quedan de cola tras apagar el boton. */
    private int releaseLeft;
    private final int releaseSamples;
    /** Paso de desvanecido de la cola, para cerrar sin chasquido. */
    private float releaseStep;
    private boolean tailing;

    SchroederReverb(int rate) {
        for (int i = 0; i < comb.length; i++) {
            comb[i] = new float[Math.max(2, Math.round(COMB_MS[i] * rate / 1000f))];
        }
        for (int i = 0; i < ap.length; i++) {
            ap[i] = new float[Math.max(2, Math.round(AP_MS[i] * rate / 1000f))];
        }
        // Constante de 30 ms: sube y baja sin que se note el escalon.
        ramp = (float) (1.0 - Math.exp(-1.0 / (0.030 * rate)));
        // Al apagar no se corta la cola: se deja sonar ~1,4 s con un feedback
        // alto y se desvanece la mezcla en ese tiempo, que es lo que hace una
        // sala de verdad al cerrar la puerta.
        releaseSamples = Math.round(1.4f * rate);
    }

    /** 0 apaga la cola (dejandola extinguirse), >0 la enciende. */
    void setMix(float value) {
        float v = Math.max(0f, Math.min(1f, value));
        if (v == 0f && target > 0f) {
            // Apagado: deja de entrar senal nueva y suena la cola que queda.
            releaseLeft = releaseSamples;
            tailing = false;
        } else if (v > 0f) {
            releaseLeft = 0;
            tailing = false;
        }
        target = v;
    }

    /** Limpia la cola: un seek no debe arrastrar el reverb anterior. */
    void reset() {
        for (float[] c : comb) java.util.Arrays.fill(c, 0f);
        for (float[] a : ap) java.util.Arrays.fill(a, 0f);
        java.util.Arrays.fill(combDamp, 0f);
        java.util.Arrays.fill(combPos, 0);
        java.util.Arrays.fill(apPos, 0);
        wet = 0f;
        releaseLeft = 0;
        releaseStep = 0f;
        tailing = false;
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
            boolean tail = releaseLeft > 0;
            if (tail) {
                if (!tailing) {
                    // Arranque de la cola: reparte la mezcla actual entre las
                    // muestras que quedan para que acabe justo en cero.
                    tailing = true;
                    releaseStep = wet / releaseLeft;
                }
                releaseLeft--;
                wet = Math.max(0f, wet - releaseStep);
            } else {
                tailing = false;
                wet += (target - wet) * ramp;
            }
            // En la cola de apagado no entra senal nueva: solo recircula lo
            // que ya habia en los peines, con mas feedback para que dure.
            float feed = tail ? RELEASE_FEEDBACK : FEEDBACK;
            float in = tail ? 0f : (buf[i * 2] + buf[i * 2 + 1]) * 0.5f;

            float out = 0f;
            for (int c = 0; c < comb.length; c++) {
                int p = combPos[c];
                float[] line = comb[c];
                float y = line[p];
                // Un polo de amortiguacion dentro del lazo: la cola pierde
                // agudos antes que graves, como una sala de verdad.
                combDamp[c] = y * (1f - DAMPING) + combDamp[c] * DAMPING;
                line[p] = in + combDamp[c] * feed;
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
