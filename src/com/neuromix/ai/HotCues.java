package com.neuromix.ai;

/**
 * Ocho hot cues de una pista. Guarda segundos del archivo (no beats) porque la
 * rejilla puede corregirse a mano y el punto de audio no debe moverse.
 * Java puro para poder probarlo en JVM.
 */
final class HotCues {

    static final int SLOTS = 8;
    static final double EMPTY = -1;

    private final double[] sec = new double[SLOTS];

    HotCues() {
        clearAll();
    }

    static HotCues decode(String raw) {
        HotCues h = new HotCues();
        if (raw == null || raw.isEmpty()) return h;
        for (String part : raw.split(",")) {
            int colon = part.indexOf(':');
            if (colon <= 0) continue;
            try {
                int i = Integer.parseInt(part.substring(0, colon).trim());
                double v = Double.parseDouble(part.substring(colon + 1).trim());
                h.set(i, v);
            } catch (Exception ignored) {
            }
        }
        return h;
    }

    /** Formato estable: {@code 0:12.345,3:40.1}. Solo guarda los ocupados. */
    String encode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < SLOTS; i++) {
            if (sec[i] < 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(i).append(':').append(sec[i]);
        }
        return sb.toString();
    }

    boolean isSet(int i) {
        return valid(i) && sec[i] >= 0;
    }

    /** Segundos del cue, o {@link #EMPTY} si el pad esta libre. */
    double get(int i) {
        return valid(i) ? sec[i] : EMPTY;
    }

    /** Guarda el cue. Devuelve false si el indice o el segundo no valen. */
    boolean set(int i, double value) {
        if (!valid(i) || !(value >= 0) || Double.isNaN(value) || Double.isInfinite(value)) {
            return false;
        }
        sec[i] = value;
        return true;
    }

    void clear(int i) {
        if (valid(i)) sec[i] = EMPTY;
    }

    void clearAll() {
        for (int i = 0; i < SLOTS; i++) sec[i] = EMPTY;
    }

    /** Primer pad libre, o -1 si estan los ocho ocupados. */
    int firstEmpty() {
        for (int i = 0; i < SLOTS; i++) {
            if (sec[i] < 0) return i;
        }
        return -1;
    }

    int count() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) if (sec[i] >= 0) n++;
        return n;
    }

    private static boolean valid(int i) {
        return i >= 0 && i < SLOTS;
    }
}
