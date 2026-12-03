package com.neuromix.dj;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Plan declarativo de un tramo del set. Versionado para descartar planes viejos.
 *
 * Los cues se ordenan por orden de aparicion de pista y luego por compas, para
 * que un plan escrito por el LLM en cualquier orden se ejecute y se muestre de
 * forma coherente.
 */
public final class SetPlan {

    public final int version;
    public final String name;
    public final List<Cue> cues;

    public SetPlan(int version, String name, List<Cue> cues) {
        this.version = version;
        this.name = name == null ? "" : name;

        List<Cue> copy = new ArrayList<Cue>(cues);
        final Map<String, Integer> rank = new LinkedHashMap<String, Integer>();
        for (Cue cue : copy) {
            if (!rank.containsKey(cue.trackId)) rank.put(cue.trackId, Integer.valueOf(rank.size()));
        }
        Collections.sort(copy, new Comparator<Cue>() {
            @Override
            public int compare(Cue a, Cue b) {
                int ra = rank.containsKey(a.trackId) ? rank.get(a.trackId).intValue() : 0;
                int rb = rank.containsKey(b.trackId) ? rank.get(b.trackId).intValue() : 0;
                if (ra != rb) return ra < rb ? -1 : 1;
                if (a.bar != b.bar) return a.bar < b.bar ? -1 : 1;
                return a.id.compareTo(b.id);
            }
        });
        this.cues = Collections.unmodifiableList(copy);
    }

    public int size() {
        return cues.size();
    }

    public Cue cue(String id) {
        for (Cue cue : cues) {
            if (cue.id.equals(id)) return cue;
        }
        return null;
    }

    public int transitionCount() {
        int n = 0;
        for (Cue cue : cues) if (cue.type == Cue.Type.TRANSITION) n++;
        return n;
    }

    public String describe() {
        return "v" + version + " (" + cues.size() + " cues, "
                + transitionCount() + " transiciones)";
    }
}
