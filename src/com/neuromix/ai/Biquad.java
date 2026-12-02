package com.neuromix.ai;

/**
 * Filtro biquad de segundo orden con coeficientes RBJ (Robert Bristow-Johnson).
 *
 * Es la pieza con la que se construye el EQ, el filtro y el resto de la cadena
 * de la fase 3. Se disena con formulas publicas y se procesa con la forma
 * directa I: cuatro sumas y cuatro multiplicaciones por muestra y canal.
 *
 * Estado por canal, coeficientes compartidos. Se puede pasar a identidad
 * exacta ({@link #identity()}): ahi la salida es la entrada sin coloracion, que
 * es lo que se comprueba en la suite.
 */
final class Biquad {

    /** Numerador y denominador normalizados (a0 = 1). */
    private float b0 = 1f, b1, b2, a1, a2;

    private float x1l, x2l, y1l, y2l;
    private float x1r, x2r, y1r, y2r;

    /** Deja el filtro atravesando la senal: y[n] = x[n]. */
    void identity() {
        b0 = 1f;
        b1 = 0f;
        b2 = 0f;
        a1 = 0f;
        a2 = 0f;
    }

    /** Limpia el estado (un seek no debe arrastrar la cola del filtro). */
    void reset() {
        x1l = x2l = y1l = y2l = 0f;
        x1r = x2r = y1r = y2r = 0f;
    }

    float left(float x) {
        float y = b0 * x + b1 * x1l + b2 * x2l - a1 * y1l - a2 * y2l;
        x2l = x1l;
        x1l = x;
        y2l = y1l;
        y1l = y;
        return y;
    }

    float right(float x) {
        float y = b0 * x + b1 * x1r + b2 * x2r - a1 * y1r - a2 * y2r;
        x2r = x1r;
        x1r = x;
        y2r = y1r;
        y1r = y;
        return y;
    }

    // ------------------------------------------------------------------ diseno

    /** Estante de graves: sube o baja todo lo que hay por debajo de freq. */
    void lowShelf(double rate, double freq, double db, double slope) {
        freq = clampFreq(rate, freq);
        if (Math.abs(db) < 0.01) {
            identity();
            return;
        }
        double a = Math.pow(10.0, db / 40.0);
        double w = 2.0 * Math.PI * freq / rate;
        double cw = Math.cos(w);
        double sw = Math.sin(w);
        double alpha = sw / 2.0 * Math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0);
        double beta = 2.0 * Math.sqrt(a) * alpha;

        double nb0 = a * ((a + 1) - (a - 1) * cw + beta);
        double nb1 = 2 * a * ((a - 1) - (a + 1) * cw);
        double nb2 = a * ((a + 1) - (a - 1) * cw - beta);
        double na0 = (a + 1) + (a - 1) * cw + beta;
        double na1 = -2 * ((a - 1) + (a + 1) * cw);
        double na2 = (a + 1) + (a - 1) * cw - beta;
        set(nb0, nb1, nb2, na0, na1, na2);
    }

    /** Estante de agudos: sube o baja todo lo que hay por encima de freq. */
    void highShelf(double rate, double freq, double db, double slope) {
        freq = clampFreq(rate, freq);
        if (Math.abs(db) < 0.01) {
            identity();
            return;
        }
        double a = Math.pow(10.0, db / 40.0);
        double w = 2.0 * Math.PI * freq / rate;
        double cw = Math.cos(w);
        double sw = Math.sin(w);
        double alpha = sw / 2.0 * Math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0);
        double beta = 2.0 * Math.sqrt(a) * alpha;

        double nb0 = a * ((a + 1) + (a - 1) * cw + beta);
        double nb1 = -2 * a * ((a - 1) + (a + 1) * cw);
        double nb2 = a * ((a + 1) + (a - 1) * cw - beta);
        double na0 = (a + 1) - (a - 1) * cw + beta;
        double na1 = 2 * ((a - 1) - (a + 1) * cw);
        double na2 = (a + 1) - (a - 1) * cw - beta;
        set(nb0, nb1, nb2, na0, na1, na2);
    }

    /** Campana: mueve una banda alrededor de freq sin tocar el resto. */
    void peaking(double rate, double freq, double db, double q) {
        freq = clampFreq(rate, freq);
        if (Math.abs(db) < 0.01) {
            identity();
            return;
        }
        double a = Math.pow(10.0, db / 40.0);
        double w = 2.0 * Math.PI * freq / rate;
        double cw = Math.cos(w);
        double alpha = Math.sin(w) / (2.0 * Math.max(0.05, q));

        double nb0 = 1 + alpha * a;
        double nb1 = -2 * cw;
        double nb2 = 1 - alpha * a;
        double na0 = 1 + alpha / a;
        double na1 = -2 * cw;
        double na2 = 1 - alpha / a;
        set(nb0, nb1, nb2, na0, na1, na2);
    }

    /** Paso bajo de 12 dB/octava. */
    void lowPass(double rate, double freq, double q) {
        freq = clampFreq(rate, freq);
        double w = 2.0 * Math.PI * freq / rate;
        double cw = Math.cos(w);
        double alpha = Math.sin(w) / (2.0 * Math.max(0.05, q));

        double nb0 = (1 - cw) / 2;
        double nb1 = 1 - cw;
        double nb2 = (1 - cw) / 2;
        double na0 = 1 + alpha;
        double na1 = -2 * cw;
        double na2 = 1 - alpha;
        set(nb0, nb1, nb2, na0, na1, na2);
    }

    /** Paso alto de 12 dB/octava. */
    void highPass(double rate, double freq, double q) {
        freq = clampFreq(rate, freq);
        double w = 2.0 * Math.PI * freq / rate;
        double cw = Math.cos(w);
        double alpha = Math.sin(w) / (2.0 * Math.max(0.05, q));

        double nb0 = (1 + cw) / 2;
        double nb1 = -(1 + cw);
        double nb2 = (1 + cw) / 2;
        double na0 = 1 + alpha;
        double na1 = -2 * cw;
        double na2 = 1 - alpha;
        set(nb0, nb1, nb2, na0, na1, na2);
    }

    private void set(double nb0, double nb1, double nb2,
                     double na0, double na1, double na2) {
        if (na0 == 0 || !finite(nb0) || !finite(nb1) || !finite(nb2)
                || !finite(na0) || !finite(na1) || !finite(na2)) {
            identity();
            return;
        }
        float fb0 = (float) (nb0 / na0);
        float fb1 = (float) (nb1 / na0);
        float fb2 = (float) (nb2 / na0);
        float fa1 = (float) (na1 / na0);
        float fa2 = (float) (na2 / na0);
        // Estabilidad del biquad: fuera de este triangulo los polos se salen
        // del circulo unidad y el filtro se dispara. Con frecuencias y ganancias
        // de esta app no pasa, pero un parametro corrupto no debe amplificar
        // hasta el infinito.
        if (!finite(fb0) || !finite(fb1) || !finite(fb2)
                || !finite(fa1) || !finite(fa2)
                || Math.abs(fa2) >= 1.0 || Math.abs(fa1) >= 1.0 + fa2) {
            identity();
            return;
        }
        b0 = fb0;
        b1 = fb1;
        b2 = fb2;
        a1 = fa1;
        a2 = fa2;
    }

    private static double clampFreq(double rate, double freq) {
        double max = rate * 0.45;
        if (!finite(freq)) return 1000;
        if (freq < 10) return 10;
        if (freq > max) return max;
        return freq;
    }

    private static boolean finite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }
}
