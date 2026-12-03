package com.neuromix.dj;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Fachada unica del DJ. Es lo que la UI, el servicio Android y las tools de
 * Nexo usan por igual:
 *
 *   estado  -> stateJson()
 *   cerebro -> brief() + context()
 *   plan    -> propose(json) / commit(json) / cancel()
 *   directo -> forceTransition()
 *
 * No es thread-safe: se llama desde el hilo del motor. El planificador corre
 * fuera (ver el patron en DjConsole) y vuelve con un plan ya hecho.
 */
public final class DjSession {

    public static final class Result {
        public final boolean ok;
        public final List<String> errors;
        public final List<String> warnings;
        public final SetPlan plan;

        Result(boolean ok, List<String> errors, List<String> warnings, SetPlan plan) {
            this.ok = ok;
            this.errors = errors;
            this.warnings = warnings;
            this.plan = plan;
        }

        @Override
        public String toString() {
            if (ok) {
                return "OK" + (warnings.isEmpty() ? "" : " (" + warnings.size() + " avisos)");
            }
            return "ERROR: " + (errors.isEmpty() ? "desconocido" : errors.get(0));
        }
    }

    private final EnginePort engine;
    private final Library library;
    private final SetDirector director;
    private final Consumer<String> log;
    private final PlanRunner runner;
    private final List<String> history = new ArrayList<String>();

    private String lastSeenTrack;
    private int versionCounter;
    private int maxCues = 6;
    private int leadBars = 64;

    public DjSession(EnginePort engine, Library library, SetDirector director, Consumer<String> log) {
        this.engine = engine;
        this.library = library;
        this.director = director;
        this.log = log == null ? (s -> { }) : log;
        this.runner = new PlanRunner(engine, library.map(), this.log);
        this.runner.onReplan(() -> this.log.accept("REPLAN: el plan quedo obsoleto"));
        syncHistory();
    }

    public PlanRunner runner() {
        return runner;
    }

    public Library library() {
        return library;
    }

    public SetDirector director() {
        return director;
    }

    public void setMaxCues(int maxCues) {
        this.maxCues = Math.max(2, Math.min(12, maxCues));
    }

    public int maxCues() {
        return maxCues;
    }

    public void setLeadBars(int leadBars) {
        this.leadBars = Math.max(8, leadBars);
    }

    public int leadBars() {
        return leadBars;
    }

    public List<String> history() {
        return new ArrayList<String>(history);
    }

    public int nextTrackIndex() {
        return history.size();
    }

    // --------------------------------------------------------------- ciclo

    public void tick() {
        runner.tick();
        syncHistory();
    }

    private void syncHistory() {
        String now = engine.currentTrack();
        if (now == null) return;
        if (!now.equals(lastSeenTrack)) {
            lastSeenTrack = now;
            history.add(now);
            log.accept("AHORA: " + now + " (" + history.size() + "ª pista del set)");
        }
    }

    public boolean needsPlan() {
        return runner.needsPlan(leadBars);
    }

    public boolean hasPlan() {
        return runner.hasActivePlan();
    }

    public int bar() {
        return runner.currentBar();
    }

    public int beat() {
        String now = engine.currentTrack();
        if (now == null) return 1;
        double bpm = engine.bpm(now);
        double pos = engine.positionSec(now);
        if (bpm <= 0) return 1;
        return ((int) Math.floor(pos * bpm / 60.0)) % 4 + 1;
    }

    // -------------------------------------------------------------- estado

