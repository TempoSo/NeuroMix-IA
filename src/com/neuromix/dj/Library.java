package com.neuromix.dj;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Biblioteca de fichas. Es lo unico que el cerebro ve del catalogo: nunca
 * audio, nunca waveform. Cada ficha pesa ~150-250 tokens.
 */
public final class Library {

    private final Map<String, TrackCard> byId = new LinkedHashMap<String, TrackCard>();
    private final Map<String, TrackCard> view =
            Collections.unmodifiableMap(byId);

    public Library(Collection<TrackCard> cards) {
        replaceAll(cards);
    }

    /**
     * Sustituye el catalogo conservando el mapa que ya tienen los componentes
     * (PlanRunner ve los cambios sin reconstruirse). Se llama desde el hilo de
     * la UI cuando termina un analisis.
     */
    public void replaceAll(Collection<TrackCard> cards) {
        byId.clear();
        if (cards == null) return;
        for (TrackCard card : cards) {
            if (card != null) byId.put(card.id, card);
        }
    }

    public Map<String, TrackCard> map() {
        return view;
    }

    public TrackCard get(String id) {
        return id == null ? null : byId.get(id);
    }

    public boolean contains(String id) {
        return id != null && byId.containsKey(id);
    }

    public Collection<TrackCard> all() {
        return byId.values();
    }

    public int size() {
        return byId.size();
    }

    public double averageEnergy(TrackCard card) {
        if (card.sections.isEmpty()) return 0.5;
        double total = 0;
        for (TrackCard.Section section : card.sections) total += section.energy;
        return total / card.sections.size();
    }

    /** Pistas mezclables con {@code from}: BPM y (opcional) armonia. */
    public List<TrackCard> compatible(TrackCard from, double maxBpmPct, boolean harmonicOnly) {
        List<TrackCard> out = new ArrayList<TrackCard>();
        if (from == null) return out;
        for (TrackCard candidate : byId.values()) {
            if (candidate.id.equals(from.id)) continue;
            if (bpmDelta(from, candidate) > maxBpmPct) continue;
            if (harmonicOnly && !from.camelot.isEmpty() && !candidate.camelot.isEmpty()
                    && !PlanValidator.camelotCompatible(from.camelot, candidate.camelot)) continue;
            out.add(candidate);
        }
        return out;
    }

    /**
     * Candidatas ordenadas para el siguiente hueco del set. El objetivo de
     * energia viene del arco del set, no del capricho del modelo.
     */
    public List<TrackCard> candidates(TrackCard from, Collection<String> exclude,
                                      double targetEnergy, double maxBpmPct, int limit) {
        List<TrackCard> out = new ArrayList<TrackCard>();
        if (from == null) return out;
        double fromEnergy = averageEnergy(from);
        double desiredDelta = targetEnergy - fromEnergy;

        for (TrackCard candidate : byId.values()) {
            if (candidate.id.equals(from.id)) continue;
            if (exclude != null && exclude.contains(candidate.id)) continue;
            double bpmPct = bpmDelta(from, candidate);
            if (bpmPct > maxBpmPct) continue;
            if (!from.camelot.isEmpty() && !candidate.camelot.isEmpty()
                    && !PlanValidator.camelotCompatible(from.camelot, candidate.camelot)) continue;

            double delta = averageEnergy(candidate) - fromEnergy;
            double score = -bpmPct * 2.0 - Math.abs(delta - desiredDelta) * 8.0;
            if (from.camelot.equals(candidate.camelot)) score += 3.0;
            else if (sameNumber(from.camelot, candidate.camelot)) score += 2.0;
            else score += 1.0;
            if (candidate.bpm >= from.bpm) score += 0.3;

            out.add(candidate);
        }
        // ordenar por score descendente
        Collections.sort(out, (a, b) -> Double.compare(score(b, from, targetEnergy), score(a, from, targetEnergy)));
        if (limit > 0 && out.size() > limit) return new ArrayList<TrackCard>(out.subList(0, limit));
        return out;
    }

