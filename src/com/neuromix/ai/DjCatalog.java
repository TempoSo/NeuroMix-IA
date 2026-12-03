package com.neuromix.ai;

import com.neuromix.dj.Camelot;
import com.neuromix.dj.TrackCard;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Puente entre la biblioteca real de NeuroMix y el catalogo que consume el
 * cerebro ({@link TrackCard}).
 *
 * Todo lo que sale de aqui esta en compases y en 0..1, nunca en segundos ni en
 * buffers de audio: el LLM no necesita (ni debe) ver la onda.
 */
final class DjCatalog {

    private static final int BLOCK = 8;

    private DjCatalog() {
    }

    /** Id estable y corto para un plan: "t" + hash de la URI. */
    static String idFor(Track track) {
        if (track == null || track.uri == null) return null;
        return "t" + Integer.toHexString(track.uri.toString().hashCode());
    }

    /**
     * Ficha de la pista. Devuelve null si aun no hay BPM: mejor no ofrecer al
     * cerebro una pista que el motor no sabria mezclar.
     */
    static TrackCard card(Track track) {
        if (track == null || track.analysis == null || track.analysis.bpm <= 0) return null;
        AudioAnalyzer.Result a = track.analysis;

        int bars = a.durationBars;
        if (bars <= 0 && a.durationSec > 0) {
            bars = (int) Math.ceil(a.durationSec * a.bpm / 240.0);
        }
        if (bars <= 0) bars = 64;

        List<TrackCard.Section> sections = sections(a.barEnergy, bars, a.deep);
        return new TrackCard(
                idFor(track),
                artistOf(track),
                track.name == null ? "pista" : track.name,
                a.bpm,
                Camelot.fromKey(a.key),
                bars,
                sections,
                mixPoints(sections, bars));
    }

    // ------------------------------------------------------------------
    // Secciones
    // ------------------------------------------------------------------

    private static List<TrackCard.Section> sections(float[] barEnergy, int bars, boolean deep) {
        if (!deep || barEnergy == null || barEnergy.length < BLOCK) return fallback(bars);

        int blocks = (bars + BLOCK - 1) / BLOCK;
        double[] energy = new double[blocks];
        String[] labels = new String[blocks];

        double previous = 0.6;
        for (int b = 0; b < blocks; b++) {
            double sum = 0;
            int count = 0;
            for (int i = 0; i < BLOCK; i++) {
                int bar = b * BLOCK + i;
                if (bar >= bars) break;
                sum += barEnergy[Math.min(bar, barEnergy.length - 1)];
                count++;
            }
            double e = count == 0 ? previous : sum / count;
            energy[b] = e;

            boolean lastQuarter = b * BLOCK >= bars * 3 / 4;
            String label;
            if (b == 0 && e < 0.72) label = "INTRO";
            else if (lastQuarter && e < 0.55) label = "OUTRO";
            else if (e >= 0.80) label = "DROP";
            else if (e <= 0.40) label = "BREAK";
            else if (e - previous >= 0.12) label = "BUILD";
            else label = "GROOVE";

            labels[b] = label;
            previous = e;
        }

        List<TrackCard.Section> out = new ArrayList<TrackCard.Section>();
        int start = 0;
        for (int b = 1; b <= blocks; b++) {
            if (b < blocks && labels[b].equals(labels[b - 1])) continue;
            int startBar = start * BLOCK;
            int endBar = Math.min(bars, b * BLOCK);
            if (endBar > startBar) {
                double sum = 0;
                for (int i = start; i < b; i++) sum += energy[i];
                out.add(new TrackCard.Section(labels[b - 1], startBar, endBar,
                        sum / Math.max(1, b - start)));
            }
            start = b;
        }
        if (out.isEmpty()) return fallback(bars);
        return out;
    }

    /** Sin analisis profundo: estructura generica pero siempre valida. */
    private static List<TrackCard.Section> fallback(int bars) {
        List<TrackCard.Section> out = new ArrayList<TrackCard.Section>();
        int intro = Math.max(4, Math.min(16, bars / 4));
        int outro = Math.max(4, Math.min(16, bars / 4));
        int outroStart = Math.max(intro + 4, bars - outro);
        if (outroStart >= bars) outroStart = Math.max(intro, bars - 1);

        if (intro > 0) out.add(new TrackCard.Section("INTRO", 0, intro, 0.42));
        if (outroStart > intro) out.add(new TrackCard.Section("GROOVE", intro, outroStart, 0.70));
        if (bars > outroStart) out.add(new TrackCard.Section("OUTRO", outroStart, bars, 0.45));
        if (out.isEmpty()) out.add(new TrackCard.Section("GROOVE", 0, bars, 0.6));
        return out;
    }

    // ------------------------------------------------------------------
    // Puntos de mezcla
    // ------------------------------------------------------------------

    private static List<Integer> mixPoints(List<TrackCard.Section> sections, int bars) {
        Set<Integer> points = new TreeSet<Integer>();
        for (int bar = 16; bar <= bars - 4; bar += 16) points.add(bar);
        for (TrackCard.Section s : sections) {
            if (s.startBar >= 8 && s.startBar <= bars - 4) points.add(s.startBar);
        }
        if (points.isEmpty()) {
            // Pista muy corta: un unico punto valido dentro de la pista, para
            // que el validador no rechace el plan entero.
            points.add(bars >= 8 ? Math.max(4, Math.min(bars - 4, 16))
                    : Math.max(1, bars / 2));
        }
        return new ArrayList<Integer>(points);
    }

    private static String artistOf(Track track) {
        if (track.artist == null || track.artist.isEmpty() || "—".equals(track.artist)) {
            return "desconocido";
        }
        return track.artist;
    }
}
