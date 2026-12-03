package com.neuromix.ai;

import android.os.Handler;
import android.util.Log;

/**
 * Cerebro del Automix, separado de la UI. Reproduce el comportamiento observado
 * en el original (transición antes del final, auto-sync, puntos start/end,
 * estilos de crossfade y tempo adjust) usando solo nuestras clases.
 */
final class AutomixController {

    interface Host {
        boolean decksReady();
        boolean isPlaying(String id);
        double positionSec(String id);
        double durationSec(String id);
        double baseBpm(String id);
        double currentBpm(String id);
        double[] beats(String id);
        double beatPhase(String id);
        double energy(String id);
        int tempoPercent(String id);
        int crossProgress();
        void setCross(int value);
        void setTempo(String id, int pct);
        void setAutoGain(String id, float gain);
        void setEqBand(String id, int band, int gain);
        void setFilter(String id, boolean on, int strength);
        void setReverb(String id, boolean on);
        void seek(String id, double sec);
        void play(String id);
        void pause(String id);
        void status(String message);
        void action(String message);
        boolean ensureDecks();
        boolean prepareIncoming(String id);
        /** true si el otro deck ya tiene una pista distinta y decodificada. */
        boolean incomingReady(String id);
        /** Deja decodificada la próxima de la cola sin tocar los decks. */
        void warmNext(String id);
        void markPlayed(String id);
        String trackLabel(String id);
    }

    static final String[] STYLES = {
            "FUNDIDO", "EQ", "FILTRO", "ECO", "DISUELVE", "CRESCENDO", "FRENO",
            "BACKSPIN", "REVERSE", "ALEATORIO"
    };
    static final String[] TEMPO_MODES = {"OFF", "SYNC", "SYNC+FUSION", "AUTO"};
    static final int[] MAX_SONG_OPTIONS = {0, 180, 240, 300, 360};
    private static final int[] MANUAL_SECONDS = {4, 6, 8, 12, 16};
    private static final int[] BAR_OPTIONS = {2, 4, 8};

    private final Host host;
    private final Handler handler;

    private int beats = 16;
    private int style = 9;
    private int tempoMode = 1;
    private boolean autoDuration = false;
    private boolean durationInBars = true;
    private int manualIndex = 0;
    private int barsIndex = 0;
    private int startBeforeEnd = 3;
    private boolean autoSync = true;
    private boolean shuffle = false;
    private boolean repeat = true;
    private int minPercent = 70;
    private int maxPercent = 130;
    private int maxSongIndex = 0;
    private int activeStyle;
    private int lastReverseStep = -1;
    private double reverseAnchor;

    private boolean active;
    private boolean transitioning;
    private boolean incomingPrepared;
    /** Si false, el tick no dispara transiciones: manda el plan (PlanRunner). */
    private boolean autoTrigger = true;
    /** Duracion forzada (ms) de una transicion pedida por un plan. */
    private int plannedDurationMs;
    /** Pista entrante fijada por un plan: no se sustituye por la cola. */
    private String pinnedIncoming;
    /** Pista cuya siguiente ya se dejó decodificada (para no repetirlo). */
    private String warmedLabel = "";
    private String current = "A";
    private String incoming = "B";

    private final Runnable transitionStep = new Runnable() {
        public void run() {
            if (!transitioning) return;
            stepTransition();
        }
    };

    AutomixController(Host host, Handler handler) {
        this.host = host;
        this.handler = handler;
    }

    // ------------------------------------------------------------------
    // Configuración (equivalente a AutomixOptionsView)
    // ------------------------------------------------------------------

    void setBeats(int value) {
        beats = Math.max(4, Math.min(32, value));
    }

    int getBeats() {
        return beats;
    }

    void setTempoRange(int min, int max) {
        minPercent = Math.max(50, min);
        maxPercent = Math.min(200, max);
    }

    void setMaxSongIndex(int index) {
        maxSongIndex = Math.max(0, Math.min(MAX_SONG_OPTIONS.length - 1, index));
    }

    void cycleMaxSong() {
        maxSongIndex = (maxSongIndex + 1) % MAX_SONG_OPTIONS.length;
        host.action("Duración máxima: " + maxSongLabel());
    }

    String maxSongLabel() {
        int seconds = MAX_SONG_OPTIONS[maxSongIndex];
        return seconds == 0 ? "SIN LÍMITE" : (seconds / 60) + " min";
    }

    int maxSongIndex() {
        return maxSongIndex;
    }

