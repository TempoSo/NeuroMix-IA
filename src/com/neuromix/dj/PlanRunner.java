package com.neuromix.dj;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Ejecutor de planes. Es deliberadamente tonto: no decide musica, solo dispara
 * cues cuando el reloj musical llega al compas indicado.
 *
 * Reglas que lo hacen seguro:
 *  - version monotona: un plan viejo nunca pisa a uno nuevo
 *  - idempotencia: un cue no se dispara dos veces
 *  - preload: la pista entrante se prepara N compases antes
 *  - pausa: si el deck no suena, no dispara
 *  - drift: si hay seek hacia atras o salto externo de pista, invalida
 *  - tardanza: los FX/drops tardios se saltan; las transiciones se ejecutan
 */
public final class PlanRunner {

    public static final int DEFAULT_PRELOAD_LEAD_BARS = 8;
    public static final int DEFAULT_LATE_TOLERANCE_BARS = 2;

    /** Eventos estructurados para la UI o para telemetria. */
    public interface Listener {
        default void onCueFired(Cue cue) { }
        default void onCueSkipped(Cue cue) { }
        default void onPreload(String trackId, int bar) { }
        default void onPlanChanged(String message, boolean ok) { }
    }

    private final EnginePort engine;
    private final Map<String, TrackCard> catalog;
    private final Consumer<String> log;

    private SetPlan plan;
    private int highestVersion = 0;
    private final Set<String> fired = new HashSet<String>();
    private final Set<String> preloaded = new HashSet<String>();
    private final Set<String> enteredViaPlan = new HashSet<String>();
    private String lastTrack;
    private int lastBar = -1;
    private int preloadLeadBars = DEFAULT_PRELOAD_LEAD_BARS;
    private int lateToleranceBars = DEFAULT_LATE_TOLERANCE_BARS;
    private Runnable onReplan;
    private Listener listener = new Listener() { };

    public PlanRunner(EnginePort engine, Map<String, TrackCard> catalog, Consumer<String> log) {
        this.engine = engine;
        this.catalog = catalog;
        this.log = log == null ? (s -> { }) : log;
    }

    public void setPreloadLeadBars(int bars) {
        this.preloadLeadBars = Math.max(1, bars);
    }

    public void setLateToleranceBars(int bars) {
        this.lateToleranceBars = Math.max(0, bars);
    }

    public void onReplan(Runnable callback) {
        this.onReplan = callback;
    }

    public void setListener(Listener listener) {
        this.listener = listener == null ? new Listener() { } : listener;
    }

    public boolean hasActivePlan() {
        return plan != null;
    }

    public int activeVersion() {
        return plan == null ? -1 : plan.version;
    }

    public SetPlan activePlan() {
        return plan;
    }

    public boolean isFired(String cueId) {
        return fired.contains(cueId);
    }

    public int firedCount() {
        return fired.size();
    }

    public int currentBar() {
        String now = engine.currentTrack();
        return now == null ? -1 : barOf(now);
    }

    public List<Cue> pendingCues() {
        List<Cue> out = new ArrayList<Cue>();
        if (plan == null) return out;
        for (Cue cue : plan.cues) {
            if (!fired.contains(cue.id)) out.add(cue);
        }
        return out;
    }

    /**
     * ¿Hace falta un plan nuevo? Si la pista actual no tiene una transicion
     * pendiente y queda menos de {@code leadBars} para el final, si.
     */
    public boolean needsPlan(int leadBars) {
        if (plan == null) return true;
        String now = engine.currentTrack();
        if (now == null) return false;
        if (engine.isTransitioning()) return false;
        TrackCard card = catalog.get(now);
        if (card == null) return true;
        for (Cue cue : plan.cues) {
            if (!fired.contains(cue.id) && cue.trackId.equals(now)
                    && cue.type == Cue.Type.TRANSITION) {
                return false;
            }
        }
        int bar = barOf(now);
        return card.durationBars - bar <= leadBars;
    }

    /** Valida y activa un plan. Devuelve false si es invalido o si es viejo. */
    public boolean commit(SetPlan candidate) {
        PlanValidator.Result result = PlanValidator.validate(candidate, catalog, 10.0);
        if (!result.ok()) {
            String first = result.errors.get(0);
            log.accept("PLAN RECHAZADO v" + (candidate == null ? -1 : candidate.version)
                    + ": " + first);
            for (String w : result.warnings) log.accept("  " + w);
            listener.onPlanChanged("rechazado: " + first, false);
            return false;
        }
        if (candidate.version <= highestVersion) {
            log.accept("PLAN IGNORADO v" + candidate.version
                    + " (ya hay v" + highestVersion + ")");
            listener.onPlanChanged("ignorado por version", false);
            return false;
        }
        highestVersion = candidate.version;
        plan = candidate;
        fired.clear();
        preloaded.clear();
        enteredViaPlan.clear();
        lastTrack = engine.currentTrack();
        lastBar = lastTrack == null ? -1 : barOf(lastTrack);

        // Los cues que ya quedaron atras no se disparan: el plan empieza "ahora".
        for (Cue cue : plan.cues) {
            if (cue.trackId.equals(lastTrack) && cue.bar < lastBar) {
                fired.add(cue.id);
            }
        }
        log.accept("PLAN v" + plan.version + " ACTIVO: " + plan.size() + " cues"
                + (lastTrack == null ? "" : " desde " + lastTrack + " bar " + lastBar));
        for (String w : result.warnings) log.accept("  " + w);
        listener.onPlanChanged("activo v" + plan.version, true);
        return true;
    }

