package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas de la rejilla de beats en JVM pura. Comprueban la aritmetica
 * (beats, compases, quantize, saltos), no el detector de audio.
 */
public final class BeatGridTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static void near(String name, double got, double want, double tol) {
        check(name, Math.abs(got - want) <= tol, got + " (esperado " + want + ")");
    }

    public static void main(String[] args) {
        // ---- Rejilla basica: 120 BPM, primer beat en 0, 60 s ----
        BeatGrid g = BeatGrid.of(120, 0, 60);
        check("rejilla valida", g != null && g.valid(), null);
        near("beatSec 120", g.beatSec, 0.5, 1e-9);
        near("beatAt 2 s", g.beatAt(2), 4, 1e-9);
        near("secAtBeat 4", g.secAtBeat(4), 2, 1e-9);
        near("nearestBeat 2,24", g.nearestBeat(2.24), 2.0, 1e-9);
        near("nearestBeat 2,26", g.nearestBeat(2.26), 2.5, 1e-9);
        near("phaseAt 2,1", g.phaseAt(2.1), 0.2, 1e-9);
        near("nextBeat 2,1", g.nextBeat(2.1), 2.5, 1e-9);
        near("prevBeat 2,1", g.prevBeat(2.1), 2.0, 1e-9);
        near("nextBeat justo en beat", g.nextBeat(2.0), 2.5, 1e-9);
        near("prevBeat justo en beat", g.prevBeat(2.0), 1.5, 1e-9);

        // ---- Compases (4/4): 0 s = compas 0, 2 s = compas 1 ----
        check("barAt 0", g.barAt(0) == 0, "" + g.barAt(0));
        check("barAt 2 s", g.barAt(2) == 1, "" + g.barAt(2));
        check("barAt 7,9 s", g.barAt(7.9) == 3, "" + g.barAt(7.9));
        near("barStart 1", g.barStart(1), 2.0, 1e-9);
        near("barPhaseAt 3 s", g.barPhaseAt(3), 0.5, 1e-9);
        near("barPhaseAt 2 s", g.barPhaseAt(2), 0.0, 1e-9);

        // ---- Beats entre dos puntos ----
        check("beatsBetween 0..2", g.beatsBetween(0, 2) == 5,
                "" + g.beatsBetween(0, 2));
        check("beatsBetween 0,1..1,9", g.beatsBetween(0.1, 1.9) == 3,
                "" + g.beatsBetween(0.1, 1.9));
        check("beatsBetween invertido", g.beatsBetween(2, 0) == 0, null);

        // ---- Quantize ----
        near("quantize 1/4", g.quantize(2.3, 0.25), 2.25, 1e-9);
        near("quantize 1/2", g.quantize(2.3, 0.5), 2.25, 1e-9);
        near("quantize beat", g.quantize(2.3, 1), 2.5, 1e-9);
        near("quantize compas", g.quantize(2.3, 4), 2.0, 1e-9);
        near("quantize paso 0", g.quantize(2.3, 0), 2.3, 1e-9);
        near("quantize negativo", g.quantize(-0.2, 1), 0, 1e-9);

        // ---- Saltos ----
        near("jump +1 cuantizado", g.jump(2.3, 1, true), 3.0, 1e-9);
        near("jump +1 sin cuantizar", g.jump(2.3, 1, false), 2.8, 1e-9);
        near("jump -4 cuantizado", g.jump(4.0, -4, true), 2.0, 1e-9);
        near("jump al final recorta", g.jump(59.9, 16, true), 60.0, 1e-9);
        near("jump al principio recorta", g.jump(0.1, -16, true), 0.0, 1e-9);

        // ---- Fase del primer beat distinta de cero ----
        BeatGrid late = BeatGrid.of(120, 1.3, 60);
        near("fase normalizada", late.firstBeat, 0.3, 1e-9);
        near("beat 0 en 0,3", late.secAtBeat(0), 0.3, 1e-9);
        near("beatAt 1,3", late.beatAt(1.3), 2, 1e-9);
        near("phaseAt 1,3", late.phaseAt(1.3), 0, 1e-9);

        // ---- BPM invalidos ----
        check("bpm 0", BeatGrid.of(0, 0, 60) == null, null);
        check("bpm negativo", BeatGrid.of(-120, 0, 60) == null, null);
        check("bpm NaN", BeatGrid.of(Double.NaN, 0, 60) == null, null);

        // ---- fromBeats: aguanta jitter y un beat perdido ----
        double[] detected = new double[200];
        int k = 0;
        for (int i = 0; i < 200; i++) {
            if (i == 50) continue; // beat perdido
            double jitter = ((i % 3) - 1) * 0.006; // +-6 ms
            detected[k++] = 1.3 + i * 0.5 + jitter;
        }
        double[] trimmed = new double[k];
        System.arraycopy(detected, 0, trimmed, 0, k);
        BeatGrid fit = BeatGrid.fromBeats(120, trimmed, 100);
        check("fromBeats valido", fit != null && fit.valid(), null);
        near("fromBeats fase", fit.firstBeat, 0.3, 0.02);
        near("fromBeats 34 beats", fit.beatAt(1.3 + 32 * 0.5), 34, 0.05);

        // Sin beats: rejilla desde cero, util para la cache.
        BeatGrid zero = BeatGrid.fromBeats(120, null, 60);
        check("fromBeats sin beats", zero != null && zero.firstBeat == 0, null);

        // ---- Downbeat desplazado ----
        BeatGrid shifted = g.withDownbeatShift(1);
        check("downbeat 1: 0,5 s abre compas", shifted.barAt(0.5) == 0,
                "" + shifted.barAt(0.5));
        check("downbeat 1: 0 s esta antes", shifted.barAt(0) == -1,
                "" + shifted.barAt(0));
        near("downbeat 1: barStart 0", shifted.barStart(0), 0.5, 1e-9);

        // ---- Duracion desconocida no recorta ----
        BeatGrid open = BeatGrid.of(100, 0, 0);
        near("sin duracion no recorta", open.jump(1e6, 16, false), 1e6 + 16 * 0.6, 1e-6);

        System.out.println("BeatGridTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