    static String styleName(int index) {
        return STYLES[Math.max(0, Math.min(STYLES.length - 1, index))];
    }

    int styleIndex() {
        return style;
    }

    String styleName() {
        return STYLES[style];
    }

    void cycleStyle() {
        style = (style + 1) % STYLES.length;
        host.action("Estilo de transición: " + styleName());
    }

    void setStyle(int index) {
        style = Math.max(0, Math.min(STYLES.length - 1, index));
        host.action("Estilo de transición: " + styleName());
    }

    int tempoModeIndex() {
        return tempoMode;
    }

    String tempoModeName() {
        return TEMPO_MODES[tempoMode];
    }

    void cycleTempoMode() {
        tempoMode = (tempoMode + 1) % TEMPO_MODES.length;
        host.action("Ajuste de tempo: " + tempoModeName());
    }

    void setTempoMode(int mode) {
        tempoMode = Math.max(0, Math.min(TEMPO_MODES.length - 1, mode));
        host.action("Ajuste de tempo: " + tempoModeName());
    }

    String durationLabel() {
        if (autoDuration) return "AUTO · " + beats + " beats";
        if (durationInBars) return BAR_OPTIONS[barsIndex] + " compases";
        return MANUAL_SECONDS[manualIndex] + " s";
    }

    void cycleDuration() {
        if (autoDuration) {
            autoDuration = false;
            durationInBars = false;
        } else if (!durationInBars) {
            manualIndex = (manualIndex + 1) % MANUAL_SECONDS.length;
            if (manualIndex == 0) {
                durationInBars = true;
                barsIndex = 0;
            }
        } else {
            barsIndex = (barsIndex + 1) % BAR_OPTIONS.length;
            if (barsIndex == 0) {
                autoDuration = true;
                durationInBars = false;
            }
        }
        host.action("Duración: " + durationLabel());
    }

    void setStartBeforeEnd(int seconds) {
        startBeforeEnd = Math.max(0, Math.min(15, seconds));
    }

    int getStartBeforeEnd() {
        return startBeforeEnd;
    }

    void setAutoSync(boolean value) {
        autoSync = value;
        host.action("Auto-Sync BPM: " + (autoSync ? "ON" : "OFF"));
    }

    boolean isAutoSync() {
        return autoSync;
    }

    void setShuffle(boolean value) {
        shuffle = value;
        host.action("Aleatorio: " + (shuffle ? "ON" : "OFF"));
    }

    boolean isShuffle() {
        return shuffle;
    }

    void setRepeat(boolean value) {
        repeat = value;
        host.action("Repetición: " + (repeat ? "ON" : "OFF"));
    }

    boolean isRepeat() {
        return repeat;
    }

    boolean isActive() {
        return active;
    }

    // ------------------------------------------------------------------
    // Control externo (plan del cerebro)
    // ------------------------------------------------------------------

    boolean isTransitioning() {
        return transitioning;
    }

    boolean isAutoTrigger() {
        return autoTrigger;
    }

    /**
     * El automix determinista sigue sonando, pero deja de decidir cuando
     * mezclar: eso lo hace el plan. Sin plan se vuelve a activar.
     */
    void setAutoTrigger(boolean value) {
        autoTrigger = value;
    }

    /**
     * Transicion pedida por un plan: el deck entrante ya lleva la pista
     * elegida y la duracion se mide en compases, no en segundos sueltos.
     */
    void beginPlannedTransition(String styleName, int bars, String toTrackId) {
        if (transitioning) return;
        current = host.crossProgress() < 50 ? "A" : "B";
        incoming = other(current);
        incomingPrepared = false;
        pinnedIncoming = toTrackId;

        if (styleName != null) {
            for (int i = 0; i < STYLES.length; i++) {
                if (STYLES[i].equalsIgnoreCase(styleName)) {
                    style = i;
                    break;
                }
            }
        }

        int useBars = Math.max(4, Math.min(16, bars));
        double bpm = host.currentBpm(current);
        if (bpm <= 0) bpm = 120;
        plannedDurationMs = (int) Math.max(4000,
                Math.min(20000, useBars * 4 * 60.0 / bpm * 1000.0));

        beginTransition();
    }

    // ------------------------------------------------------------------
    // Ciclo de reproducción
    // ------------------------------------------------------------------

    void toggle() {
        if (active) stop();
        else start();
    }