    public String stateJson() {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        String now = engine.currentTrack();
        TrackCard card = library.get(now);
        int bar = bar();

        root.put("playing", Boolean.valueOf(now != null && engine.isPlaying(now)));
        root.put("bar", Integer.valueOf(Math.max(0, bar)));
        root.put("beat", Integer.valueOf(beat()));
        root.put("energy", Double.valueOf(card == null ? 0.5 : card.energyAt(bar)));
        root.put("phase", director.phase(nextTrackIndex()));
        root.put("targetEnergy", Double.valueOf(director.targetEnergy(nextTrackIndex())));
        root.put("played", new ArrayList<String>(history));

        if (card != null) {
            Map<String, Object> track = new LinkedHashMap<String, Object>();
            track.put("id", card.id);
            track.put("artist", card.artist);
            track.put("title", card.title);
            track.put("bpm", Double.valueOf(card.bpm));
            track.put("camelot", card.camelot);
            track.put("durationBars", Integer.valueOf(card.durationBars));
            track.put("section", card.sectionAt(bar) == null ? "" : card.sectionAt(bar).label);
            root.put("track", track);
        }

        List<Object> decks = new ArrayList<Object>();
        if (engine instanceof DeckAware) {
            DeckAware aware = (DeckAware) engine;
            for (int d = 0; d < aware.decks(); d++) {
                Map<String, Object> deck = new LinkedHashMap<String, Object>();
                String id = aware.deckTrack(d);
                deck.put("slot", d == 0 ? "A" : "B");
                deck.put("track", id);
                deck.put("playing", Boolean.valueOf(aware.deckPlaying(d)));
                deck.put("active", Boolean.valueOf(aware.deckActive(d)));
                deck.put("bar", Integer.valueOf(aware.deckBar(d)));
                decks.add(deck);
            }
        }
        root.put("decks", decks);

        Map<String, Object> plan = new LinkedHashMap<String, Object>();
        plan.put("active", Boolean.valueOf(runner.hasActivePlan()));
        plan.put("version", Integer.valueOf(runner.activeVersion()));
        plan.put("pending", Integer.valueOf(runner.pendingCues().size()));
        Cue nextCue = nextCueFor(now);
        plan.put("nextCueBar", Integer.valueOf(nextCue == null ? -1 : nextCue.bar));
        plan.put("nextCueIn", Integer.valueOf(nextCue == null ? -1
                : Math.max(0, nextCue.bar - bar)));
        root.put("plan", plan);

        return Json.write(root);
    }

    private Cue nextCueFor(String trackId) {
        if (trackId == null) return null;
        Cue best = null;
        for (Cue cue : runner.pendingCues()) {
            if (!cue.trackId.equals(trackId)) continue;
            if (best == null || cue.bar < best.bar) best = cue;
        }
        return best;
    }

    // ------------------------------------------------------------- cerebro

    public PlannerContext context() {
        String now = engine.currentTrack();
        TrackCard card = library.get(now);
        int index = nextTrackIndex();
        double target = director.targetEnergy(index);
        String phase = director.phase(index);
        int bar = card == null ? 0 : bar();

        List<String> recent = new ArrayList<String>();
        for (int i = Math.max(0, history.size() - 3); i < history.size(); i++) {
            recent.add(history.get(i));
        }

        List<TrackCard> candidates;
        if (card == null) {
            candidates = new ArrayList<TrackCard>(library.all());
        } else {
            candidates = library.candidates(card, recent, target, 10.0, 8);
            if (candidates.isEmpty()) {
                candidates = library.compatible(card, 10.0, false);
            }
        }
        return new PlannerContext(library, card, bar, beat(), target, phase,
                index, recent, candidates, maxCues, 10.0);
    }

