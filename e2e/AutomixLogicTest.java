package com.neuromix.ai;

import android.os.Handler;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pruebas de la máquina de estados del Automix en JVM pura.
 * No sustituye la prueba en dispositivo: cubre temporización, crossfade,
 * SYNC, repeticiones y el botón DETENER durante una transición.
 */
public final class AutomixLogicTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    static final class FakeHost implements AutomixController.Host {
        final Map<String, Double> position = new HashMap<String, Double>();
        final Map<String, Double> duration = new HashMap<String, Double>();
        final Map<String, Double> baseBpm = new HashMap<String, Double>();
        final Map<String, Double> currentBpm = new HashMap<String, Double>();
        final Map<String, double[]> beats = new HashMap<String, double[]>();
        final Map<String, Double> energy = new HashMap<String, Double>();
        final Map<String, Integer> tempo = new HashMap<String, Integer>();
        final Set<String> playing = new HashSet<String>();
        final Map<String, Integer> eq = new HashMap<String, Integer>();
        final Map<String, Boolean> filter = new HashMap<String, Boolean>();
        final Map<String, Boolean> reverb = new HashMap<String, Boolean>();
        final List<String> actions = new ArrayList<String>();
        int cross;
        boolean decksReady = true;
        boolean ensureDecks = true;
        boolean prepareIncoming = true;
        /** true simula que el otro deck ya tiene una pista lista. */
        boolean incomingReady;
        String warmed;
        String markPlayed;
        String lastLoaded;
        double lastSeek = -1;

        public boolean decksReady() { return decksReady; }
        public boolean isPlaying(String id) { return playing.contains(id); }
        public double positionSec(String id) { return get(position, id); }
        public double audibleSec(String id) { return get(position, id); }
        public double durationSec(String id) { return get(duration, id); }
        public double baseBpm(String id) { return get(baseBpm, id); }
        public double currentBpm(String id) { return get(currentBpm, id); }
        public double[] beats(String id) { return beats.get(id); }
        public double beatPhase(String id) { return 0; }
        public double energy(String id) { return get(energy, id); }
        public int tempoPercent(String id) {
            Integer v = tempo.get(id);
            return v == null ? 100 : v.intValue();
        }
        public int crossProgress() { return cross; }
        public void setCross(int value) { cross = Math.max(0, Math.min(100, value)); }
        public void setTempo(String id, int pct) { tempo.put(id, pct); }
        public void setAutoGain(String id, float gain) { }
        public void setEqBand(String id, int band, int gain) {
            eq.put(id + band, gain);
        }
        public void setFilter(String id, boolean on, int strength) { filter.put(id, on); }
        public void setReverb(String id, boolean on) { reverb.put(id, on); }
        public void seek(String id, double sec) { lastSeek = sec; }
        public void play(String id) { playing.add(id); }
        public void pause(String id) { playing.remove(id); }
        public void status(String message) { actions.add("STATUS " + message); }
        public void action(String message) { actions.add(message); }
        public boolean ensureDecks() { return ensureDecks; }
        public boolean prepareIncoming(String id) { lastLoaded = id; return prepareIncoming; }
        public boolean incomingReady(String id) { return incomingReady; }
        public void warmNext(String id) { warmed = id; }
        public void markPlayed(String id) { markPlayed = id; }
        public String trackLabel(String id) { return "pista-" + id; }

        String allActions() {
            StringBuilder sb = new StringBuilder();
            for (String a : actions) sb.append(a).append('\n');
            return sb.toString();
        }

