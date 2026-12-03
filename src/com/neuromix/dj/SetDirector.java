package com.neuromix.dj;

/**
 * Arco de energia del set. Es lo que impide que el cerebro planifique cuatro
 * drops seguidos: cada hueco tiene una energia objetivo y una fase.
 */
public final class SetDirector {

    private static final double[] ARC = {
            0.35, 0.42, 0.50, 0.58, 0.66, 0.74, 0.82,
            0.88, 0.90, 0.84, 0.74, 0.62, 0.50
    };

    private final double mood; // 0 = relajado, 0.5 = neutro, 1 = cañero

    public SetDirector() {
        this(0.5);
    }

    public SetDirector(double mood) {
        this.mood = Math.max(0.0, Math.min(1.0, mood));
    }

    public double mood() {
        return mood;
    }

    public double targetEnergy(int trackIndex) {
        double base;
        if (trackIndex <= 0) {
            base = ARC[0];
        } else if (trackIndex >= ARC.length - 1) {
            base = ARC[ARC.length - 1];
        } else {
            int i = trackIndex;
            base = ARC[i];
        }
        double scaled = base * (0.7 + 0.6 * mood);
        return Math.max(0.15, Math.min(1.0, scaled));
    }

    public String phase(int trackIndex) {
        if (trackIndex <= 1) return "WARMUP";
        if (trackIndex <= 4) return "BUILD";
        if (trackIndex <= 8) return "PEAK";
        if (trackIndex <= 10) return "RELEASE";
        return "CLOSE";
    }

    public String describe(int trackIndex) {
        return phase(trackIndex) + " (objetivo "
                + String.format(java.util.Locale.ROOT, "%.2f", targetEnergy(trackIndex)) + ")";
    }
}
