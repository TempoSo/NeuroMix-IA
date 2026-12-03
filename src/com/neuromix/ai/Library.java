package com.neuromix.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Biblioteca local + cola del Automix (equivalente a UserAutomixView / Up Next).
 * Guarda Track, notifica cambios y persiste URIs en SharedPreferences.
 */
final class Library {

    interface Listener {
        void onChange();
    }

    static final int FILTER_ALL = 0;
    static final int FILTER_FAVORITES = 1;
    static final int FILTER_RECENT = 2;

    static final int SORT_DEFAULT = 0;
    static final int SORT_TITLE = 1;
    static final int SORT_BPM = 2;
    static final int SORT_RECENT = 3;

    private static final String PREF = "neuromix_library";
    private static final String KEY_SONGS = "songs";
    private static final String KEY_QUEUE = "queue";
    private static final String KEY_SORT = "sort";

    private final List<Track> songs = new ArrayList<>();
    private final List<Track> queue = new ArrayList<>();
    private final List<Track> history = new ArrayList<>();

    private Listener listener;
    private boolean shuffle;
    private boolean repeat = true;
    private int sort = SORT_DEFAULT;

    /** Buscador y filtros de la pestaña Canciones (no se persisten). */
    private String query = "";
    private Track reference;
    private int bpmStep = LibraryFilter.BPM_OFF;
    private boolean matchKey;

    void setListener(Listener listener) {
        this.listener = listener;
    }

    private void changed() {
        if (listener != null) listener.onChange();
    }

    // ------------------------------------------------------------------
    // Persistencia ligera (solo URIs + favoritos + orden de cola)
    // ------------------------------------------------------------------

    static Library load(Context ctx) {
        Library lib = new Library();
        SharedPreferences p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_SONGS, "");
        if (raw == null || raw.isEmpty()) return lib;

        for (String line : raw.split("\n")) {
            if (line.length() == 0) continue;
            String[] parts = line.split("\t");
            try {
                // Un nombre en blanco (entradas viejas o archivos sin metadatos)
                // dejaba la fila muda: se cae al propio URI.
                String savedName = parts.length > 2 ? parts[2].trim() : "";
                String name = savedName.isEmpty() ? parts[0] : parts[2];
                Track t = new Track(Uri.parse(parts[0]), name);
                t.favorite = parts.length > 1 && "1".equals(parts[1]);
                if (parts.length > 3) t.artist = parts[3];
                if (parts.length > 4) t.key = parts[4];
                // Cargar BPM y análisis.
                if (parts.length > 5) {
                    try {
                        double bpm = Double.parseDouble(parts[5]);
                        if (bpm > 0) {
                            t.analysis = new AudioAnalyzer.Result();
                            t.analysis.bpm = bpm;
                            t.analysis.key = parts.length > 6 ? parts[6] : "—";
                            // Si la pasada profunda ya se guardo, el mapa de
                            // secciones y la energia por compas vuelven gratis.
                            AudioAnalyzer.attachDeep(ctx, t.analysis, t.uri);
                        }
                    } catch (Exception ignored) {
                    }
                }
                lib.songs.add(t);
            } catch (Exception ignored) {
            }
        }

        lib.sort = p.getInt(KEY_SORT, SORT_DEFAULT);

