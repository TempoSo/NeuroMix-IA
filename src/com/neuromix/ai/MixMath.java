package com.neuromix.ai;

/**
 * Matemáticas del mezclador, sin una sola importación de Android, para poder
 * probarlas en la JVM. Es la base del motor propio: curvas del crossfader,
 * suma de dos decks y saturación suave.
 */
final class MixMath {

    private MixMath() {
    }

    /**
     * Ganancia de un deck según la curva del crossfader.
     * 0 = energía constante, 1 = lineal, 2 = corte.
     */
    static float crossGain(int curve, boolean deckA, float position) {
        float t = position < 0f ? 0f : (position > 1f ? 1f : position);
        switch (curve) {
            case 1:
                return deckA ? 1f - t : t;
            case 2:
                return deckA ? (t < 0.5f ? 1f : 0f) : (t >= 0.5f ? 1f : 0f);
            default:
                return (float) (deckA ? Math.cos(t * Math.PI / 2.0)
                        : Math.sin(t * Math.PI / 2.0));
        }
    }

    /**
     * Saturación suave: por debajo de 0.85 no toca nada y en 1.0 sigue siendo
     * 1.0 exacto, así un solo deck a tope no pierde nivel. Por encima comprime
     * con tangente hiperbólica normalizada, de forma que dos decks sumando
     * nunca pasan de 1. Evita el chasquido del recorte duro.
     */
    static float softClip(float x) {
        final float knee = 0.85f;
        final float k = 1.2f;
        float a = Math.abs(x);
        if (a <= knee) return x;
        float over = (a - knee) / (1f - knee);
        float y = knee + (1f - knee) * (float) (Math.tanh(over * k) / Math.tanh(k));
        if (y > 1f) y = 1f;
        return x < 0f ? -y : y;
    }

    /** Convierte una muestra normalizada (-1..1) a PCM de 16 bits. */
    static short toPcm(float x) {
        float v = softClip(x);
        int s = Math.round(v * 32767f);
        if (s > 32767) s = 32767;
        if (s < -32768) s = -32768;
        return (short) s;
    }

    /**
     * Downmix real a mono: cada frame pasa a ser la media de L y R. Se hace
     * sobre la mezcla ya sumada, así vale para uno o para los dos decks.
     * Un frame mono de (L + R) / 2 nunca pasa del mayor de los dos, así que no
     * puede subir el pico que ya venía del limitador.
     */
    static void toMono(float[] mix, int frames) {
        int n = Math.min(frames, mix.length / 2);
        for (int i = 0; i < n; i++) {
            int k = i * 2;
            float m = (mix[k] + mix[k + 1]) * 0.5f;
            mix[k] = m;
            mix[k + 1] = m;
        }
    }

    /** Pico absoluto de un bloque estéreo entrelazado. */
    static float peak(float[] mix, int frames) {
        int n = Math.min(frames * 2, mix.length);
        float p = 0f;
        for (int i = 0; i < n; i++) {
            float a = Math.abs(mix[i]);
            if (a > p) p = a;
        }
        return p;
    }

    /**
     * Limitador de picos de la salida master, en Java puro.
     *
     * Ataque instantáneo (ninguna muestra pasa del umbral mientras el pico
     * exista) y liberación exponencial, para que no bombee entre golpes. No es
     * un compresor: solo baja lo justo cuando la suma de los dos decks, el
     * margen de salida o un boost del Automix se pasan de 0,98.
     */
    static final class Limiter {
        static final float THRESHOLD = 0.98f;

        private final float releaseCoef;
        private float gain = 1f;
        private float lastReductionDb;
        private float lastPeak;

        Limiter(int sampleRate) {
            int rate = sampleRate > 0 ? sampleRate : 44100;
            // ~120 ms para volver a 0 dB; suficiente para no oír bombeo.
            releaseCoef = (float) (1.0 - Math.exp(-1.0 / (0.120 * rate)));
        }

        void reset() {
            gain = 1f;
            lastReductionDb = 0f;
            lastPeak = 0f;
        }

        float gain() {
            return gain;
        }

        /** Reducción del último bloque en dB (0 = no hizo nada, -6 = 6 dB menos). */
        float reductionDb() {
            return lastReductionDb;
        }

        /** Pico de entrada del último bloque, en valor absoluto. */
        float peak() {
            return lastPeak;
        }

        /** Procesa un bloque estéreo entrelazado. Devuelve el pico de entrada. */
        float process(float[] mix, int frames) {
            int n = Math.min(frames, mix.length / 2);
            float g = gain;
            float peak = 0f;
            float minGain = 1f;
            for (int i = 0; i < n; i++) {
                int k = i * 2;
                float l = mix[k];
                float r = mix[k + 1];
                float p = Math.max(Math.abs(l), Math.abs(r));
                if (p > peak) peak = p;
                float need = p > THRESHOLD ? THRESHOLD / p : 1f;
                if (need < g) g = need;                       // ataque instantáneo
                else g += (need - g) * releaseCoef;           // liberación suave
                mix[k] = l * g;
                mix[k + 1] = r * g;
                if (g < minGain) minGain = g;
            }
            gain = g;
            lastPeak = peak;
            lastReductionDb = minGain >= 1f ? 0f
                    : (float) (20.0 * Math.log10(Math.max(1e-4, minGain)));
            return peak;
        }
    }
}
