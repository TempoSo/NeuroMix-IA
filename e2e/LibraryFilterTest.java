package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas del buscador y los filtros de la biblioteca en JVM pura: texto libre,
 * tolerancia de BPM y match armónico de la rueda Camelot.
 */
public final class LibraryFilterTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    public static void main(String[] args) {
        // ---- Buscador ----
        check("vacio pasa", LibraryFilter.textMatch("Noche", "Ana", ""), null);
        check("null pasa", LibraryFilter.textMatch("Noche", "Ana", null), null);
        check("por titulo", LibraryFilter.textMatch("Noche de rumba", "Ana", "rumba"), null);
        check("por artista", LibraryFilter.textMatch("Noche", "Ana Torres", "torres"), null);
        check("mayusculas", LibraryFilter.textMatch("Noche", "Ana", "NOCHE"), null);
        check("sin tildes", LibraryFilter.textMatch("Corazón partío", "Ana", "corazon"), null);
        check("ene", LibraryFilter.textMatch("Año nuevo", "Ana", "ano"), null);
        check("no coincide", !LibraryFilter.textMatch("Noche", "Ana", "dia"), null);
        check("recorta espacios", LibraryFilter.textMatch("Noche", "Ana", "  noche "), null);
        check("espacios no filtran", LibraryFilter.textMatch("Noche", "Ana", "   "), null);

        // ---- BPM ----
        check("apagado pasa siempre", LibraryFilter.bpmMatch(0, 128, LibraryFilter.BPM_OFF), null);
        check("apagado sin datos", LibraryFilter.bpmMatch(0, 0, LibraryFilter.BPM_OFF), null);
        check("4% dentro", LibraryFilter.bpmMatch(132, 128, LibraryFilter.BPM_4), null);
        check("4% borde", LibraryFilter.bpmMatch(133.12, 128, LibraryFilter.BPM_4), null);
        check("4% fuera", !LibraryFilter.bpmMatch(134, 128, LibraryFilter.BPM_4), null);
        check("8% dentro", LibraryFilter.bpmMatch(137, 128, LibraryFilter.BPM_8), null);
        check("8% fuera", !LibraryFilter.bpmMatch(139, 128, LibraryFilter.BPM_8), null);
        check("16% dentro", LibraryFilter.bpmMatch(110, 128, LibraryFilter.BPM_16), null);
        check("pista sin bpm fuera", !LibraryFilter.bpmMatch(0, 128, LibraryFilter.BPM_8), null);
        check("referencia sin bpm fuera", !LibraryFilter.bpmMatch(128, 0, LibraryFilter.BPM_8), null);
        check("mitad de tempo fuera", !LibraryFilter.bpmMatch(64, 128, LibraryFilter.BPM_8), null);
        check("etiqueta apagada", "BPM: TODO".equals(LibraryFilter.bpmLabel(0)),
                LibraryFilter.bpmLabel(0));
        check("etiqueta 4", "BPM ±4%".equals(LibraryFilter.bpmLabel(1)), LibraryFilter.bpmLabel(1));
        check("paso desconocido apaga", LibraryFilter.tolerance(9) == 0.0,
                "" + LibraryFilter.tolerance(9));

        // ---- Match armonico (Camelot) ----
        check("misma clave", Camelot.compatible("8A", "8A"), null);
        check("relativa", Camelot.compatible("8A", "8B"), null);
        check("vecina +1", Camelot.compatible("8A", "9A"), null);
        check("vecina -1", Camelot.compatible("8A", "7A"), null);
        check("circulo 12->1", Camelot.compatible("12A", "1A"), null);
        check("circulo 1->12", Camelot.compatible("1B", "12B"), null);
        check("dos saltos no", !Camelot.compatible("8A", "10A"), null);
        check("otra letra y salto no", !Camelot.compatible("8A", "9B"), null);
        check("desde texto", Camelot.compatible("A min", "C maj"), null);
        check("texto incompatible", !Camelot.compatible("A min", "D# min"), null);
        check("sin tonalidad no", !Camelot.compatible("—", "8A"), null);
        check("null no", !Camelot.compatible(null, "8A"), null);
        check("numero", Camelot.number("8A") == 8, "" + Camelot.number("8A"));
        check("numero invalido", Camelot.number("13A") == 0, "" + Camelot.number("13A"));

        System.out.println("LibraryFilterTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
