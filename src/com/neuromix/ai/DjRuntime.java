package com.neuromix.ai;

import android.os.Handler;
import android.util.Log;

import com.neuromix.dj.Cue;
import com.neuromix.dj.DjSession;
import com.neuromix.dj.PlannerContext;
import com.neuromix.dj.RulePlanner;
import com.neuromix.dj.SetDirector;
import com.neuromix.dj.SetPlan;
import com.neuromix.dj.TrackCard;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Cableado del cerebro DJ dentro de la app real.
 *
 * El ticker de 120 ms llama a {@link #tick()} antes que a
 * {@link AutomixController#tick()}. Aqui se:
 *
 *  - mantiene el catalogo de fichas al dia,
 *  - lee el plan que deja el cerebro en {@code files/dj/plan.json},
 *  - ejecuta los cues en el compas exacto,
 *  - pide el analisis profundo de la pista que suena,
 *  - (opcional) genera un plan de reglas si no hay cerebro conectado.
 *
 * No decide musica en tiempo real: solo valida y dispara planes ya escritos.
 */
final class DjRuntime {

    private static final String TAG = "NeuroMix";
    private static final long PLAN_POLL_MS = 500;
    private static final long CATALOG_SCAN_MS = 5000;
    private static final long STATE_WRITE_MS = 2000;
    private static final long AUTOPLAN_MIN_MS = 20000;

    private final MainActivity host;
    private final AutomixController automix;
    private final Handler handler;
    /**
     * Analisis profundo en su propio hilo. Decodificar una pista entera puede
     * tardar decenas de segundos: si compartiera el ejecutor de la UI, una
     * precarga o un analisis rapido se quedarian esperando detras.
     */
    private final ExecutorService deepExecutor = Executors.newSingleThreadExecutor();

    private final com.neuromix.dj.Library catalog =
            new com.neuromix.dj.Library(new ArrayList<TrackCard>());
    private final DjHostAdapter engine;
    private final DjSession session;
    private final RulePlanner planner;

    private final File dir;
    private final File planFile;
    private final File stateFile;
    private final File libraryFile;

    private final boolean autoplan;
    private final Set<String> deepRequested = new HashSet<String>();

    private String lastPlanRaw = "";
    private long lastPlanCheck;
    private long lastCatalogScan;
    private long lastCatalogSignature = Long.MIN_VALUE;
    private long lastStateWrite;
    private long lastAutoplan;
    private boolean lastDrives;
    private String lastState = "";

    DjRuntime(MainActivity host, AutomixController automix, Handler handler) {
        this.host = host;
        this.automix = automix;
        this.handler = handler;

        this.dir = new File(host.getFilesDir(), "dj");
        this.planFile = new File(dir, "plan.json");
        this.stateFile = new File(dir, "state.json");
        this.libraryFile = new File(dir, "library.json");
        if (!dir.exists()) dir.mkdirs();

        this.engine = new DjHostAdapter(host, automix, handler, catalog.map());
        this.session = new DjSession(engine, catalog, new SetDirector(), new Consumer<String>() {
            @Override
            public void accept(String message) {
                Log.d(TAG, "DJ " + message);
            }
        });
        this.planner = new RulePlanner(catalog);

        this.autoplan = host.getIntent() != null
                && host.getIntent().getBooleanExtra("dj_autoplan", false);

        refreshCatalog();
        writeState();
        Log.d(TAG, "DJ runtime listo: " + catalog.all().size()
                + " fichas, autoplan=" + autoplan
                + ", plan=" + planFile.getAbsolutePath());
    }

    // ------------------------------------------------------------------ ciclo

    void tick() {
        long now = System.currentTimeMillis();

        if (now - lastCatalogScan >= CATALOG_SCAN_MS) {
            lastCatalogScan = now;
            refreshCatalog();
        }

        pollPlan(now);
        session.tick();

        boolean drives = planDrivesNow();
        if (drives != lastDrives) {
            // Con plan manda el plan; sin plan, el automix de siempre.
            automix.setAutoTrigger(!drives);
            lastDrives = drives;
        }

        deepAnalyzeDecks();

        if (autoplan) autoplan(now);

        if (now - lastStateWrite >= STATE_WRITE_MS) {
            lastStateWrite = now;
            writeState();
        }
    }

    void stop() {
        engine.stop();
        session.cancel();
        automix.setAutoTrigger(true);
        // Ultimo estado util para depurar sin dejar escrituras periodicas vivas.
        writeState();
        deepExecutor.shutdownNow();
    }

    // -------------------------------------------------------------- catalogo

    private void refreshCatalog() {
        long signature = 17;
        List<Track> tracks = host.allTracks();
        for (Track t : tracks) {
            signature = signature * 31 + (t.uri == null ? 0 : t.uri.hashCode());
            signature = signature * 31
                    + (t.analysis == null ? 0 : System.identityHashCode(t.analysis));
        }
        signature = signature * 31 + tracks.size();
        if (signature == lastCatalogSignature) return;
        lastCatalogSignature = signature;

        List<TrackCard> cards = new ArrayList<TrackCard>();
        for (Track t : tracks) {
            // La biblioteca solo persiste BPM/key: la duracion sale de la cache
            // rapida del analizador. Sin ella los compases serian inventados.
            if (t.analysis != null && t.analysis.durationSec <= 0 && t.uri != null) {
                double dur = AudioAnalyzer.cachedDurationSec(host, t.uri);
                if (dur > 0) t.analysis.durationSec = dur;
            }
            TrackCard card = DjCatalog.card(t);
            if (card != null) cards.add(card);
        }
        catalog.replaceAll(cards);
        writeLibrary();
    }

    // --------------------------------------------------------------- cerebro

    /**
     * El plan manda solo mientras tenga algo pendiente en la pista que suena.
     *
     * Si el cerebro se queda a medias (un cue de una pista a la que nunca se
     * llega, un plan viejo en disco), el automix de siempre retoma el control:
     * el set nunca se queda en silencio esperando instrucciones.
     */
    private boolean planDrivesNow() {
        if (!session.hasPlan()) return false;
        String now = engine.currentTrack();
        if (now == null) return false;
        for (Cue cue : session.runner().pendingCues()) {
            if (now.equals(cue.trackId)) return true;
        }
        return false;
    }

    private void pollPlan(long now) {
        if (now - lastPlanCheck < PLAN_POLL_MS) return;
        lastPlanCheck = now;

        if (!planFile.exists()) {
            if (!lastPlanRaw.isEmpty()) {
                lastPlanRaw = "";
                session.cancel();
                Log.d(TAG, "DJ plan cancelado: plan.json retirado");
            }
            return;
        }

        String raw;
        try {
            raw = readFile(planFile);
        } catch (Exception e) {
            Log.d(TAG, "DJ plan ilegible: " + e.getMessage());
            return;
        }
        // Algun editor guarda UTF-8 con BOM: PlanCodec no lo espera.
        if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') raw = raw.substring(1);
        if (raw.equals(lastPlanRaw)) return;
        lastPlanRaw = raw;

        DjSession.Result result = session.commit(raw);
        Log.d(TAG, "DJ plan.json -> " + result);
        if (result.ok && result.plan != null) {
            host.action("Plan DJ v" + result.plan.version + " · "
                    + result.plan.size() + " cues");
        }
    }

    private void autoplan(long now) {
        if (now - lastAutoplan < AUTOPLAN_MIN_MS) return;
        if (!session.needsPlan()) return;
        lastAutoplan = now;

        PlannerContext context = session.context();
        if (context == null || context.current == null) return;

        SetPlan plan = planner.plan(context);
        if (plan == null) {
            Log.d(TAG, "DJ autoplan: sin candidatos validos");
            return;
        }
        DjSession.Result result = session.commitPlan(plan);
        Log.d(TAG, "DJ autoplan -> " + result);
    }

    // --------------------------------------------------------------- analisis

    private void deepAnalyzeDecks() {
        // Sin plan ni cerebro no hay a quien servir: no gastamos CPU decodificando
        // la pista entera mientras suena (el automix de siempre no lo necesita).
        if (!session.hasPlan() && !autoplan) return;
        if (deepExecutor.isShutdown()) return;

        // Primero la pista que suena: sus secciones son las que el plan usa ya.
        int first = host.currentDeck() == host.deckAt(1) ? 1 : 0;
        for (int k = 0; k < 2; k++) {
            DeckView deck = host.deckAt((first + k) % 2);
            final Track track = deck == null ? null : deck.currentTrack();
            if (track == null || track.analysis == null || track.analysis.deep) continue;

            final String id = DjCatalog.idFor(track);
            if (id == null || !deepRequested.add(id)) continue;

            deepExecutor.execute(new Runnable() {
                public void run() {
                    try {
                        final AudioAnalyzer.Result deep =
                                AudioAnalyzer.analyzeDeep(host, track.uri);
                        handler.post(new Runnable() {
                            public void run() {
                                if (track.analysis != null && track.analysis.deep) return;
                                track.analysis = deep;
                                DeckView a = host.deckAt(0);
                                DeckView b = host.deckAt(1);
                                if (a != null && track.equals(a.currentTrack())) a.analysis = deep;
                                if (b != null && track.equals(b.currentTrack())) b.analysis = deep;
                                lastCatalogScan = 0;
                                Log.d(TAG, "DJ analisis profundo " + id + ": "
                                        + deep.durationBars + " compases");
                            }
                        });
                    } catch (Exception e) {
                        Log.d(TAG, "DJ analisis profundo fallo " + id + ": " + e.getMessage());
                        // Un fallo transitorio (archivo ocupado, codec) no debe
                        // impedir reintentarlo en una pista posterior.
                        handler.post(new Runnable() {
                            public void run() {
                                deepRequested.remove(id);
                            }
                        });
                    }
                }
            });
        }
    }

    // ------------------------------------------------------------------ disco

    private void writeState() {
        try {
            String json = session.stateJson();
            // El ticker escribe cada 2 s: si nada cambio no merece la pena
            // tocar el disco (esto corre siempre, haya plan o no).
            if (json.equals(lastState)) return;
            writeFile(stateFile, json);
            lastState = json;
        } catch (Exception e) {
            Log.d(TAG, "DJ state.json fallo: " + e.getMessage());
        }
    }

    private void writeLibrary() {
        try {
            writeFile(libraryFile,
                    catalog.cardsJson(new ArrayList<TrackCard>(catalog.all())));
        } catch (Exception e) {
            Log.d(TAG, "DJ library.json fallo: " + e.getMessage());
        }
    }

    private static String readFile(File file) throws Exception {
        InputStream in = new FileInputStream(file);
        try {
            byte[] buffer = new byte[(int) Math.min(file.length(), 1 << 20)];
            int read = 0;
            while (read < buffer.length) {
                int n = in.read(buffer, read, buffer.length - read);
                if (n < 0) break;
                read += n;
            }
            return new String(buffer, 0, read, "UTF-8");
        } finally {
            in.close();
        }
    }

    private static void writeFile(File file, String text) throws Exception {
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write(text.getBytes("UTF-8"));
        } finally {
            out.close();
        }
    }
}