    /** Cancela el plan sin pedir otro. El automix sigue sonando. */
    public void cancel(String reason) {
        plan = null;
        fired.clear();
        preloaded.clear();
        enteredViaPlan.clear();
        lastTrack = null;
        lastBar = -1;
        log.accept("PLAN CANCELADO: " + reason);
        listener.onPlanChanged("cancelado", false);
    }

    /** Llamar desde el ticker de la UI/motor (20-50 ms). */
    public void tick() {
        if (plan == null) return;
        String now = engine.currentTrack();
        if (now == null) return;
        if (!engine.isPlaying(now)) return;

        TrackCard card = catalog.get(now);
        if (card == null) return;
        double bpm = engine.bpm(now);
        if (bpm <= 0) return;

        int bar = (int) Math.floor(engine.positionSec(now) * bpm / 240.0);

        if (lastTrack != null && !now.equals(lastTrack)) {
            if (!enteredViaPlan.remove(now)) {
                invalidate("cambio de pista externo a " + now);
                return;
            }
            lastBar = -1;
        }

        // BACKSPIN/REVERSE rebobinan el deck saliente a proposito durante la
        // transicion. Eso no es un seek del usuario: el plan sigue vivo.
        if (!engine.isTransitioning()
                && now.equals(lastTrack) && lastBar >= 0 && bar < lastBar - 1) {
            invalidate("seek/rebobinado en " + now + " (bar " + lastBar + " -> " + bar + ")");
            return;
        }
        lastTrack = now;
        lastBar = bar;

        for (Cue cue : plan.cues) {
            if (fired.contains(cue.id)) continue;
            if (!cue.trackId.equals(now)) continue;

            if (cue.type == Cue.Type.TRANSITION
                    && bar >= cue.bar - preloadLeadBars
                    && preloaded.add(cue.id)) {
                String to = cue.param("to");
                if (engine.prepareIncoming(to)) {
                    log.accept("PRELOAD " + to + " @bar " + bar
                            + " (faltan " + (cue.bar - bar) + " para mezclar)");
                    listener.onPreload(to, bar);
                }
            }

            if (bar < cue.bar) continue;

            if (bar > cue.bar + lateToleranceBars && cue.type != Cue.Type.TRANSITION) {
                fired.add(cue.id);
                log.accept("SKIP " + cue.id + " tardio (bar " + cue.bar
                        + ", ahora " + bar + ")");
                listener.onCueSkipped(cue);
                continue;
            }

            boolean executed = execute(cue);
            fired.add(cue.id);
            if (executed) listener.onCueFired(cue);
            else listener.onCueSkipped(cue);
        }
    }

    private boolean execute(Cue cue) {
        switch (cue.type) {
            case TRANSITION:
                if (engine.isTransitioning()) {
                    log.accept("TRANSICION OCUPADA; se descarta " + cue.id);
                    return false;
                }
                String to = cue.param("to");
                int bars = cue.intParam("bars", 8);
                engine.beginTransition(cue.trackId, to, cue.param("style"), bars);
                enteredViaPlan.add(to);
                log.accept("TRANSICION @bar " + cue.bar + " " + cue.trackId
                        + " -> " + to + " [" + cue.param("style") + ", " + bars + " bars]"
                        + (cue.why.isEmpty() ? "" : " -- " + cue.why));
                break;
            case FX:
                engine.applyFx(cue.trackId, cue.param("fx"),
                        cue.doubleParam("amount", 0.5), cue.intParam("bars", 4));
                log.accept("FX @bar " + cue.bar + " " + cue.param("fx")
                        + " " + cue.doubleParam("amount", 0.5)
                        + (cue.why.isEmpty() ? "" : " -- " + cue.why));
                break;
            case DROP:
                engine.drop(cue.trackId);
                log.accept("DROP @bar " + cue.bar
                        + (cue.why.isEmpty() ? "" : " -- " + cue.why));
                break;
            case NOTE:
            default:
                engine.note(cue.why);
                log.accept("NOTA @bar " + cue.bar + " " + cue.why);
                break;
        }
        return true;
    }

    private void invalidate(String reason) {
        plan = null;
        fired.clear();
        preloaded.clear();
        enteredViaPlan.clear();
        lastTrack = null;
        lastBar = -1;
        log.accept("PLAN INVALIDADO: " + reason);
        listener.onPlanChanged("invalidado: " + reason, false);
        if (onReplan != null) onReplan.run();
    }

    private int barOf(String trackId) {
        double bpm = engine.bpm(trackId);
        if (bpm <= 0) return 0;
        return (int) Math.floor(engine.positionSec(trackId) * bpm / 240.0);
    }
}