    void start() {
        Log.d("NeuroMix", "automix.start");
        if (!host.ensureDecks()) {
            host.status("Agrega música a la biblioteca o carga dos pistas.");
            return;
        }
        if (!host.decksReady()) {
            host.status("Analizando las pistas… pulsa INICIAR en unos segundos.");
            return;
        }
        incomingPrepared = false;
        warmedLabel = "";
        current = host.crossProgress() < 50 ? "A" : "B";
        if (shuffle && Math.random() < 0.5) {
            current = "A".equals(current) ? "B" : "A";
        }
        incoming = other(current);

        host.setCross("A".equals(current) ? 0 : 100);
        host.play(current);
        host.seek(incoming, startPoint(incoming));
        host.setAutoGain(incoming, 1f);
        applySyncIfNeeded(current, incoming);

        active = true;
        transitioning = false;
        handler.removeCallbacks(transitionStep);
        host.action("AUTOMIX INICIADO · deck " + current);
        host.status("Suena " + current + ". Transición " + startBeforeEnd
                + " s antes del final.");
    }

    void stop() {
        Log.d("NeuroMix", "automix.stop");
        if (transitioning) {
            // Detener a mitad de transición no puede dejar dos decks sonando.
            host.pause(incoming);
            host.setCross("A".equals(current) ? 0 : 100);
            if (activeStyle == 6 || activeStyle == 7 || activeStyle == 8) {
                host.setTempo(current, transitionStartTempo);
            }
        }
        active = false;
        transitioning = false;
        plannedDurationMs = 0;
        pinnedIncoming = null;
        handler.removeCallbacks(transitionStep);
        host.setAutoGain("A", 1f);
        host.setAutoGain("B", 1f);
        resetTransitionFx();
        host.action("AUTOMIX DETENIDO");
        host.status("Automix detenido.");
    }

    /**
     * Los FX de una transición (EQ, filtro, reverb) no pueden quedarse pegados:
     * el deck que sale se recarga y sonaría filtrado o con cola de reverb.
     */
    private void resetTransitionFx() {
        for (int i = 0; i < 2; i++) {
            String deck = i == 0 ? "A" : "B";
            host.setEqBand(deck, 0, 0);
            host.setEqBand(deck, 1, 0);
            host.setEqBand(deck, 2, 0);
            host.setFilter(deck, false, 0);
            host.setReverb(deck, false);
        }
    }

    void tick() {
        if (!active || transitioning) return;
        // Phase locking: mantener los beats sincronizados.
        phaseLock(current, incoming);
        if (!autoTrigger) return;
        double pos = host.positionSec(current);
        double dur = host.durationSec(current);
        if (dur <= 0) return;
        double trigger = dur - startBeforeEnd;
        int maxSong = MAX_SONG_OPTIONS[maxSongIndex];
        if (maxSong > 0) trigger = Math.min(trigger, maxSong);
        if (trigger < 0) trigger = 0;

        if ((dur - pos) <= Math.max(40, startBeforeEnd + 60)) {
            // La siguiente se deja decodificada con mucha antelación: pasar el
            // archivo a PCM tarda unos segundos (hasta ~25 s en un MP3 largo) y,
            // si no está listo al empezar
            // la transición, la pista entra por el reproductor de Android y el
            // relevo al motor se oye a mitad del mix.
            String label = host.trackLabel(current);
            if (!label.equals(warmedLabel)) {
                warmedLabel = label;
                host.warmNext(current);
            }
        }
        if (!incomingPrepared && (dur - pos) <= Math.max(10, startBeforeEnd + 4)) {
            // Si el otro deck ya tiene una pista lista se usa esa, como en
            // djay: cambiar la pista a última hora descuadra la transición y
            // obliga a relevar del reproductor con el mix ya empezado.
            incomingPrepared = host.incomingReady(incoming) || host.prepareIncoming(incoming);
            if (incomingPrepared) {
                host.action("Siguiente preparado: " + host.trackLabel(incoming));
            }
        }
        if (pos >= trigger) beginTransition();
    }

    /** Transición manual (botón TRANSICIÓN) o disparo automático. */
    void performOnce() {
        Log.d("NeuroMix", "automix.performOnce");
        if (!host.ensureDecks()) {
            host.status("Carga dos pistas primero.");
            return;
        }
        current = host.crossProgress() < 50 ? "A" : "B";
        incoming = other(current);
        incomingPrepared = false;
        beginTransition();
    }