    /** Texto listo para pegar en el prompt del LLM. */
    public String brief() {
        PlannerContext ctx = context();
        StringBuilder sb = new StringBuilder();
        sb.append("You are the DJ brain of a pocket DJ. You never touch audio or timing;\n");
        sb.append("you emit a plan in musical bars. The engine executes it sample-accurately.\n\n");

        sb.append("SESSION\n");
        if (ctx.current == null) {
            sb.append("  no track playing\n");
        } else {
            sb.append("  now: ").append(ctx.current.id).append(" \"")
              .append(ctx.current.artist).append(" - ").append(ctx.current.title)
              .append("\" | ").append(fmtBpm(ctx.current.bpm)).append(" BPM | ")
              .append(ctx.current.camelot).append(" | bar ").append(ctx.bar)
              .append("/").append(ctx.current.durationBars).append(" | beat ")
              .append(ctx.beat).append(" | energy ").append(fmt(ctx.energyNow))
              .append(" | section ").append(sectionLabel(ctx.current, ctx.bar)).append("\n");
            sb.append("  bars remaining in this track: ").append(ctx.barsRemaining).append("\n");
        }
        sb.append("  set phase: ").append(ctx.phase)
          .append(" | target energy for next track: ").append(fmt(ctx.targetEnergy)).append("\n");
        sb.append("  already played: ").append(ctx.recentTracks.isEmpty()
                ? "none" : join(ctx.recentTracks)).append("\n\n");

        sb.append("RULES\n");
        sb.append("  - emit 3 to ").append(maxCues).append(" cues covering the current and next track\n");
        sb.append("  - use ONLY track ids from CANDIDATES\n");
        sb.append("  - transitions ONLY at the mixPoints listed for that track\n");
        sb.append("  - bpm jump <= ").append(fmt(ctx.maxBpmPct)).append("% and camelot compatible\n");
        sb.append("  - transition bars between 4 and 16\n");
        sb.append("  - prefer a transition that moves energy toward the target\n");
        sb.append("  - \"why\": one short sentence in Spanish\n\n");

        sb.append("OUTPUT: strict JSON, no markdown, no comments\n");
        sb.append("{\"cues\":[{\"id\":\"c1\",\"track\":\"<id>\",\"bar\":104,\"do\":\"transition\",")
          .append("\"to\":\"<id>\",\"style\":\"EQ\",\"bars\":8,\"why\":\"...\"}]}\n\n");

        sb.append("CANDIDATES\n");
        sb.append(library.cardsJson(ctx.candidates)).append("\n");
        return sb.toString();
    }

    private static String sectionLabel(TrackCard card, int bar) {
        TrackCard.Section section = card.sectionAt(bar);
        return section == null ? "?" : section.label;
    }

    private static String join(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    // --------------------------------------------------------------- plan

    public Result propose(String json) {
        SetPlan decoded;
        try {
            decoded = PlanCodec.decode(json);
        } catch (PlanCodec.Error e) {
            return error(e.getMessage());
        }
        SetPlan candidate = withNextVersion(decoded);
        PlanValidator.Result validation = PlanValidator.validate(candidate, library.map(), 10.0);
        return new Result(validation.ok(), validation.errors, validation.warnings, candidate);
    }

    public Result commit(String json) {
        SetPlan decoded;
        try {
            decoded = PlanCodec.decode(json);
        } catch (PlanCodec.Error e) {
            log.accept("PLAN ILEGIBLE: " + e.getMessage());
            return error(e.getMessage());
        }
        return commitPlan(decoded);
    }

    public Result commitPlan(SetPlan decoded) {
        if (decoded == null) return error("plan nulo");
        SetPlan candidate = withNextVersion(decoded);
        PlanValidator.Result validation = PlanValidator.validate(candidate, library.map(), 10.0);
        if (!validation.ok()) {
            log.accept("PLAN RECHAZADO: " + validation.errors.get(0));
            return new Result(false, validation.errors, validation.warnings, candidate);
        }
        boolean ok = runner.commit(candidate);
        if (ok) versionCounter = candidate.version;
        return new Result(ok, validation.errors, validation.warnings, candidate);
    }

    private SetPlan withNextVersion(SetPlan decoded) {
        return new SetPlan(versionCounter + 1, decoded.name, decoded.cues);
    }

    public void cancel() {
        runner.cancel("peticion del cerebro");
    }

    public boolean forceTransition(String trackId, String style) {
        String now = engine.currentTrack();
        if (now == null || trackId == null) return false;
        if (now.equals(trackId)) return false;
        if (!library.contains(trackId)) {
            log.accept("FORCE rechazado: pista inexistente " + trackId);
            return false;
        }
        String use = style == null || style.isEmpty() ? "EQ" : style;
        engine.beginTransition(now, trackId, use, 8);
        log.accept("FORCE TRANSICION " + now + " -> " + trackId + " [" + use + "]");
        return true;
    }

    private Result error(String message) {
        List<String> errors = new ArrayList<String>();
        errors.add(message);
        return new Result(false, errors, new ArrayList<String>(), null);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String fmtBpm(double bpm) {
        return String.format(Locale.ROOT, "%.0f", bpm);
    }
}
