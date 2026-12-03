package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas del mapa de secciones y de la tonalidad Camelot en JVM pura.
 * No sustituyen a mirar la onda en el movil; comprueban la logica.
 */
public final class SectionsTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static float[] flat(int bars, float value) {
        float[] e = new float[bars];
        for (int i = 0; i < bars; i++) e[i] = value;
        return e;
    }

    private static boolean covered(Sections.Section[] secs, int bars) {
        if (secs == null || secs.length == 0) return false;
        int next = 0;
        for (Sections.Section s : secs) {
            if (s.startBar != next) return false;
            if (s.endBar < s.startBar) return false;
            next = s.endBar + 1;
        }
        return next == bars;
    }

    private static boolean has(Sections.Section[] secs, int type) {
        if (secs == null) return false;
        for (Sections.Section s : secs) if (s.type == type) return true;
        return false;
    }

    private static int count(Sections.Section[] secs, int type) {
        if (secs == null) return 0;
        int n = 0;
        for (Sections.Section s : secs) if (s.type == type) n++;
        return n;
    }

    public static void main(String[] args) {
        // Sin pasada profunda no hay mapa.
        check("sin datos", Sections.of(null, true) == null, null);
        check("pista corta", Sections.of(flat(16, 0.5f), true) == null, null);
        check("pasada rapida", Sections.of(flat(96, 0.5f), false) == null, null);

        // Energia plana: todo GROOVE y sin huecos.
        Sections.Section[] flatMap = Sections.of(flat(96, 0.6f), true);
        check("plana no nula", flatMap != null, null);
        check("plana cubre la pista", covered(flatMap, 96), null);
        check("plana es groove", flatMap.length == 1 && flatMap[0].type == Sections.GROOVE,
                flatMap == null ? "null" : flatMap.length + " secciones");

        // Entrada floja: INTRO al principio.
        float[] intro = flat(96, 0.6f);
        for (int i = 0; i < 16; i++) intro[i] = 0.08f;
        Sections.Section[] introMap = Sections.of(intro, true);
        check("intro detectada", has(introMap, Sections.INTRO), null);
        check("intro empieza en 0", introMap != null && introMap[0].type == Sections.INTRO,
                introMap == null ? "null" : "tipo " + introMap[0].type);

        // Subida clara a mitad: BUILD y DROP.
        float[] ramp = new float[128];
        for (int b = 0; b < 128; b++) {
            ramp[b] = b < 32 ? 0.15f : b < 64 ? 0.35f : b < 80 ? 0.7f : 0.95f;
        }
        Sections.Section[] rampMap = Sections.of(ramp, true);
        check("build detectado", has(rampMap, Sections.BUILD), null);
        check("drop detectado", has(rampMap, Sections.DROP), null);
        check("rampa cubre la pista", covered(rampMap, 128), null);

        // Bajon en medio: BREAK.
        float[] dip = flat(128, 0.7f);
        for (int i = 56; i < 72; i++) dip[i] = 0.12f;
        Sections.Section[] dipMap = Sections.of(dip, true);
        check("break detectado", has(dipMap, Sections.BREAK), null);
        check("break cubre la pista", covered(dipMap, 128), null);

        // Salida floja: OUTRO al final.
        float[] outro = flat(96, 0.6f);
        for (int i = 80; i < 96; i++) outro[i] = 0.08f;
        Sections.Section[] outroMap = Sections.of(outro, true);
        check("outro detectada", has(outroMap, Sections.OUTRO), null);

        // Un bloque suelto distinto se funde con los vecinos (ruido).
        float[] noise = flat(96, 0.6f);
        noise[40] = 0.05f;
        Sections.Section[] noiseMap = Sections.of(noise, true);
        check("ruido de un bloque se funde", count(noiseMap, Sections.BREAK) == 0,
                "breaks " + count(noiseMap, Sections.BREAK));

        // barAt / at
        check("barAt 0", Sections.barAt(0, 120) == 0, null);
        check("barAt 4 s a 120", Sections.barAt(4, 120) == 2, null);
        Sections.Section sec = new Sections.Section(Sections.DROP, 16, 23);
        check("etiqueta drop", "DROP".equals(sec.label()), sec.label());
        check("at dentro", Sections.at(new Sections.Section[]{sec}, 20) == sec, null);
        check("at fuera", Sections.at(new Sections.Section[]{sec}, 24) == null, null);
        check("at sin mapa", Sections.at(null, 0) == null, null);

        // ---- Camelot ----
        check("C maj", "8B".equals(Camelot.fromKey("C maj")), Camelot.fromKey("C maj"));
        check("A min", "8A".equals(Camelot.fromKey("A min")), Camelot.fromKey("A min"));
        check("F# min", "11A".equals(Camelot.fromKey("F# min")), Camelot.fromKey("F# min"));
        check("Bb maj", "6B".equals(Camelot.fromKey("Bb maj")), Camelot.fromKey("Bb maj"));
        check("ya camelot", "8A".equals(Camelot.fromKey("8A")), Camelot.fromKey("8A"));
        check("camelot minuscula", "8A".equals(Camelot.fromKey("8a")), Camelot.fromKey("8a"));
        check("vacia", "".equals(Camelot.fromKey("")), Camelot.fromKey(""));
        check("guion", "".equals(Camelot.fromKey("—")), Camelot.fromKey("—"));
        check("desconocida", "".equals(Camelot.fromKey("H min")), Camelot.fromKey("H min"));
        check("pc C", Camelot.pitchClass("C") == 0, "" + Camelot.pitchClass("C"));
        check("pc C#", Camelot.pitchClass("C#") == 1, "" + Camelot.pitchClass("C#"));
        check("pc Db", Camelot.pitchClass("Db") == 1, "" + Camelot.pitchClass("Db"));
        check("pc Cb", Camelot.pitchClass("Cb") == 11, "" + Camelot.pitchClass("Cb"));
        check("pc B#", Camelot.pitchClass("B#") == 0, "" + Camelot.pitchClass("B#"));

        System.out.println("SectionsTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
