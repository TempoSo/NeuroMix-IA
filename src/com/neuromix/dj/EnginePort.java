package com.neuromix.dj;

/**
 * Puerto de ejecucion. Es un subconjunto del AutomixController.Host real de
 * NeuroMix, para que el PlanRunner se pueda portar casi tal cual.
 */
public interface EnginePort {

    String currentTrack();

    double positionSec(String trackId);

    double bpm(String trackId);

    boolean isPlaying(String trackId);

    boolean hasTrack(String trackId);

    /** Precarga la pista entrante en el deck libre. Devuelve si pudo. */
    boolean prepareIncoming(String trackId);

    /** Arranca la transicion. El motor la resuelve en beats. */
    void beginTransition(String fromTrackId, String toTrackId, String style, int bars);

    boolean isTransitioning();

    void applyFx(String trackId, String fx, double amount, int bars);

    void drop(String trackId);

    void note(String message);
}
