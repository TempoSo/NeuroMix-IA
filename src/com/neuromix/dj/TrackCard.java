package com.neuromix.dj;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ficha compacta de una pista: lo que el planificador (LLM o reglas) necesita
 * saber sin recibir audio ni waveform.
 *
 * Todo esta expresado en COMPASES, no en segundos, para que el plan sobreviva
 * a cambios de tempo, pausas y seeks.
 */
public final class TrackCard {

    public static final class Section {
        public final String label;   // INTRO, BUILD, DROP, BREAK, OUTRO
        public final int startBar;
        public final int endBar;
        public final double energy;  // 0..1

        public Section(String label, int startBar, int endBar, double energy) {
            this.label = label;
            this.startBar = startBar;
            this.endBar = endBar;
            this.energy = Math.max(0.0, Math.min(1.0, energy));
        }

        public boolean contains(int bar) {
            return bar >= startBar && bar < endBar;
        }

        @Override
        public String toString() {
            return label + "[" + startBar + ".." + endBar + "]";
        }
    }

    public final String id;
    public final String artist;
    public final String title;
    public final double bpm;
    public final String camelot;   // 8A, 9A, 8B...
    public final int durationBars;
    public final List<Section> sections;
    /** Compases donde una transicion cae en frase y no rompe la estructura. */
    public final List<Integer> mixPoints;

    public TrackCard(String id, String artist, String title, double bpm, String camelot,
                     int durationBars, List<Section> sections, List<Integer> mixPoints) {
        if (bpm <= 0) throw new IllegalArgumentException("bpm");
        if (durationBars <= 0) throw new IllegalArgumentException("durationBars");
        this.id = id;
        this.artist = artist;
        this.title = title;
        this.bpm = bpm;
        this.camelot = camelot;
        this.durationBars = durationBars;

        List<Section> copy = new ArrayList<Section>(sections);
        Collections.sort(copy, (a, b) -> Integer.compare(a.startBar, b.startBar));
        this.sections = Collections.unmodifiableList(copy);

        List<Integer> mixes = new ArrayList<Integer>(mixPoints);
        Collections.sort(mixes);
        this.mixPoints = Collections.unmodifiableList(mixes);
    }

    public Section sectionAt(int bar) {
        for (Section s : sections) {
            if (s.contains(bar)) return s;
        }
        return sections.isEmpty() ? null : sections.get(sections.size() - 1);
    }

    public double energyAt(int bar) {
        Section s = sectionAt(bar);
        return s == null ? 0.5 : s.energy;
    }

    public int lastMixPointBefore(int bar) {
        int best = -1;
        for (int p : mixPoints) {
            if (p <= bar) best = p;
        }
        return best;
    }

    public boolean hasMixPoint(int bar) {
        return mixPoints.contains(bar);
    }

    public String label() {
        return artist + " - " + title;
    }

    @Override
    public String toString() {
        return id + " (" + label() + ", " + String.format("%.0f", bpm) + " BPM, " + camelot + ")";
    }
}
