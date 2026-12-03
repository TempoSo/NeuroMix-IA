package com.neuromix.dj;

/**
 * El unico punto que se sustituye cuando se integra el LLM.
 *
 * Hoy lo implementa {@link RulePlanner} (determinista, instantaneo). Manana lo
 * implementara un adaptador que habla con LiteRT-LM o GGUF y devuelve el mismo
 * {@link SetPlan}. El resto del sistema no cambia.
 */
public interface DjPlanner {

    String name();

    /**
     * Propone un plan para el tramo actual. Puede tardar: el motor sigue
     * sonando con el plan vigente. Devolver {@code null} significa "no hay
     * plan nuevo"; el motor mantiene el anterior o el automix.
     */
    SetPlan plan(PlannerContext context) throws Exception;
}