    /**
     * Fin de pista (onCompletion) con Automix activo. Si la transición no
     * llegó a dispararse (p. ej. la pista entrante seguía analizándose y
     * decksReady() era false), el ciclo se recupera: la terminada pasa al
     * historial y el mismo deck arranca con la siguiente de la cola.
     */
    void onTrackEnded(String id) {
        Log.d("NeuroMix", "automix.onTrackEnded id=" + id);
        if (!active || transitioning || id == null || !id.equals(current)) return;
        host.markPlayed(id);
        if (!host.prepareIncoming(id)) {
            // Sin pista que cargar: se detiene en vez de dejar silencio.
            stop();
            return;
        }
        host.seek(id, 0);
        host.play(id);
        applySyncIfNeeded(id, incoming);
        host.action("SIGUIENTE PISTA · deck " + id);
        host.status("Suena " + host.trackLabel(id) + ". Transición "
                + startBeforeEnd + " s antes del final.");
    }

    /** Sincroniza dos decks a nivel de beat (sync real). */
    void syncBeats(String from, String to) {
        if (!host.decksReady()) return;
        double[] beatsFrom = host.beats(from);
        double[] beatsTo = host.beats(to);
        if (beatsFrom == null || beatsTo == null || beatsFrom.length < 2 || beatsTo.length < 2) {
            host.action("Sync: sin beat grid");
            return;
        }

        // 1. Calcular BPM de cada deck a partir del beat grid.
        double bpmFrom = host.currentBpm(from);
        double bpmTo = host.currentBpm(to);
        if (bpmFrom <= 0 || bpmTo <= 0) {
            host.action("Sync: BPM no disponible");
            return;
        }

        // 2. Half/double adjustment: si el BPM es muy diferente, multiplicar por 0.5 o 2.
        double ratio = bpmFrom / bpmTo;
        if (ratio > 1.8) {
            bpmTo *= 2;
            ratio = bpmFrom / bpmTo;
        } else if (ratio < 0.55) {
            bpmTo /= 2;
            ratio = bpmFrom / bpmTo;
        }

        // 3. Ajustar tempo del deck entrante para que coincida con el saliente.
        int targetPct = (int) Math.round(100.0 * ratio);
        targetPct = Math.max(50, Math.min(200, targetPct));
        host.setTempo(to, targetPct);

        // 4. Calcular offset de fase entre los dos beat grids.
        double phaseFrom = host.beatPhase(from);
        double phaseTo = host.beatPhase(to);
        double phaseError = phaseFrom - phaseTo;
        // Normalizar a [-0.5, 0.5].
        while (phaseError > 0.5) phaseError -= 1.0;
        while (phaseError < -0.5) phaseError += 1.0;

        // 5. Ajustar posición de reproducción para alinear beats.
        double posTo = host.positionSec(to);
        double beatIntervalTo = 60.0 / bpmTo;
        double correction = phaseError * beatIntervalTo;
        double newPos = posTo + correction;
        if (newPos < 0) newPos = 0;
        host.seek(to, newPos);

        host.action("SYNC " + from + " → " + to
                + " · " + String.format("%.1f", bpmFrom) + " BPM"
                + " · fase " + String.format("%.2f", phaseError));
    }

    /** Phase locking: mantiene los beats sincronizados durante la transición. */
    void phaseLock(String from, String to) {
        if (!host.decksReady()) return;
        double bpmFrom = host.currentBpm(from);
        double bpmTo = host.currentBpm(to);
        if (bpmFrom <= 0 || bpmTo <= 0) return;

        double phaseFrom = host.beatPhase(from);
        double phaseTo = host.beatPhase(to);
        double phaseError = phaseFrom - phaseTo;
        while (phaseError > 0.5) phaseError -= 1.0;
        while (phaseError < -0.5) phaseError += 1.0;

        // Si el error es grande, ajustar el tempo del deck entrante.
        if (Math.abs(phaseError) > 0.05) {
            double ratio = bpmFrom / bpmTo;
            int targetPct = (int) Math.round(100.0 * ratio * (1.0 + phaseError * 0.1));
            targetPct = Math.max(50, Math.min(200, targetPct));
            host.setTempo(to, targetPct);
        }
    }

    /** Tempo ramp: cambio gradual del tempo del deck saliente al entrante. */
    private void tempoRamp(String from, String to, float t) {
        if (!host.decksReady()) return;
        double bpmFrom = host.currentBpm(from);
        double bpmTo = host.currentBpm(to);
        if (bpmFrom <= 0 || bpmTo <= 0) return;

        // Ramp gradual del tempo del deck saliente hacia el del entrante.
        int startPct = host.tempoPercent(from);
        int targetPct = (int) Math.round(100.0 * bpmTo / bpmFrom);
        targetPct = Math.max(50, Math.min(200, targetPct));
        int rampPct = Math.round(startPct + (targetPct - startPct) * t);
        host.setTempo(from, rampPct);
    }

