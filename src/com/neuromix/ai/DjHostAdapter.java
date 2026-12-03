package com.neuromix.ai;

import android.os.Handler;
import android.util.Log;

import com.neuromix.dj.DeckAware;
import com.neuromix.dj.EnginePort;
import com.neuromix.dj.TrackCard;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Adaptador entre el nucleo del DJ (com.neuromix.dj) y el motor real de
 * NeuroMix (AutomixController + MainActivity).
 *
 * El nucleo no sabe nada de Android: solo llama a este puerto. Aqui se traduce
 * trackId <-> deck y se ejecutan los FX con los mandos que ya existen.
 */
final class DjHostAdapter implements EnginePort, DeckAware {

    private static final String TAG = "NeuroMix";

    private final MainActivity host;
    private final AutomixController automix;
    private final Handler handler;
    private final Map<String, TrackCard> catalog;

    /** Un FX por deck: al llegar otro se cancela la retirada anterior. */
    private final Map<String, Runnable> pendingFx = new HashMap<String, Runnable>();

    DjHostAdapter(MainActivity host, AutomixController automix, Handler handler,
                  Map<String, TrackCard> catalog) {
        this.host = host;
        this.automix = automix;
        this.handler = handler;
        this.catalog = catalog;
    }

    // ------------------------------------------------------------ EnginePort

    @Override
    public String currentTrack() {
        DeckView d = host.currentDeck();
        if (d == null) return null;
        Track t = d.currentTrack();
        return t == null ? null : DjCatalog.idFor(t);
    }

    @Override
    public double positionSec(String trackId) {
        DeckView d = deckOf(trackId);
        return d == null ? 0 : d.positionSec();
    }

    @Override
    public double bpm(String trackId) {
        DeckView d = deckOf(trackId);
        if (d != null && d.currentBpm() > 0) return d.currentBpm();
        TrackCard card = catalog.get(trackId);
        return card == null ? 0 : card.bpm;
    }

    @Override
    public boolean isPlaying(String trackId) {
        DeckView d = deckOf(trackId);
        return d != null && d.isPlaying();
    }

    @Override
    public boolean hasTrack(String trackId) {
        return trackId != null && catalog.containsKey(trackId);
    }

    @Override
    public boolean prepareIncoming(String trackId) {
        if (trackId == null) return false;
        DeckView current = host.currentDeck();
        String target = current == null || "A".equals(current.id) ? "B" : "A";
        return host.loadTrackInto(target, trackId);
    }

    @Override
    public void beginTransition(String fromTrackId, String toTrackId, String style, int bars) {
        if (toTrackId == null) return;
        String now = currentTrack();
        if (toTrackId.equals(now)) {
            note("transicion descartada: ya suena " + toTrackId);
            return;
        }
        DeckView current = host.currentDeck();
        String target = current == null || "A".equals(current.id) ? "B" : "A";
        if (!host.loadTrackInto(target, toTrackId)) {
            note("no se pudo cargar " + toTrackId + " en deck " + target);
            return;
        }
        automix.beginPlannedTransition(style, bars, toTrackId);
    }

    @Override
    public boolean isTransitioning() {
        return automix.isTransitioning();
    }

    @Override
    public void applyFx(String trackId, String fx, double amount, int bars) {
        DeckView d = deckOf(trackId);
        if (d == null) {
            note("FX " + fx + " sin deck activo para " + trackId);
            return;
        }
        final String deck = d.id;
        final String name = fx == null ? "" : fx.toLowerCase(Locale.ROOT);
        final int strength = (int) Math.round(clamp(amount, 0, 1) * 1000);

        cancelFx(deck);
        if (name.startsWith("filter") || name.startsWith("filtro")) {
            host.setFilter(deck, true, strength);
        } else if (name.startsWith("reverb") || name.startsWith("eco")
                || name.startsWith("echo")) {
            host.setReverb(deck, true);
        } else if (name.startsWith("bass") || name.startsWith("low")) {
            host.setEqBand(deck, 0, -(int) Math.round(clamp(amount, 0, 1) * 24.0));
        } else if (name.startsWith("high") || name.startsWith("treble")
                || name.startsWith("air")) {
            host.setEqBand(deck, 2, (int) Math.round(clamp(amount, 0, 1) * 12.0));
        } else {
            host.setFilter(deck, true, strength);
        }

        TrackCard card = catalog.get(trackId);
        double bpm = card == null ? 0 : card.bpm;
        long delayMs = bpm > 0
                ? (long) (Math.max(1, bars) * 240.0 / bpm * 1000.0)
                : Math.max(1, bars) * 2000L;

        Runnable restore = new Runnable() {
            public void run() {
                pendingFx.remove(deck);
                DeckView now = host.deck(deck);
                if (now == null) return;
                // La retirada se aplica siempre al deck donde se puso, aunque
                // ya haya otra pista: un filtro olvidado se oiria en la mezcla.
                host.setFilter(deck, false, 0);
                host.setReverb(deck, false);
                host.setEqBand(deck, 0, 0);
                host.setEqBand(deck, 2, 0);
            }
        };
        pendingFx.put(deck, restore);
        handler.postDelayed(restore, Math.max(500, delayMs));
        note("FX " + name + " en " + trackId + " (" + bars + " compases)");
    }

    @Override
    public void drop(String trackId) {
        DeckView d = deckOf(trackId);
        if (d == null || d.analysis == null) {
            note("DROP " + trackId + " (sin analisis)");
            return;
        }
        note("DROP " + trackId + " @" + String.format(Locale.ROOT, "%.1fs",
                d.analysis.dropSec));
    }

    @Override
    public void note(String message) {
        Log.d(TAG, "DJ " + message);
    }

    // ------------------------------------------------------------- DeckAware

    @Override
    public int decks() {
        return 2;
    }

    @Override
    public String deckTrack(int index) {
        DeckView d = host.deckAt(index);
        Track t = d == null ? null : d.currentTrack();
        return t == null ? null : DjCatalog.idFor(t);
    }

    @Override
    public boolean deckPlaying(int index) {
        DeckView d = host.deckAt(index);
        return d != null && d.isPlaying();
    }

    @Override
    public boolean deckActive(int index) {
        return host.deckAt(index) == host.currentDeck();
    }

    @Override
    public int deckBar(int index) {
        DeckView d = host.deckAt(index);
        if (d == null || d.currentTrack() == null) return 0;
        double bpm = d.currentBpm();
        if (bpm <= 0) {
            TrackCard card = catalog.get(DjCatalog.idFor(d.currentTrack()));
            bpm = card == null ? 0 : card.bpm;
        }
        if (bpm <= 0) return 0;
        return (int) Math.floor(d.positionSec() * bpm / 240.0);
    }

    // ---------------------------------------------------------------- ayudas

    /** Cancela FX pendientes (al cerrar la activity o cambiar de modo). */
    void stop() {
        for (Runnable restore : new java.util.ArrayList<Runnable>(pendingFx.values())) {
            handler.removeCallbacks(restore);
        }
        pendingFx.clear();
    }

    private DeckView deckOf(String trackId) {
        if (trackId == null) return null;
        DeckView a = host.deckAt(0);
        if (a != null && same(a, trackId)) return a;
        DeckView b = host.deckAt(1);
        if (b != null && same(b, trackId)) return b;
        return null;
    }

    private static boolean same(DeckView d, String trackId) {
        Track t = d.currentTrack();
        return t != null && trackId.equals(DjCatalog.idFor(t));
    }

    private void cancelFx(String deck) {
        Runnable old = pendingFx.remove(deck);
        if (old != null) handler.removeCallbacks(old);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
