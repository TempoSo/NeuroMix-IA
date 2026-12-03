package com.neuromix.dj;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Planificador de reglas: ocupa el lugar del LLM mientras no hay modelo.
 *
 * No pretende ser un buen DJ. Pretende demostrar que un plan generado
 * automaticamente pasa la validacion y suena en los compases correctos.
 * Cuando Nexo este listo, se sustituye por un {@code LlmPlanner} que devuelve
 * el mismo {@link SetPlan}.
 */
public final class RulePlanner implements DjPlanner {

    private final Library library;

    public RulePlanner(Library library) {
        this.library = library;
    }

    public RulePlanner(Map<String, TrackCard> catalog) {
        this(new Library(catalog.values()));
    }

    @Override
    public String name() {
        return "reglas";
    }

    @Override
    public SetPlan plan(PlannerContext context) {
        if (context == null || context.currentTrackId == null) return null;
        int transitions = context.maxCues >= 6 ? 2 : 1;
        return build(context.currentTrackId, transitions, 1, context.targetEnergy);
    }

    /** Compatibilidad con el Demo original. */
    public SetPlan plan(String startTrackId, int transitions, int version) {
        return build(startTrackId, transitions, version, 0.7);
    }

    private SetPlan build(String startTrackId, int transitions, int version,
                          double targetEnergy) {
        List<Cue> cues = new ArrayList<Cue>();
        Set<String> used = new HashSet<String>();
        String current = startTrackId;
        used.add(current);

        for (int i = 0; i < transitions; i++) {
            TrackCard from = library.get(current);
            if (from == null) break;
            TrackCard next = chooseNext(from, used, targetEnergy);
            if (next == null) break;

            int bars = chooseBars(from, next);
            int bar = chooseBar(from, bars);
            if (bar < 0) break;

            String style = chooseStyle(from, next);
            cues.add(Cue.transition(
                    "v" + version + "-t" + (i + 1),
                    from.id, bar, next.id, style, bars,
                    String.format(Locale.ROOT,
                            "%s -> %s: %s, %s->%s, %+.1f%% BPM",
                            from.id, next.id, style, from.camelot, next.camelot,
                            (next.bpm - from.bpm) / from.bpm * 100.0)));

            TrackCard.Section build = section(next, "BUILD");
            if (build != null && build.startBar >= bars + 8) {
                cues.add(Cue.fx("v" + version + "-f" + (i + 1), next.id,
                        build.startBar, "filter", 0.45, 8,
                        "abre filtro en el build de " + next.title));
            }

            TrackCard.Section drop = section(next, "DROP");
            if (drop != null && drop.startBar >= bars + 8) {
                cues.add(Cue.drop("v" + version + "-d" + (i + 1), next.id,
                        drop.startBar, "drop de " + next.title + " ya mezclado"));
            }

            current = next.id;
            used.add(current);
        }
        return new SetPlan(version, "rule-" + startTrackId, cues);
    }

    private TrackCard chooseNext(TrackCard from, Set<String> used, double targetEnergy) {
        List<TrackCard> candidates = library.candidates(from, used, targetEnergy, 10.0, 8);
        return candidates.isEmpty() ? null : candidates.get(0);
    }

    private static int chooseBar(TrackCard from, int bars) {
        int limit = from.durationBars - bars - 2;
        int bar = from.lastMixPointBefore(limit);
        if (bar >= 0) return bar;
        int fallback = (limit / 8) * 8;
        return fallback >= 8 ? fallback : -1;
    }

    private static int chooseBars(TrackCard from, TrackCard next) {
        double bpmPct = Math.abs(next.bpm - from.bpm) / from.bpm * 100.0;
        boolean calm = Math.abs(averageEnergy(next) - averageEnergy(from)) < 0.1 && bpmPct < 2.0;
        return calm ? 16 : 8;
    }

    private static String chooseStyle(TrackCard from, TrackCard next) {
        double bpmPct = Math.abs(next.bpm - from.bpm) / from.bpm * 100.0;
        double delta = averageEnergy(next) - averageEnergy(from);
        if (from.camelot.equals(next.camelot) && bpmPct < 1.5) return "FUNDIDO";
        if (delta > 0.18) return "CRESCENDO";
        if (bpmPct > 4.0) return "FILTRO";
        if (delta < -0.12) return "ECO";
        return "EQ";
    }

    private static double averageEnergy(TrackCard card) {
        if (card.sections.isEmpty()) return 0.5;
        double total = 0;
        for (TrackCard.Section s : card.sections) total += s.energy;
        return total / card.sections.size();
    }

    private static TrackCard.Section section(TrackCard card, String label) {
        for (TrackCard.Section s : card.sections) {
            if (s.label.equals(label)) return s;
        }
        return null;
    }
}
