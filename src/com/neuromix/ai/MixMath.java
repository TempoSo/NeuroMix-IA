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
}
