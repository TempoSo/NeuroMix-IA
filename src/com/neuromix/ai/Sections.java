package com.neuromix.ai;

/**
 * Mapa de secciones de una pista a partir de la energia por compas de la
 * pasada profunda. Agrupa los compases de 8 en 8 (frase tipica de 4/4) y
 * etiqueta cada bloque: INTRO, GROOVE, BUILD, DROP, BREAK u OUTRO.
 *
 * No decodifica nada: si la pista no tiene pasada profunda devuelve null y la
 * onda se queda como estaba.
 */
final class Sections {

    static final int INTRO = 0;
    static final int GROOVE = 1;
    static final int BUILD = 2;
    static final int DROP = 3;
    static final int BREAK = 4;
    static final int OUTRO = 5;

    /** Compases por bloque: una frase de 8 compases. */
    private static final int BLOCK = 8;
    /** Menos de 32 compases no da para un mapa fiable. */
    private static final int MIN_BARS = BLOCK * 4;

    static final class Section {
        final int type;
        final int startBar;
        final int endBar; // inclusivo

        Section(int type, int startBar, int endBar) {
            this.type = type;
            this.startBar = startBar;
            this.endBar = endBar;
        }

        String label() {
            return Sections.label(type);
        }
    }

    private Sections() {
    }

    static String label(int type) {
        switch (type) {
            case INTRO: return "INTRO";
            case BUILD: return "BUILD";
            case DROP: return "DROP";
            case BREAK: return "BREAK";
            case OUTRO: return "OUTRO";
            default: return "GROOVE";
        }
    }

    /** Secciones de la pista, o null si no hay analisis profundo utilizable. */
    static Section[] of(float[] energy, boolean deep) {
        if (!deep || energy == null || energy.length < MIN_BARS) return null;

        int blocks = energy.length / BLOCK;
        float[] mean = new float[blocks];
        float total = 0f;
        for (int b = 0; b < blocks; b++) {
            float sum = 0f;
            for (int i = 0; i < BLOCK; i++) sum += energy[b * BLOCK + i];
            mean[b] = sum / BLOCK;
            total += mean[b];
        }
        float avg = total / blocks;
        if (avg <= 0.01f) return null;

        int[] type = new int[blocks];
        for (int b = 0; b < blocks; b++) {
            float m = mean[b];
            float delta = b == 0 ? 0f : m - mean[b - 1];
            if (m < avg * 0.58f) {
                type[b] = BREAK;
            } else if (b > 0 && delta > Math.max(0.05f, avg * 0.14f)) {
                type[b] = BUILD;
            } else if (m > avg * 1.08f) {
                type[b] = DROP;
            } else {
                type[b] = GROOVE;
            }
        }

        // La entrada y la salida mandan: si arranca o termina flojo, es INTRO
        // u OUTRO aunque el RMS no llegue al umbral de BREAK.
        if (mean[0] < avg * 0.92f) {
            type[0] = INTRO;
            if (blocks > 3 && mean[1] < avg * 0.92f) type[1] = INTRO;
        }
        int last = blocks - 1;
        if (last > 1 && mean[last] < avg * 0.92f) {
            type[last] = OUTRO;
            if (last > 3 && mean[last - 1] < avg * 0.92f) type[last - 1] = OUTRO;
        }

        // Un bloque suelto distinto de sus vecinos es ruido de medicion.
        smooth(type);

        // Fusionar bloques consecutivos del mismo tipo en secciones.
        java.util.ArrayList<Section> out = new java.util.ArrayList<Section>();
        int start = 0;
        for (int b = 1; b <= blocks; b++) {
            if (b == blocks || type[b] != type[start]) {
                int startBar = start * BLOCK;
                int endBar = Math.min(energy.length, b * BLOCK) - 1;
                out.add(new Section(type[start], startBar, endBar));
                start = b;
            }
        }
        return out.toArray(new Section[0]);
    }

    /** Seccion que suena en un compas concreto, o null si no hay mapa. */
    static Section at(Section[] sections, int bar) {
        if (sections == null) return null;
        for (Section s : sections) {
            if (bar >= s.startBar && bar <= s.endBar) return s;
        }
        return null;
    }

    /** Compas (0..n) equivalente a un segundo de la pista. */
    static int barAt(double seconds, double bpmAtBar) {
        if (seconds <= 0 || bpmAtBar <= 0) return 0;
        return (int) (seconds * bpmAtBar / 240.0);
    }

    private static void smooth(int[] type) {
        for (int b = 1; b < type.length - 1; b++) {
            if (type[b] == type[b - 1] || type[b] == type[b + 1]) continue;
            if (type[b - 1] == type[b + 1]) type[b] = type[b - 1];
        }
    }
}
