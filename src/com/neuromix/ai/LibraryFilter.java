package com.neuromix.ai;

/**
 * Reglas del buscador y de los filtros de la biblioteca: texto libre, BPM
 * relativo a la pista que suena y match armónico. Sin Android a propósito, para
 * poder probarlas en JVM con {@code LibraryFilterTest}.
 */
final class LibraryFilter {

    /** Paso 0 = filtro de BPM apagado. */
    static final int BPM_OFF = 0;
    static final int BPM_4 = 1;
    static final int BPM_8 = 2;
    static final int BPM_16 = 3;
    static final int BPM_STEPS = 4;

    private LibraryFilter() {
    }

    /** Tolerancia relativa del paso (0,04 = ±4 %). */
    static double tolerance(int step) {
        switch (step) {
            case BPM_4: return 0.04;
            case BPM_8: return 0.08;
            case BPM_16: return 0.16;
            default: return 0.0;
        }
    }

    static String bpmLabel(int step) {
        switch (step) {
            case BPM_4: return "BPM ±4%";
            case BPM_8: return "BPM ±8%";
            case BPM_16: return "BPM ±16%";
            default: return "BPM: TODO";
        }
    }

    /** Busca en nombre y artista, sin acentos ni mayúsculas. */
    static boolean textMatch(String name, String artist, String query) {
        if (query == null) return true;
        String q = fold(query.trim());
        if (q.isEmpty()) return true;
        return fold(name).contains(q) || fold(artist).contains(q);
    }

    /**
     * true si la pista cae dentro de la tolerancia del paso. Sin BPM conocido no
     * puede cumplir el filtro: mejor esconderla que mentir.
     */
    static boolean bpmMatch(double bpm, double reference, int step) {
        double tol = tolerance(step);
        if (tol <= 0.0) return true;
        if (bpm <= 0 || reference <= 0) return false;
        // El epsilon evita que el borde exacto (±4 % de 128 = 133,12) se caiga
        // por redondeo de coma flotante.
        return Math.abs(bpm - reference) <= reference * tol + 1e-9;
    }

    /** Minúsculas y sin tildes, para que "corazon" encuentre "Corazón". */
    static String fold(String value) {
        if (value == null) return "";
        String s = value.toLowerCase(java.util.Locale.ROOT);
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case 'á': case 'à': case 'ä': case 'â': out.append('a'); break;
                case 'é': case 'è': case 'ë': case 'ê': out.append('e'); break;
                case 'í': case 'ì': case 'ï': case 'î': out.append('i'); break;
                case 'ó': case 'ò': case 'ö': case 'ô': out.append('o'); break;
                case 'ú': case 'ù': case 'ü': case 'û': out.append('u'); break;
                case 'ñ': out.append('n'); break;
                default: out.append(c);
            }
        }
        return out.toString();
    }
}
