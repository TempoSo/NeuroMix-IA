package com.neuromix.dj;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * El motor es la autoridad. Un plan que no cumple las reglas no se ejecuta:
 * se le devuelve el error al planificador (LLM o reglas) para que lo corrija.
 */
public final class PlanValidator {

    public static final Set<String> STYLES = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(
                    "FUNDIDO", "EQ", "FILTRO", "ECO", "DISUELVE",
                    "CRESCENDO", "FRENO", "BACKSPIN", "REVERSE")));

    public static final class Result {
        public final List<String> errors = new ArrayList<String>();
        public final List<String> warnings = new ArrayList<String>();

        public boolean ok() {
            return errors.isEmpty();
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            for (String e : errors) sb.append("ERROR ").append(e).append('\n');
            for (String w : warnings) sb.append("WARN  ").append(w).append('\n');
            return sb.toString();
        }
    }

    public static Result validate(SetPlan plan, Map<String, TrackCard> catalog, double maxBpmPct) {
        Result r = new Result();
        if (plan == null) {
            r.errors.add("plan nulo");
            return r;
        }
        if (plan.version <= 0) {
            r.errors.add("version debe ser > 0");
        }
        if (plan.cues.isEmpty()) {
            r.errors.add("plan sin cues");
        }

        Set<String> ids = new HashSet<String>();
        Map<String, Integer> lastBar = new HashMap<String, Integer>();

        for (Cue cue : plan.cues) {
            if (!ids.add(cue.id)) {
                r.errors.add("cue duplicado: " + cue.id);
            }
            if (cue.type == Cue.Type.NOTE) continue;

            TrackCard card = catalog.get(cue.trackId);
            if (card == null) {
                r.errors.add(cue.id + ": pista inexistente " + cue.trackId);
                continue;
            }
            if (cue.bar < 0 || cue.bar > card.durationBars) {
                r.errors.add(cue.id + ": bar " + cue.bar + " fuera de 0.." + card.durationBars);
            }
            Integer prev = lastBar.get(cue.trackId);
            if (prev != null && cue.bar < prev.intValue()) {
                r.errors.add(cue.id + ": cues desordenados en " + cue.trackId);
            }
            lastBar.put(cue.trackId, Integer.valueOf(cue.bar));

            if (cue.type == Cue.Type.TRANSITION) {
                String to = cue.param("to");
                TrackCard next = catalog.get(to);
                if (next == null) {
                    r.errors.add(cue.id + ": destino inexistente " + to);
                    continue;
                }
                if (to.equals(cue.trackId)) {
                    r.errors.add(cue.id + ": transicion a la misma pista");
                }
                if (!STYLES.contains(cue.param("style"))) {
                    r.errors.add(cue.id + ": estilo invalido " + cue.param("style"));
                }
                int bars = cue.intParam("bars", -1);
                if (bars < 4 || bars > 16) {
                    r.errors.add(cue.id + ": duracion " + bars + " fuera de 4..16");
                }
                if (bars > 0 && cue.bar + bars > card.durationBars + 8) {
                    r.errors.add(cue.id + ": la transicion no cabe en la pista");
                }
                double delta = Math.abs(next.bpm - card.bpm) / card.bpm * 100.0;
                if (delta > maxBpmPct) {
                    r.errors.add(cue.id + ": salto de BPM "
                            + String.format(java.util.Locale.ROOT, "%.1f", delta)
                            + "% (max " + maxBpmPct + "%)");
                }
                if (!camelotCompatible(card.camelot, next.camelot)) {
                    r.warnings.add(cue.id + ": " + card.camelot + " -> " + next.camelot
                            + " no armonico (el motor puede compensar, pero no es ideal)");
                }
                if (!card.hasMixPoint(cue.bar)) {
                    r.warnings.add(cue.id + ": bar " + cue.bar + " no es mix point");
                }
            } else if (cue.type == Cue.Type.FX) {
                double amount = cue.doubleParam("amount", 0.5);
                if (amount < 0.0 || amount > 1.0) {
                    r.errors.add(cue.id + ": amount " + amount + " fuera de 0..1");
                }
            }
        }
        return r;
    }

    /** Armonia de Camelot: misma, +-1, o relativa (mismo numero, otra letra). */
    public static boolean camelotCompatible(String a, String b) {
        if (a == null || b == null || a.length() < 2 || b.length() < 2) return false;
        if (a.equals(b)) return true;
        try {
            int na = Integer.parseInt(a.substring(0, a.length() - 1));
            int nb = Integer.parseInt(b.substring(0, b.length() - 1));
            char la = a.charAt(a.length() - 1);
            char lb = b.charAt(b.length() - 1);
            if (na == nb && la != lb) return true;
            int diff = Math.abs(na - nb);
            return diff == 1 || diff == 11;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