    private void beginTransition() {
        Log.d("NeuroMix", "automix.beginTransition");
        if (transitioning) return;
        // No exigimos decksReady(): si la pista entrante aún se analiza, la
        // transición se dispara igual (BPM/fase se degradan hasta el análisis).
        // Exigirla impedía la transición y la canción terminaba en silencio.
        if (!incomingPrepared) {
            if (pinnedIncoming != null) {
                // El plan ya dejo su pista en el deck entrante: no se toca.
                incomingPrepared = true;
            } else {
                incomingPrepared = host.incomingReady(incoming) || host.prepareIncoming(incoming);
                if (!incomingPrepared) return; // sin entrante aún: se reintenta en el tick
            }
        }
        pinnedIncoming = null;
        transitioning = true;
        // ALEATORIO elige un estilo real por transición, no solo cambia la etiqueta.
        activeStyle = style == 9 ? (int) (Math.random() * 9) : style;
        lastReverseStep = -1;
        reverseAnchor = Math.max(0, host.positionSec(current));

        double targetBpm = host.currentBpm(current);
        if (targetBpm <= 0) targetBpm = host.currentBpm(incoming);
        applySyncIfNeeded(current, incoming);

        double eCur = host.energy(current);
        double eInc = host.energy(incoming);
        float gain = eInc > 1e-6 ? clamp((float) (eCur / eInc), 0.5f, 1.6f) : 1f;
        host.setAutoGain(incoming, gain);

        int durationMs = transitionDuration(targetBpm);
        final int from = host.crossProgress();
        final int to = "A".equals(current) ? 100 : 0;
        final int startTempoCurrent = host.tempoPercent(current);

        host.seek(incoming, startPoint(incoming));
        host.play(incoming);
        if (activeStyle == 7) {
            // Retroceso corto del vinilo saliente antes del freno.
            host.seek(current, Math.max(0, reverseAnchor - 0.8));
        }

        host.action("TRANSICIÓN " + current + " → " + incoming
                + " · " + styleName(activeStyle) + " · " + (durationMs / 1000) + " s");
        host.status(String.format(
                "IA: %.0f BPM · %s · ganancia ×%.2f · cross %d → %d",
                targetBpm, durationLabel(), gain, from, to));

        // Cada transición empieza con los mandos de FX limpios, por si la
        // anterior se canceló a medias.
        resetTransitionFx();

        transitionStart = System.currentTimeMillis();
        transitionFrom = from;
        transitionTo = to;
        transitionDurationMs = durationMs;
        transitionStartTempo = startTempoCurrent;
        handler.removeCallbacks(transitionStep);
        handler.post(transitionStep);
    }

    private long transitionStart;
    private int transitionFrom;
    private int transitionTo;
    private int transitionDurationMs;
    private int transitionStartTempo;

