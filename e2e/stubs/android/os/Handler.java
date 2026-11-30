package android.os;

import java.util.ArrayList;
import java.util.List;

/** Handler mínimo para ejecutar AutomixController en JVM, sin Android. */
public class Handler {
    public final List<Runnable> pending = new ArrayList<Runnable>();

    public Handler() { }

    public void post(Runnable r) {
        if (r != null) pending.add(r);
    }

    public boolean postDelayed(Runnable r, long delayMillis) {
        post(r);
        return true;
    }

    public void removeCallbacks(Runnable r) {
        pending.remove(r);
    }

    /** Ejecuta las tareas encoladas. Con transitionStart rewound, basta una pasada. */
    public int drain() {
        int n = 0;
        while (!pending.isEmpty()) {
            Runnable r = pending.remove(0);
            r.run();
            n++;
            if (n > 1000) throw new IllegalStateException("demasiadas tareas encoladas");
        }
        return n;
    }
}
