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

        // Mono real: media de L y R en los dos canales.
        float[] st = {0.6f, 0.2f, -0.4f, 0.8f, 0.3f, -0.3f};
        MixMath.toMono(st, 3);
        near("mono frame 0 L", st[0], 0.4, 1e-5);
        near("mono frame 0 R", st[1], 0.4, 1e-5);
        near("mono frame 1 L", st[2], 0.2, 1e-5);
        near("mono frame 1 R", st[3], 0.2, 1e-5);
        near("mono lado opuesto", st[4], 0.0, 1e-5);
        near("mono no toca de mas", st[5], 0.0, 1e-5);

        // Limitador: una senal a 2.0 no sale por encima de 0.98.
        MixMath.Limiter lim = new MixMath.Limiter(44100);
        float[] loud = new float[2048];
        for (int i = 0; i < loud.length; i++) loud[i] = (i % 2 == 0) ? 1.6f : 2.0f;
        float peak = lim.process(loud, 1024);
        near("limitador pico detectado", peak, 2.0, 1e-4);
        float outPeak = 0f;
        for (int i = 0; i < 2048; i++) outPeak = Math.max(outPeak, Math.abs(loud[i]));
        check("limitador no pasa del umbral", outPeak <= MixMath.Limiter.THRESHOLD + 1e-4,
                "pico=" + outPeak);
        check("limitador reduce de verdad", lim.reductionDb() < -3f,
                "gr=" + lim.reductionDb());
        check("limitador recorta la ganancia", lim.gain() < 0.6f,
                "gain=" + lim.gain());

        // Debajo del umbral no toca nada.
        MixMath.Limiter quiet = new MixMath.Limiter(44100);
        float[] soft = {0.5f, -0.4f, 0.2f, -0.1f};
        quiet.process(soft, 2);
        near("limitador quieto L0", soft[0], 0.5, 1e-6);
        near("limitador quieto R0", soft[1], -0.4, 1e-6);
        check("limitador sin reduccion", quiet.reductionDb() == 0f,
                "gr=" + quiet.reductionDb());

        // Tras 0,5 s de silencio vuelve cerca de 1 (no se queda enterrado).
        float[] silence = new float[44100 * 2];
        for (int k = 0; k < 4; k++) lim.process(silence, 22050);
        check("limitador se recupera", lim.gain() > 0.9f, "gain=" + lim.gain());

        System.out.println("MixMathTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }
}