        private static double get(Map<String, Double> map, String id) {
            Double v = map.get(id);
            return v == null ? 0 : v.doubleValue();
        }
    }

    private static FakeHost host() {
        FakeHost h = new FakeHost();
        h.duration.put("A", 100.0);
        h.duration.put("B", 100.0);
        h.position.put("A", 0.0);
        h.position.put("B", 0.0);
        h.baseBpm.put("A", 120.0);
        h.baseBpm.put("B", 100.0);
        h.currentBpm.put("A", 120.0);
        h.currentBpm.put("B", 100.0);
        h.energy.put("A", 1.0);
        h.energy.put("B", 1.0);
        h.tempo.put("A", 100);
        h.tempo.put("B", 100);
        return h;
    }

    /** Hace que la transición termine en la primera pasada, sin dormir 8 s. */
    private static void rewindTransition(AutomixController controller) {
        try {
            Field f = AutomixController.class.getDeclaredField("transitionStart");
            f.setAccessible(true);
            f.setLong(controller, System.currentTimeMillis() - 60000L);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void check(String name, boolean condition, String detail) {
        if (condition) {
            passed++;
            System.out.println("PASS  " + name);
        } else {
            failures.add(name + " :: " + detail);
            System.out.println("FAIL  " + name + " :: " + detail);
        }
    }

    /**
     * SYNC dos veces seguidas tiene que dejar el mismo tempo: el segundo toque
     * no puede recalcular el porcentaje con el BPM ya corregido y devolverlo
     * a 100 (eso pasaba en movil: 1.25 -> 1.0 en el mismo toque).
     */
    private static void syncIsIdempotent() {
        FakeHost h = host();
        h.baseBpm.put("A", 140.625);
        h.currentBpm.put("A", 140.625);
        h.baseBpm.put("B", 112.5);
        h.currentBpm.put("B", 112.5);
        h.beats.put("A", new double[]{0.1, 0.527, 0.954, 1.381});
        h.beats.put("B", new double[]{0.337, 0.870, 1.403, 1.936});
        h.position.put("B", 10.0);
        AutomixController c = new AutomixController(h, new Handler());

        c.syncBeats("A", "B");
        int first = h.tempoPercent("B");
        check("F04 SYNC lleva B al BPM de A", first == 125, "tempo B=" + first);

        // El deck ya va a 140.6 efectivos: otro SYNC no debe moverlo.
        h.currentBpm.put("B", 140.625);
        c.syncBeats("A", "B");
        check("F04 SYNC repetido conserva el tempo", h.tempoPercent("B") == first,
                "tempo B=" + h.tempoPercent("B") + " (esperado " + first + ")");
        check("F04 SYNC alinea la fase", h.lastSeek >= 0,
                "no hubo seek de alineacion");
    }

    public static void main(String[] args) {
        manualTransition();
        fxResetAfterTransition();
        stopDuringTransition();
        tempoRangeClamp();
        autoSyncOff();
        repeatFalseStops();
        trackEndedRecovery();
        randomStylePicksRealStyle();
        backspinTempoRecovers();
        maxSongTriggersEarly();
        incomingReadyKeepsLoadedTrack();
        warmsNextBeforeTransition();
        syncIsIdempotent();

        System.out.println("\n" + passed + " passed, " + failures.size() + " failed");
        if (!failures.isEmpty()) {
            for (String f : failures) System.out.println("  - " + f);
            System.exit(1);
        }
    }

    private static void manualTransition() {
        FakeHost h = host();
        h.position.put("A", 95.0);
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);

        c.performOnce();
        check("F02 transición manual dispara", h.allActions().contains("TRANSICIÓN A → B"),
                h.allActions());
        check("F02 entrante suena", h.playing.contains("B"), h.playing.toString());

        rewindTransition(c);
        handler.drain();

        check("F02 cross termina en B", h.cross == 100, "cross=" + h.cross);
        check("F02 saliente se pausa", !h.playing.contains("A"), h.playing.toString());
        check("F02 pista saliente al historial", "A".equals(h.markPlayed),
                String.valueOf(h.markPlayed));
        check("F02 deck B al mando", h.allActions().contains("Deck B al mando"),
                h.allActions());
    }

    /**
     * Al acabar una transición con EQ, filtro o reverb, los mandos vuelven a
     * cero. Si no, el deck que sale se recarga y la siguiente pista suena
     * filtrada o con cola.
     */
    private static void fxResetAfterTransition() {
        FakeHost h = host();
        h.position.put("A", 95.0);
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);

        c.setStyle(1); // EQ
        c.performOnce();
        rewindTransition(c);
        handler.drain();

        check("F07 EQ vuelve a plano en A", h.eq.get("A0") == 0 && h.eq.get("A1") == 0
                && h.eq.get("A2") == 0, h.eq.toString());
        check("F07 EQ vuelve a plano en B", h.eq.get("B0") == 0 && h.eq.get("B1") == 0
                && h.eq.get("B2") == 0, h.eq.toString());
        check("F07 filtro apagado", !Boolean.TRUE.equals(h.filter.get("A"))
                && !Boolean.TRUE.equals(h.filter.get("B")), h.filter.toString());
        check("F07 reverb apagado", !Boolean.TRUE.equals(h.reverb.get("A"))
                && !Boolean.TRUE.equals(h.reverb.get("B")), h.reverb.toString());
    }

    private static void stopDuringTransition() {
        FakeHost h = host();
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);

        c.performOnce();
        check("F05 transición en curso", h.playing.contains("B"), h.playing.toString());
        c.stop();
        check("F05 DETENER pausa el entrante", !h.playing.contains("B"),
                "B sigue sonando tras DETENER: " + h.playing);
        check("F05 DETENER restaura cross al saliente", h.cross == 0,
                "cross=" + h.cross + " (esperado 0)");
        check("F05 DETENER libera la máquina", !c.isActive(), "active=true");
    }

    private static void tempoRangeClamp() {
        FakeHost h = host();
        h.baseBpm.put("B", 100.0);
        h.currentBpm.put("A", 180.0);
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);
        c.setTempoRange(60, 140);

        c.performOnce();
        check("F04 auto-sync respeta rango", h.tempo.get("B") != null
                && h.tempo.get("B") <= 140, "tempo B=" + h.tempo.get("B"));
    }

    private static void autoSyncOff() {
        FakeHost h = host();
        h.currentBpm.put("A", 180.0);
        AutomixController c = new AutomixController(h, new Handler());
        c.setAutoSync(false);

        c.performOnce();
        check("F04 SYNC OFF no toca tempo", h.tempo.get("B") == 100,
                "tempo B=" + h.tempo.get("B"));
    }

    private static void repeatFalseStops() {
        FakeHost h = host();
        h.position.put("A", 98.0);
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);
        c.setRepeat(false);

        c.start();
        check("F01 INICIAR activa automix", c.isActive(), "active=false");
        c.tick();
        rewindTransition(c);
        handler.drain();
        check("F01 sin repetir se detiene", !c.isActive(), "active=true");
        check("F01 avisa del alto", h.allActions().contains("AUTOMIX DETENIDO"),
                h.allActions());
    }

    /** Fin de pista sin transición: el Automix recarga la siguiente y sigue. */
    private static void trackEndedRecovery() {
        // a) Recuperación activa: termina la pista actual y arranca la siguiente.
        FakeHost h = host();
        AutomixController c = new AutomixController(h, new Handler());
        c.start(); // current=A (cross 0), incoming=B
        h.markPlayed = null;
        h.lastLoaded = null;
        h.lastSeek = -1;
        c.onTrackEnded("A");
        check("F06 pista terminada va al historial", "A".equals(h.markPlayed),
                String.valueOf(h.markPlayed));
        check("F06 recarga la siguiente en el mismo deck", "A".equals(h.lastLoaded),
                String.valueOf(h.lastLoaded));
        check("F06 la siguiente empieza desde el inicio", h.lastSeek == 0,
                "lastSeek=" + h.lastSeek);
        check("F06 el deck vuelve a sonar", h.playing.contains("A"), h.playing.toString());
        check("F06 el automix sigue activo", c.isActive(), "active=false");

        // b) Ignorado mientras hay una transición en curso.
        FakeHost h2 = host();
        AutomixController c2 = new AutomixController(h2, new Handler());
        c2.performOnce(); // entra en transición A → B
        h2.markPlayed = null;
        h2.lastLoaded = null;
        c2.onTrackEnded("A");
        check("F06 ignorado durante transición",
                h2.markPlayed == null && h2.lastLoaded == null,
                "markPlayed=" + h2.markPlayed + " lastLoaded=" + h2.lastLoaded);

        // c) Ignorado con el automix detenido.
        FakeHost h3 = host();
        AutomixController c3 = new AutomixController(h3, new Handler());
        c3.onTrackEnded("A");
        check("F06 ignorado con automix detenido",
                h3.markPlayed == null && h3.lastLoaded == null,
                "markPlayed=" + h3.markPlayed + " lastLoaded=" + h3.lastLoaded);

        // d) Sin cola de siguiente: se detiene en vez de dejar silencio.
        FakeHost h4 = host();
        AutomixController c4 = new AutomixController(h4, new Handler());
        c4.start();
        h4.prepareIncoming = false;
        h4.markPlayed = null;
        c4.onTrackEnded("A");
        check("F06 sin siguiente pista se detiene", !c4.isActive(), "active=true");
        check("F06 avisa del alto sin cola", h4.allActions().contains("AUTOMIX DETENIDO"),
                h4.allActions());
    }

    /**
     * Si el otro deck ya tiene una pista decodificada, la transición va a esa y
     * no se carga otra a última hora: así no hay que relevar del reproductor
     * con el mix ya empezado (ese relevo es el corte de BUG-23).
     */
    private static void incomingReadyKeepsLoadedTrack() {
        FakeHost h = host();
        h.position.put("A", 95.0);
        h.incomingReady = true;
        AutomixController c = new AutomixController(h, new Handler());

        c.performOnce();

        check("F02 entrante listo no se recarga", h.lastLoaded == null,
                "lastLoaded=" + h.lastLoaded);
        check("F02 entrante listo suena", h.playing.contains("B"), h.playing.toString());
    }

    /** La siguiente pista se deja decodificada bastante antes del final. */
    private static void warmsNextBeforeTransition() {
        FakeHost h = host();
        h.position.put("A", 20.0);
        AutomixController c = new AutomixController(h, new Handler());
        c.start();
        c.tick();
        check("F01 no calienta la siguiente demasiado pronto", h.warmed == null,
                "warmed=" + h.warmed);

        h.position.put("A", 80.0);
        c.tick();
        check("F01 calienta la siguiente antes de la transición", "A".equals(h.warmed),
                "warmed=" + h.warmed);

        h.warmed = null;
        c.tick();
        check("F01 no repite el calentado", h.warmed == null, "warmed=" + h.warmed);
    }

    private static void setField(Object target, String name, Object value) {        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Object getField(Object target, String name) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void randomStylePicksRealStyle() {
        FakeHost h = host();
        AutomixController c = new AutomixController(h, new Handler());
        setField(c, "style", 9); // ALEATORIO

        c.performOnce();
        int chosen = ((Integer) getField(c, "activeStyle")).intValue();
        check("F02 ALEATORIO elige un estilo real", chosen >= 0 && chosen <= 8,
                "activeStyle=" + chosen);
        check("F02 ALEATORIO no se anuncia a sí mismo",
                !h.allActions().contains("TRANSICIÓN A → B · ALEATORIO"), h.allActions());
    }

    private static void backspinTempoRecovers() {
        FakeHost h = host();
        h.setCross(0);
        h.position.put("A", 50.0);
        Handler handler = new Handler();
        AutomixController c = new AutomixController(h, handler);
        setField(c, "style", 7); // BACKSPIN
        c.performOnce();

        Runnable step = (Runnable) getField(c, "transitionStep");
        setField(c, "transitionStart", System.currentTimeMillis() - 2000L);
        step.run();
        int dipped = h.tempo.get("A") == null ? 100 : h.tempo.get("A");
        check("F02 BACKSPIN baja el tempo saliente", dipped <= 85, "tempo A=" + dipped);

        setField(c, "transitionStart", System.currentTimeMillis() - 60000L);
        step.run();
        int restored = h.tempo.get("A") == null ? 100 : h.tempo.get("A");
        check("F02 BACKSPIN restaura el tempo", restored == 100, "tempo A=" + restored);
    }

    private static void maxSongTriggersEarly() {
        FakeHost h = host();
        h.setCross(0);
        h.position.put("A", 190.0);
        h.duration.put("A", 400.0);
        h.duration.put("B", 400.0);
        AutomixController c = new AutomixController(h, new Handler());
        c.setMaxSongIndex(1); // 3 min
        check("F04 etiqueta de duración máxima", "3 min".equals(c.maxSongLabel()),
                c.maxSongLabel());

        c.start();
        c.tick();
        check("F04 tope de canción dispara transición", h.playing.contains("B"),
                h.playing.toString());
        check("F04 tope de canción se anuncia", h.allActions().contains("TRANSICIÓN A → B"),
                h.allActions());
    }
}
