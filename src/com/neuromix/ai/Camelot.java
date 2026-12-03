package com.neuromix.ai;

import java.util.Locale;

/**
 * Tonalidad en notación Camelot ("8A", "8B"), la que usan los DJ para saber
 * qué temas pegan entre sí: mismo número con otra letra es la relativa, y los
 * números vecinos están a un semitono.
 *
 * Es una tabla cerrada: si la tonalidad no se reconoce se devuelve cadena
 * vacía y el deck simplemente no la muestra.
 */
final class Camelot {

    private static final String[] MAJOR = {
            "8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B"
    };
    // C, Db, D, Eb, E, F, F#, G, Ab, A, Bb, B

    private static final String[] MINOR = {
            "5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A"
    };
    // C, C#, D, Eb, E, F, F#, G, G#, A, Bb, B

    private Camelot() {
    }

    /** "C maj" -> "8B"; "A min" -> "8A"; desconocido -> "". */
    static String fromKey(String key) {
        if (key == null) return "";
        String value = key.trim().toUpperCase(Locale.ROOT);
        if (value.isEmpty() || value.equals("—") || value.equals("-")) return "";
        if (isCamelot(value)) return value;

        boolean minor = value.contains("MIN");
        String root = value.split("\\s+")[0];
        int pc = pitchClass(root);
        if (pc < 0) return "";
        return minor ? MINOR[pc] : MAJOR[pc];
    }

    /** Devuelve 0..11 para C..B, o -1 si no se reconoce. */
    static int pitchClass(String root) {
        if (root == null) return -1;
        String r = root.trim().toUpperCase(Locale.ROOT);
        if (r.isEmpty()) return -1;

        char letter = r.charAt(0);
        int base;
        switch (letter) {
            case 'C': base = 0; break;
            case 'D': base = 2; break;
            case 'E': base = 4; break;
            case 'F': base = 5; break;
            case 'G': base = 7; break;
            case 'A': base = 9; break;
            case 'B': base = 11; break;
            default: return -1;
        }
        for (int i = 1; i < r.length(); i++) {
            char c = r.charAt(i);
            if (c == '#') base++;
            else if (c == 'B' || c == '♭') base--;
        }
        base %= 12;
        if (base < 0) base += 12;
        return base;
    }

    /**
     * Match armónico de la rueda: misma clave, vecina (±1 con la misma letra) o
     * la relativa (mismo número con la otra letra). 12 y 1 son vecinas porque
     * la rueda es un círculo.
     */
    static boolean compatible(String aRaw, String bRaw) {
        String a = fromKey(aRaw);
        String b = fromKey(bRaw);
        if (a.isEmpty() || b.isEmpty()) return false;
        int na = number(a);
        int nb = number(b);
        char la = a.charAt(a.length() - 1);
        char lb = b.charAt(b.length() - 1);
        if (na == nb) return true;
        if (la != lb) return false;
        int diff = Math.abs(na - nb);
        return diff == 1 || diff == 11;
    }

    /** Número de la clave Camelot ("8A" -> 8), o 0 si no lo es. */
    static int number(String camelot) {
        if (!isCamelot(camelot)) return 0;
        try {
            return Integer.parseInt(camelot.substring(0, camelot.length() - 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** true si ya viene en Camelot ("8A"). */
    static boolean isCamelot(String value) {
        if (value == null || value.length() < 2) return false;
        char last = value.charAt(value.length() - 1);
        if (last != 'A' && last != 'B') return false;
        try {
            int n = Integer.parseInt(value.substring(0, value.length() - 1));
            return n >= 1 && n <= 12;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
