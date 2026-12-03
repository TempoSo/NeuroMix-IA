package com.neuromix.dj;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Fotografia inmutable de lo que el cerebro necesita para planificar. Se
 * construye en el hilo del motor y se entrega al planificador (que puede vivir
 * en otro hilo o en otro proceso).
 */
public final class PlannerContext {

    public final Library library;
    public final TrackCard current;
    public final String currentTrackId;
    public final int bar;
    public final int beat;
    public final int barsRemaining;
    public final double energyNow;
    public final double targetEnergy;
    public final String phase;
    public final int trackIndex;
    public final List<String> recentTracks;
    public final List<TrackCard> candidates;
    public final int maxCues;
    public final double maxBpmPct;

    public PlannerContext(Library library, TrackCard current, int bar, int beat,
                          double targetEnergy, String phase, int trackIndex,
                          List<String> recentTracks, List<TrackCard> candidates,
                          int maxCues, double maxBpmPct) {
        this.library = library;
        this.current = current;
        this.currentTrackId = current == null ? null : current.id;
        this.bar = bar;
        this.beat = beat;
        this.barsRemaining = current == null ? 0 : Math.max(0, current.durationBars - bar);
        this.energyNow = current == null ? 0.5 : current.energyAt(bar);
        this.targetEnergy = targetEnergy;
        this.phase = phase;
        this.trackIndex = trackIndex;
        this.recentTracks = Collections.unmodifiableList(new ArrayList<String>(recentTracks));
        this.candidates = Collections.unmodifiableList(new ArrayList<TrackCard>(candidates));
        this.maxCues = maxCues;
        this.maxBpmPct = maxBpmPct;
    }

    public List<TrackCard> candidatesWith(TrackCard extra, int limit) {
        List<TrackCard> out = new ArrayList<TrackCard>(candidates);
        if (extra != null && !out.contains(extra)) out.add(0, extra);
        if (limit > 0 && out.size() > limit) return new ArrayList<TrackCard>(out.subList(0, limit));
        return out;
    }
}
