package com.neuromix.dj;

/**
 * Extension opcional de {@link EnginePort} para motores con dos decks.
 *
 * El nucleo no la necesita para ejecutar un plan: solo la usa DjSession para
 * publicar el estado de los dos platos en state.json. El adaptador de NeuroMix
 * la implementa; el motor falso del prototipo tambien puede.
 */
public interface DeckAware {

    /** Numero de decks (2 en NeuroMix). */
    int decks();

    /** Pista cargada en el deck, o null si esta vacio. */
    String deckTrack(int index);

    boolean deckPlaying(int index);

    boolean deckActive(int index);

    /** Compas actual del deck, relativo al inicio de su pista. */
    int deckBar(int index);
}