    private void stepTransition() {
        long elapsed = System.currentTimeMillis() - transitionStart;
        float t = Math.min(1f, (float) elapsed / transitionDurationMs);
        float eased;

        // Phase locking: mantener los beats sincronizados durante la transición.
        phaseLock(current, incoming);

        switch (activeStyle) {
            case 1: // EQ: baja el ecualizador del deck saliente a mitad
                eased = smooth(t);
                host.setAutoGain(current, 1f - 0.55f * (float) Math.sin(Math.PI * t));
                host.setAutoGain(incoming, 0.6f + 0.4f * t);
                // EQ real: baja las bandas del deck saliente.
                host.setEqBand(current, 0, (int) (-12 * t)); // graves
                host.setEqBand(current, 1, (int) (-8 * t));  // medios
                host.setEqBand(current, 2, (int) (-6 * t));  // agudos
                break;
            case 2: // Filtro: corte progresivo del saliente
                eased = smooth(t);
                host.setAutoGain(current, 1f - 0.85f * (float) Math.pow(t, 1.6));
                host.setAutoGain(incoming, 0.5f + 0.5f * t);
                // Filtro real: activa el filtro en el deck saliente.
                host.setFilter(current, true, (int) (1000 * t));
                break;
            case 3: // Eco: pulsos en el entrante
                eased = smooth(t);
                float pulse = 0.55f + 0.45f * (float) Math.sin(t * Math.PI * 8f);
                host.setAutoGain(current, 1f - 0.5f * t);
                host.setAutoGain(incoming, clamp((0.35f + 0.65f * t) * pulse, 0f, 1.4f));
                // Reverb real: activa el reverb en el deck entrante.
                host.setReverb(incoming, true);
                break;
            case 4: // Disuelve: lineal
                eased = t;
                break;
            case 5: // Crecendo: entrada tardía
                eased = (float) Math.pow(t, 2.2);
                host.setAutoGain(incoming, 0.3f + 0.7f * t);
                break;
            case 6: // Freno: baja el tempo del saliente
                eased = smooth(t);
                int slowed = Math.max(minPercent, transitionStartTempo - 18);
                int pct = Math.round(transitionStartTempo + (slowed - transitionStartTempo) * t);
                host.setTempo(current, pct);
                break;
            case 7: // Backspin: freno con vaivén de tempo (MediaPlayer no invierte PCM)
                eased = smooth(t);
                int dip = Math.round((transitionStartTempo - minPercent)
                        * (float) Math.sin(Math.PI * t));
                host.setTempo(current, Math.max(minPercent, transitionStartTempo - dip));
                host.setAutoGain(current, 1f - 0.35f * t);
                break;
            case 8: // Reverse: scrubbing hacia atrás del saliente + crossfade
                eased = t;
                int step = (int) (t * 24f);
                if (step != lastReverseStep) {
                    lastReverseStep = step;
                    host.seek(current, Math.max(0, reverseAnchor - t * 2.4));
                }
                host.setAutoGain(current, 1f - 0.6f * t);
                break;
            default: // Fundido / smoothstep
                eased = smooth(t);
                break;
        }

        // Tempo ramp: cambio gradual del tempo del deck saliente al entrante.
        tempoRamp(current, incoming, t);

        host.setCross(Math.round(transitionFrom + (transitionTo - transitionFrom) * eased));

        if (t < 1f) {
            handler.postDelayed(transitionStep, 40);
            return;
        }

        host.setCross(transitionTo);
        host.setAutoGain("A", 1f);
        host.setAutoGain("B", 1f);
        resetTransitionFx();
        if (activeStyle == 6 || activeStyle == 7 || activeStyle == 8) {
            host.setTempo(current, transitionStartTempo);
        }

        host.pause(current);
        host.seek(current, startPoint(current));
        host.play(incoming);

        String outgoing = current;
        String finished = incoming;
        host.markPlayed(outgoing);
        current = incoming;
        incoming = other(current);
        transitioning = false;
        host.action("Deck " + finished + " al mando");

        // El deck que acaba de salir se recarga desde la cola (Up Next).
        boolean loadedNext = host.prepareIncoming(incoming);
        incomingPrepared = loadedNext;
        warmedLabel = "";
        if (loadedNext) {
            host.action("Siguiente en cola: " + host.trackLabel(incoming));
        }

        if (!repeat && active) {
            stop();
        } else {
            host.status("Ahora suena " + finished + ". Siguiente transición "
                    + startBeforeEnd + " s antes del final.");
        }
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private void applySyncIfNeeded(String from, String to) {
        if (!autoSync || tempoMode == 0) return;
        double target = host.currentBpm(from);
        double base = host.baseBpm(to);
        if (target <= 0 || base <= 0) return;
        int pct = clamp((int) Math.round(target / base * 100));
        host.setTempo(to, pct);
    }

    private int transitionDuration(double bpm) {
        if (plannedDurationMs > 0) {
            int ms = plannedDurationMs;
            plannedDurationMs = 0;
            return ms;
        }
        if (!autoDuration) {
            int seconds = durationInBars
                    ? (int) (BAR_OPTIONS[barsIndex] * 4 * 60.0 / Math.max(60, bpm))
                    : MANUAL_SECONDS[manualIndex];
            return Math.max(800, Math.min(20000, seconds * 1000));
        }
        int ms = bpm > 0 ? (int) (60000.0 / bpm * beats) : 4000;
        return Math.max(800, Math.min(20000, ms));
    }

    private double startPoint(String id) {
        double dur = host.durationSec(id);
        return dur > 0 ? Math.min(dur * 0.02, 2.0) : 0;
    }

    private static String other(String id) {
        return "A".equals(id) ? "B" : "A";
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private int clamp(int value) {
        return Math.max(minPercent, Math.min(maxPercent, value));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
