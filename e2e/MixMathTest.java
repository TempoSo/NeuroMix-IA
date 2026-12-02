package com.neuromix.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas de la mezcla en JVM pura: curvas del crossfader y saturación.
 * No sustituyen a escucharlo en el móvil; comprueban la matemática.
 */
public final class MixMathTest {

    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static void near(String name, double got, double want, double eps) {
        check(name, Math.abs(got - want) <= eps, "esperado " + want + " obtenido " + got);
    }

    public static void main(String[] args) {
        // Curva de energía constante: los dos a 0.707 en el centro.
        near("energia A centro", MixMath.crossGain(0, true, 0.5f), 0.7071, 0.001);
        near("energia B centro", MixMath.crossGain(0, false, 0.5f), 0.7071, 0.001);
        near("energia A izquierda", MixMath.crossGain(0, true, 0f), 1.0, 0.0001);
        near("energia B derecha", MixMath.crossGain(0, false, 1f), 1.0, 0.0001);
        check("energia suma cuadrada",
                Math.abs(Math.pow(MixMath.crossGain(0, true, 0.3f), 2)
                        + Math.pow(MixMath.crossGain(0, false, 0.3f), 2) - 1.0) < 0.001,
                null);

        // Lineal y corte.
        near("lineal A", MixMath.crossGain(1, true, 0.25f), 0.75, 0.0001);
        near("lineal B", MixMath.crossGain(1, false, 0.25f), 0.25, 0.0001);
        near("corte A izq", MixMath.crossGain(2, true, 0.2f), 1.0, 0.0001);
        near("corte A der", MixMath.crossGain(2, true, 0.8f), 0.0, 0.0001);
        near("corte B der", MixMath.crossGain(2, false, 0.8f), 1.0, 0.0001);

        // Posiciones fuera de rango se recortan.
        near("posicion negativa", MixMath.crossGain(1, false, -2f), 0.0, 0.0001);
        near("posicion alta", MixMath.crossGain(1, false, 9f), 1.0, 0.0001);

        // Saturación: transparente hasta 0.85 y exacta en 1.
        near("clip transparente", MixMath.softClip(0.5f), 0.5, 0.0001);
        near("clip unidad", MixMath.softClip(1f), 1.0, 0.0001);
        near("clip negativo", MixMath.softClip(-1f), -1.0, 0.0001);
        check("clip no pasa de 1", MixMath.softClip(8f) <= 1.0f, null);
        check("clip no baja de -1", MixMath.softClip(-8f) >= -1.0f, null);
        check("clip simetrico",
                Math.abs(MixMath.softClip(1.4f) + MixMath.softClip(-1.4f)) < 1e-6, null);

        // Monótona: nunca baja al subir la entrada.
        float prev = -2f;
        boolean monotonic = true;
        for (float x = -2f; x <= 2f; x += 0.01f) {
            float y = MixMath.softClip(x);
            if (y < prev - 1e-6) monotonic = false;
            prev = y;
        }
        check("clip monotonico", monotonic, null);

        // PCM: 0 -> 0, 1 -> 32767, -1 -> -32767.
        check("pcm cero", MixMath.toPcm(0f) == 0, "got " + MixMath.toPcm(0f));
        check("pcm unidad", MixMath.toPcm(1f) == 32767, "got " + MixMath.toPcm(1f));
        check("pcm negativo", MixMath.toPcm(-1f) == -32767, "got " + MixMath.toPcm(-1f));
        check("pcm satura arriba", MixMath.toPcm(50f) == 32767, null);
        check("pcm satura abajo", MixMath.toPcm(-50f) == -32767, null);

        System.out.println("MixMathTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