    private double score(TrackCard candidate, TrackCard from, double targetEnergy) {
        double fromEnergy = averageEnergy(from);
        double desiredDelta = targetEnergy - fromEnergy;
        double delta = averageEnergy(candidate) - fromEnergy;
        double score = -bpmDelta(from, candidate) * 2.0 - Math.abs(delta - desiredDelta) * 8.0;
        if (from.camelot.equals(candidate.camelot)) score += 3.0;
        else if (sameNumber(from.camelot, candidate.camelot)) score += 2.0;
        else score += 1.0;
        if (candidate.bpm >= from.bpm) score += 0.3;
        return score;
    }

    public static double bpmDelta(TrackCard from, TrackCard to) {
        return Math.abs(to.bpm - from.bpm) / from.bpm * 100.0;
    }

    private static boolean sameNumber(String a, String b) {
        if (a == null || b == null || a.length() < 2 || b.length() < 2) return false;
        return a.substring(0, a.length() - 1).equals(b.substring(0, b.length() - 1));
    }

    /**
     * Busqueda simple para la tool {@code get_library}: "120-130", "8A",
     * "house", o combinaciones separadas por comas/espacios.
     */
    public List<TrackCard> search(String query) {
        List<TrackCard> out = new ArrayList<TrackCard>();
        if (query == null || query.trim().isEmpty()) {
            out.addAll(byId.values());
            return out;
        }
        String[] tokens = query.trim().toLowerCase(Locale.ROOT).split("[,\\s]+");
        for (TrackCard card : byId.values()) {
            boolean ok = true;
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                if (!matches(card, token)) { ok = false; break; }
            }
            if (ok) out.add(card);
        }
        return out;
    }

    private boolean matches(TrackCard card, String token) {
        String t = token.startsWith("bpm:") ? token.substring(4)
                : token.startsWith("key:") ? token.substring(4) : token;
        if (t.matches("\\d+\\s*-\\s*\\d+")) {
            String[] parts = t.split("-");
            double lo = Double.parseDouble(parts[0].trim());
            double hi = Double.parseDouble(parts[1].trim());
            return card.bpm >= lo && card.bpm <= hi;
        }
        if (t.matches("\\d{1,2}[ab]")) {
            return card.camelot != null && card.camelot.toLowerCase(Locale.ROOT).equals(t);
        }
        return card.id.toLowerCase(Locale.ROOT).contains(t)
                || card.title.toLowerCase(Locale.ROOT).contains(t)
                || card.artist.toLowerCase(Locale.ROOT).contains(t);
    }

    // ---------------------------------------------------------------- JSON

    public String cardsJson(List<TrackCard> cards) {
        List<Object> list = new ArrayList<Object>();
        for (TrackCard card : cards) list.add(cardMap(card));
        return Json.write(list);
    }

    public String cardJson(TrackCard card) {
        return Json.write(cardMap(card));
    }

    public Map<String, Object> cardMap(TrackCard card) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", card.id);
        m.put("artist", card.artist);
        m.put("title", card.title);
        m.put("bpm", Double.valueOf(card.bpm));
        m.put("camelot", card.camelot);
        m.put("durationBars", Integer.valueOf(card.durationBars));
        List<Object> sections = new ArrayList<Object>();
        for (TrackCard.Section s : card.sections) {
            Map<String, Object> sm = new LinkedHashMap<String, Object>();
            sm.put("label", s.label);
            sm.put("startBar", Integer.valueOf(s.startBar));
            sm.put("endBar", Integer.valueOf(s.endBar));
            sm.put("energy", Double.valueOf(s.energy));
            sections.add(sm);
        }
        m.put("sections", sections);
        m.put("mixPoints", new ArrayList<Integer>(card.mixPoints));
        return m;
    }
}
