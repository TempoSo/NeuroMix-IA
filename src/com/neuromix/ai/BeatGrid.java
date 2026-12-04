package com.neuromix.ai;

/**
 * Rejilla de beats de una pista: tempo fijo y fase del primer beat.
 *
 * <p>Es Java puro (sin Android) para poder probarla en el arnes JVM. No
 * reproduce la pista: solo traduce entre segundos del archivo y beats. El
 * tempo efectivo del deck (tempoMul) no entra aqui; un salto de 4 beats son
 * 4 beats del archivo suene mas rapido o mas lento.</p>
 *
 * <p>El beat 0 es el downbeat del primer compas. Es una suposicion: la rejilla
 * solo sabe donde caen los golpes, no cual de ellos abre el compas. Un
 * desplazamiento manual ({@link #withDownbeatShift}) corrige el caso raro.</p>
 */
final class BeatGrid {

    /** Beats por compas en musica de baile (4/4). */
    static final int BAR_BEATS = 4;

    /** BPM de la rejilla (tempo base de la pista, sin tempoMul). */
    final double bpm;
    /** Segundos del beat 0, normalizado a [0, beatSec). */
    final double firstBeat;
    /** Duracion del archivo en segundos; 0 si no se conoce. */
    final double durationSec;
    /** Segundos por beat. */
    final double beatSec;
    /** Beats que hay que restar para que el beat 0 sea el downbeat (0..3). */
    final int downbeatShift;

    private BeatGrid(double bpm, double firstBeat, double durationSec, int downbeatShift) {
        this.bpm = bpm;
        this.beatSec = 60.0 / bpm;
        this.durationSec = durationSec > 0 ? durationSec : 0;
        this.firstBeat = normalize(firstBeat, this.beatSec);
        this.downbeatShift = ((downbeatShift % BAR_BEATS) + BAR_BEATS) % BAR_BEATS;
    }

    /**
     * Rejilla con una fase conocida. Devuelve {@code null} si el BPM no sirve.
     */
    static BeatGrid of(double bpm, double firstBeatSec, double durationSec) {
        if (!(bpm > 0) || Double.isNaN(bpm) || Double.isInfinite(bpm)) return null;
        return new BeatGrid(bpm, firstBeatSec, durationSec, 0);
    }

    /**
     * Rejilla a partir de los beats detectados. La fase se ajusta a todos los
     * beats con una media circular, que aguanta beats perdidos o de mas sin
     * desplazar la rejilla como haria una media normal.
     */
    static BeatGrid fromBeats(double bpm, double[] beats, double durationSec) {
        if (!(bpm > 0) || Double.isNaN(bpm) || Double.isInfinite(bpm)) return null;
        double beatSec = 60.0 / bpm;
        double first = 0;
        double sx = 0;
        double sy = 0;
        int used = 0;
        if (beats != null) {
            for (double t : beats) {
                if (!(t >= 0) || Double.isNaN(t) || Double.isInfinite(t)) continue;
                double angle = 2 * Math.PI * (t / beatSec);
                sx += Math.cos(angle);
                sy += Math.sin(angle);
                used++;
            }
        }
        if (used > 0 && (Math.abs(sx) > 1e-9 || Math.abs(sy) > 1e-9)) {
            double angle = Math.atan2(sy, sx);
            if (angle < 0) angle += 2 * Math.PI;
            first = angle / (2 * Math.PI) * beatSec;
        } else if (used > 0) {
            first = beats[0];
        }
        return new BeatGrid(bpm, first, durationSec, 0);
    }

    /** Copia con otro downbeat (0 = el primer beat detectado abre el compas). */
    BeatGrid withDownbeatShift(int shift) {
        return new BeatGrid(bpm, firstBeat, durationSec, shift);
    }

    boolean valid() {
        return bpm > 0 && beatSec > 0;
    }

    // --- traduccion tiempo <-> beat -------------------------------------

    /** Beat (con decimales) en el que cae un segundo del archivo. */
    double beatAt(double sec) {
        return (sec - firstBeat) / beatSec;
    }

    /** Segundo del archivo en el que cae un beat (admite decimales). */
    double secAtBeat(double beat) {
        return firstBeat + beat * beatSec;
    }

    /** Fase dentro del beat: 0 justo en el beat, 0,5 a mitad. */
    double phaseAt(double sec) {
        double b = beatAt(sec);
        return b - Math.floor(b);
    }

    /** Fase dentro del compas: 0 en el downbeat, 0,5 en el tercer beat. */
    double barPhaseAt(double sec) {
        double b = (beatAt(sec) - downbeatShift) / BAR_BEATS;
        return b - Math.floor(b);
    }

    double nearestBeat(double sec) {
        return secAtBeat(Math.round(beatAt(sec)));
    }

    double nextBeat(double sec) {
        return secAtBeat(Math.floor(beatAt(sec) + 1e-9) + 1);
    }

    double prevBeat(double sec) {
        return secAtBeat(Math.ceil(beatAt(sec) - 1e-9) - 1);
    }

    int nearestBeatIndex(double sec) {
        return (int) Math.round(beatAt(sec));
    }

    /** Numero de compas (puede ser negativo si la rejilla empieza antes de 0). */
    int barAt(double sec) {
        return (int) Math.floor((beatAt(sec) - downbeatShift) / BAR_BEATS);
    }

    /** Segundo en el que empieza un compas. */
    double barStart(int bar) {
        return secAtBeat(bar * (double) BAR_BEATS + downbeatShift);
    }

    /** Beats de rejilla que caen dentro de [from, to], extremos incluidos. */
    int beatsBetween(double from, double to) {
        if (!(to >= from)) return 0;
        long a = (long) Math.ceil(beatAt(from) - 1e-9);
        long b = (long) Math.floor(beatAt(to) + 1e-9);
        if (b < a) return 0;
        return (int) Math.min(Integer.MAX_VALUE, b - a + 1);
    }

    // --- operaciones musicales ------------------------------------------

    /**
     * Lleva un segundo a la rejilla mas cercana. {@code stepBeats} es la
     * resolucion: 0,25 (semicorchea), 0,5 (corchea), 1 (beat), 2 (blanca) o
     * 4 (compas). Devuelve el valor original si el paso no es valido.
     */
    double quantize(double sec, double stepBeats) {
        if (!(stepBeats > 0) || Double.isNaN(stepBeats) || Double.isInfinite(stepBeats)) {
            return clamp(sec);
        }
        double beat = beatAt(sec);
        double q = Math.round(beat / stepBeats) * stepBeats;
        return clamp(secAtBeat(q));
    }

    /**
     * Salto relativo de {@code beats} posiciones. Si {@code quantized}, se
     * cuenta desde el beat actual (no desde la posicion exacta), que es lo que
     * hace un beat jump con quantize activo.
     */
    double jump(double sec, double beats, boolean quantized) {
        double from = quantized ? Math.round(beatAt(sec)) : beatAt(sec);
        return clamp(secAtBeat(from + beats));
    }

    /** Deja el segundo dentro de [0, duracion]. */
    double clamp(double sec) {
        if (Double.isNaN(sec)) return 0;
        if (sec < 0) return 0;
        if (durationSec > 0 && sec > durationSec) return durationSec;
        return sec;
    }

    private static double normalize(double value, double period) {
        if (!(period > 0) || Double.isNaN(value) || Double.isInfinite(value)) return 0;
        double v = value - Math.floor(value / period) * period;
        // El redondeo puede dejar v == period; se devuelve 0.
        return v >= period ? 0 : v;
    }
}
