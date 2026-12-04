package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/** Pruebas de los ocho hot cues y de su formato de persistencia. */
public final class HotCuesTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    public static void main(String[] args) {
        HotCues h = new HotCues();
        check("nuevo: 8 libres", h.count() == 0, "" + h.count());
        check("primer libre 0", h.firstEmpty() == 0, "" + h.firstEmpty());
        check("get libre", h.get(0) == HotCues.EMPTY, "" + h.get(0));

        check("set 0", h.set(0, 12.345), null);
        check("set 3", h.set(3, 40.1), null);
        check("set 7", h.set(7, 0), null);
        check("isSet 0", h.isSet(0), null);
        check("isSet 1 libre", !h.isSet(1), null);
        check("count 3", h.count() == 3, "" + h.count());
        check("firstEmpty 1", h.firstEmpty() == 1, "" + h.firstEmpty());

        check("indice -1", !h.set(-1, 5), null);
        check("indice 8", !h.set(8, 5), null);
        check("segundo negativo", !h.set(1, -2), null);
        check("segundo NaN", !h.set(1, Double.NaN), null);
        check("get fuera", h.get(9) == HotCues.EMPTY, null);

        String raw = h.encode();
        check("encode ordenado", "0:12.345,3:40.1,7:0.0".equals(raw), raw);

        HotCues back = HotCues.decode(raw);
        check("decode cuenta", back.count() == 3, "" + back.count());
        check("decode 0", back.get(0) == 12.345, "" + back.get(0));
        check("decode 3", back.get(3) == 40.1, "" + back.get(3));
        check("decode 7", back.get(7) == 0, "" + back.get(7));
        check("roundtrip estable", raw.equals(back.encode()), back.encode());

        check("decode vacio", HotCues.decode("").count() == 0, null);
        check("decode nulo", HotCues.decode(null).count() == 0, null);
        check("decode basura", HotCues.decode("x,y:,2:z,4:9.5").count() == 1,
                "" + HotCues.decode("x,y:,2:z,4:9.5").count());
        check("decode indices fuera", HotCues.decode("12:3,-1:4,5:6").count() == 1,
                "" + HotCues.decode("12:3,-1:4,5:6").count());

        h.clear(3);
        check("clear 3", !h.isSet(3), null);
        check("clear fuera de rango no rompe", !h.isSet(3), null);
        h.clear(99);
        h.clearAll();
        check("clearAll", h.count() == 0, "" + h.count());

        System.out.println("HotCuesTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