        String order = p.getString(KEY_QUEUE, "");
        if (order != null && order.length() > 0) {
            for (String v : order.split(",")) {
                try {
                    int i = Integer.parseInt(v);
                    if (i >= 0 && i < lib.songs.size()) lib.queue.add(lib.songs.get(i));
                } catch (Exception ignored) {
                }
            }
        }
        return lib;
    }

    void save(Context ctx) {
        StringBuilder sb = new StringBuilder();
        for (Track t : songs) {
            String safe = t.name.replace("\n", " ").replace("\t", " ");
            String artist = t.artist == null ? "—" : t.artist.replace("\n", " ").replace("\t", " ");
            String key = t.key == null ? "—" : t.key.replace("\n", " ").replace("\t", " ");
            // Guardar BPM y análisis.
            double bpm = (t.analysis != null) ? t.analysis.bpm : 0;
            String analysisKey = (t.analysis != null && t.analysis.key != null) ? t.analysis.key : "—";
            sb.append(t.uri.toString()).append('\t')
                    .append(t.favorite ? '1' : '0').append('\t')
                    .append(safe).append('\t')
                    .append(artist).append('\t')
                    .append(key).append('\t')
                    .append(bpm).append('\t')
                    .append(analysisKey).append('\n');
        }
        StringBuilder q = new StringBuilder();
        for (Track t : queue) q.append(songs.indexOf(t)).append(',');
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_SONGS, sb.toString())
                .putString(KEY_QUEUE, q.toString())
                .putInt(KEY_SORT, sort)
                .apply();
    }

    // ------------------------------------------------------------------
    // Biblioteca
    // ------------------------------------------------------------------

    int addAll(List<Track> tracks) {
        int added = 0;
        for (Track t : tracks) {
            if (t == null || songs.contains(t)) continue;
            songs.add(t);
            queue.add(t);
            added++;
        }
        if (added > 0) changed();
        return added;
    }

    boolean add(Track track) {
        if (track == null || songs.contains(track)) return false;
        songs.add(track);
        queue.add(track);
        changed();
        return true;
    }

    /**
     * Saca una pista de la biblioteca (archivo borrado o movido) y de todo lo
     * que la referencia: cola, historial y lista de espera. djay tampoco deja
     * entradas muertas ocupando sitio.
     */
    boolean remove(Track track) {
        if (track == null) return false;
        boolean gone = songs.remove(track);
        queue.remove(track);
        history.remove(track);
        if (gone) changed();
        return gone;
    }

    List<Track> songs() {
        return Collections.unmodifiableList(songs);
    }

    List<Track> queue() {
        return Collections.unmodifiableList(queue);
    }

    List<Track> history() {
        return Collections.unmodifiableList(history);
    }

    List<Track> favorites() {
        List<Track> out = new ArrayList<>();
        for (Track t : songs) if (t.favorite) out.add(t);
        return out;
    }

    List<Track> recent() {
        List<Track> out = new ArrayList<>(history);
        Collections.reverse(out);
        if (out.size() > 20) return new ArrayList<>(out.subList(0, 20));
        return out;
    }

    List<Track> filtered(int filter) {
        if (filter == FILTER_FAVORITES) return favorites();
        if (filter == FILTER_RECENT) return recent();
        return songs();
    }

    /** Vista ordenada de la pestaña activa (selector "Predeterminado" de djay). */
    List<Track> sorted(int filter) {
        List<Track> out = new ArrayList<>();
        for (Track t : filtered(filter)) {
            if (matches(t)) out.add(t);
        }
        switch (sort) {
            case SORT_TITLE:
                Collections.sort(out, new java.util.Comparator<Track>() {
                    public int compare(Track a, Track b) {
                        return a.name.compareToIgnoreCase(b.name);
                    }
                });
                break;
            case SORT_BPM:
                Collections.sort(out, new java.util.Comparator<Track>() {
                    public int compare(Track a, Track b) {
                        double ba = a.analysis == null ? 0 : a.analysis.bpm;
                        double bb = b.analysis == null ? 0 : b.analysis.bpm;
                        return Double.compare(bb, ba);
                    }
                });
                break;
            case SORT_RECENT:
                Collections.sort(out, new java.util.Comparator<Track>() {
                    public int compare(Track a, Track b) {
                        return Long.compare(b.addedAt, a.addedAt);
                    }
                });
                break;
            default:
                break;
        }
        return out;
    }

    void cycleSort() {
        sort = (sort + 1) % 4;
        changed();
    }

    String sortName() {
        switch (sort) {
            case SORT_TITLE: return "Título";
            case SORT_BPM: return "BPM";
            case SORT_RECENT: return "Recientes";
            default: return "Predeterminado";
        }
    }

    /**
     * Ajusta buscador y filtros. La referencia es la pista que suena en un deck:
     * el BPM y la tonalidad se comparan contra ella. No notifica para no
     * reentrar en {@link #changed()} desde el refresco de la UI.
     */
    void setViewFilter(String query, Track reference, int bpmStep, boolean matchKey) {
        this.query = query == null ? "" : query;
        this.reference = reference;
        this.bpmStep = bpmStep < 0 || bpmStep >= LibraryFilter.BPM_STEPS
                ? LibraryFilter.BPM_OFF : bpmStep;
        this.matchKey = matchKey;
    }

    /** true si hay algo que reduce la lista (para el "3 de 40 canciones"). */
    boolean hasFilter() {
        return !query.trim().isEmpty()
                || bpmStep != LibraryFilter.BPM_OFF
                || matchKey;
    }

    private String viewKey(Track t) {
        if (t.analysis != null && t.analysis.key != null) return t.analysis.key;
        return t.key;
    }

    private boolean matches(Track t) {
        if (!LibraryFilter.textMatch(t.name, t.artist, query)) return false;

        double bpm = t.analysis == null ? 0 : t.analysis.bpm;
        double referenceBpm = reference == null || reference.analysis == null
                ? 0 : reference.analysis.bpm;
        if (!LibraryFilter.bpmMatch(bpm, referenceBpm, bpmStep)) return false;

        if (matchKey) {
            if (reference == null) return false;
            if (!Camelot.compatible(viewKey(t), viewKey(reference))) return false;
        }
        return true;
    }

    /** Duración total de la biblioteca para la cabecera "7 h 30 min". */
    String totalDurationLabel() {
        long sec = 0;
        for (Track t : songs) {
            if (t.analysis != null && t.analysis.durationSec > 0) {
                sec += (long) t.analysis.durationSec;
            }
        }
        if (sec <= 0) return "—";
        long hours = sec / 3600;
        long mins = (sec % 3600) / 60;
        if (hours > 0) return hours + " h " + mins + " min";
        return mins + " min";
    }

    /** Listas derivadas de los artistas presentes en la biblioteca local. */
    List<String> artistLists() {
        List<String> out = new ArrayList<>();
        for (Track t : songs) {
            String a = t.artist == null || t.artist.isEmpty() ? "—" : t.artist;
            if (!out.contains(a)) out.add(a);
        }
        Collections.sort(out);
        return out;
    }

    void toggleFavorite(Track track) {
        if (track == null) return;
        track.favorite = !track.favorite;
        changed();
    }

    // ------------------------------------------------------------------
    // Cola / Up Next
    // ------------------------------------------------------------------

    void enqueue(Track track) {
        if (track == null || !songs.contains(track)) return;
        if (!queue.contains(track)) queue.add(track);
        changed();
    }

    void removeFromQueue(int position) {
        if (position < 0 || position >= queue.size()) return;
        queue.remove(position);
        changed();
    }

    void moveInQueue(int from, int to) {
        if (from < 0 || from >= queue.size() || to < 0 || to >= queue.size()) return;
        Collections.swap(queue, from, to);
        changed();
    }

    void clearQueue() {
        queue.clear();
        changed();
    }

    void clearHistory() {
        history.clear();
        changed();
    }

    /** Toma la siguiente pista de la cola, rellenándola si hace falta. */
    Track next() {
        return next(null, null);
    }

    /** Igual que next(), pero evita devolver las pistas que ya están en los decks. */
    Track next(Track excludeA, Track excludeB) {
        refill();
        for (int i = 0; i < queue.size(); i++) {
            Track t = queue.get(i);
            if (excludeA != null && t.equals(excludeA)) continue;
            if (excludeB != null && t.equals(excludeB)) continue;
            queue.remove(i);
            changed();
            return t;
        }
        if (queue.isEmpty()) return null;
        Track t = queue.remove(0);
        changed();
        return t;
    }

    /**
     * La pista que devolvería {@link #next(Track, Track)} pero sin sacarla de la
     * cola. Sirve para dejar decodificada la que va a sonar después sin tocar
     * los decks: cuando llega el turno, el motor arranca al instante.
     */
    Track peek(Track excludeA, Track excludeB) {
        refill();
        for (int i = 0; i < queue.size(); i++) {
            Track t = queue.get(i);
            if (excludeA != null && t.equals(excludeA)) continue;
            if (excludeB != null && t.equals(excludeB)) continue;
            return t;
        }
        return queue.isEmpty() ? null : queue.get(0);
    }

    private void refill() {
        if (!queue.isEmpty()) return;
        if (repeat && !history.isEmpty()) {
            queue.add(history.remove(history.size() - 1));
        } else if (!songs.isEmpty()) {
            if (shuffle) {
                queue.add(songs.get((int) (Math.random() * songs.size())));
            } else {
                queue.addAll(songs);
            }
        }
    }

    void markPlayed(Track track) {
        if (track == null) return;
        if (!history.isEmpty() && history.get(history.size() - 1).equals(track)) return;
        history.add(track);
        if (history.size() > 100) history.remove(0);
        changed();
    }

    Track first() {
        return queue.isEmpty() ? null : queue.get(0);
    }

    void setShuffle(boolean value) {
        shuffle = value;
        changed();
    }

    boolean isShuffle() {
        return shuffle;
    }

    void setRepeat(boolean value) {
        repeat = value;
        changed();
    }

    boolean isRepeat() {
        return repeat;
    }
}
