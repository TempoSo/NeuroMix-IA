package com.neuromix.ai;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Pruebas del time-stretch propio (WSOLA) en JVM pura.
 *
 * Lo importante que se mide aqui es el tono: con key lock activo el tempo
 * cambia la duracion, pero la frecuencia de la senal tiene que quedarse igual.
 * Sin key lock, el remuestreo lineal si sube el tono, y eso tambien se
 * comprueba para que las dos ramas queden fijadas.
 *
 * Es una verificacion de aritmetica, no de oido: los artefactos finos de la
 * voz solo se juzgan en el movil.
 */
public final class TimeStretchTest {

    private static final int RATE = 44100;
    private static final int BLOCK = 512;
    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("  FALLO " + name + (detail == null ? "" : " -> " + detail));
        }
    }

    private static void near(String name, double got, double want, double tol) {
        check(name, Math.abs(got - want) <= tol,
                "esperado " + want + " +-" + tol + " obtenido " + got);
    }

    /** PCM estereo de un seno: misma onda en los dos canales. */
    private static File sine(File dir, String name, double hz, double amp, int frames)
            throws Exception {
        File f = new File(dir, name);
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        out.writeInt(0x4E4D5831); // NMX1
        out.writeInt(RATE);
        out.writeInt(2);
        out.writeLong(frames);
        for (int i = 0; i < frames; i++) {
            short v = (short) Math.round(Math.sin(2.0 * Math.PI * hz * i / RATE) * amp * 32767.0);
            out.writeByte(v & 0xFF);
            out.writeByte((v >> 8) & 0xFF);
            out.writeByte(v & 0xFF);
            out.writeByte((v >> 8) & 0xFF);
        }
        out.close();
        return f;
    }

    /** Renderiza {@code frames} de salida en bloques, sin mezcla previa. */
    private static float[] render(PcmTrack t, int frames, double step) {
        float[] all = new float[frames * 2];
        float[] block = new float[BLOCK * 2];
        int done = 0;
        t.setGainImmediate(1f);
        while (done < frames) {
            java.util.Arrays.fill(block, 0f);
            boolean more = t.render(block, BLOCK, step, 1f);
            int n = Math.min(BLOCK, frames - done);
            System.arraycopy(block, 0, all, done * 2, n * 2);
            done += n;
            if (!more) break;
        }
        return all;
    }

    /** Frecuencia por cruces por cero del canal izquierdo entre dos frames. */
    private static double freq(float[] buf, int from, int to) {
        int crossings = 0;
        for (int i = from + 1; i < to; i++) {
            float a = buf[(i - 1) * 2];
            float b = buf[i * 2];
            if ((a < 0f && b >= 0f) || (a >= 0f && b < 0f)) crossings++;
        }
        double sec = (to - from) / (double) RATE;
        return crossings / (2.0 * sec);
    }

    private static double rms(float[] buf, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            double v = buf[i * 2];
            sum += v * v;
        }
        return Math.sqrt(sum / Math.max(1, (to - from)));
    }

    private static double maxJump(float[] buf, int from, int to) {
        double max = 0;
        for (int i = from + 1; i < to; i++) {
            double d = Math.abs(buf[i * 2] - buf[(i - 1) * 2]);
            if (d > max) max = d;
        }
        return max;
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(System.getProperty("java.io.tmpdir"), "nmx-wsola-" + System.nanoTime());
        if (!dir.mkdirs()) throw new IllegalStateException("sin directorio temporal");
        final double tone = 440.0;
        // 3 s de fuente: sobra para medir 1 s de salida a 1.5x.
        File file = sine(dir, "seno.pcm", tone, 0.5, RATE * 3);

        // ------------------------------------------- sin key lock: sube el tono
        PcmTrack p1 = PcmTrack.open(file);
        check("abre el PCM", p1 != null, null);
        if (p1 == null) return;
        p1.setKeyLock(false);
        float[] fast = render(p1, RATE, 1.5);
        near("sin key lock a 1.5x sube el tono", freq(fast, 2048, RATE - 1), tone * 1.5, 15);
        near("sin key lock la posicion avanza 1.5x", p1.positionMs(), 1500, 60);

        // ---------------------------------------------- con key lock: mismo tono
        PcmTrack p2 = PcmTrack.open(file);
        p2.setKeyLock(true);
        float[] held = render(p2, RATE, 1.5);
        double f2 = freq(held, 2048, RATE - 1);
        near("key lock a 1.5x mantiene el tono", f2, tone, tone * 0.06);
        near("key lock la posicion avanza igual", p2.positionMs(), 1500, 80);
        // La ventana Hann y el solape no deben dejar huecos ni picos.
        near("key lock conserva la energia", rms(held, 2048, RATE - 1), 0.5 / Math.sqrt(2), 0.06);
        // Un seno de 440 Hz avanza como mucho asi entre muestras: si hay un
        // salto mayor, la union de ventanas se oye como un clic.
        check("key lock sin saltos bruscos", maxJump(held, 2048, RATE - 1) < 0.12,
                "salto " + maxJump(held, 2048, RATE - 1));

        // ------------------------------------------ key lock frenando (0.75x)
        PcmTrack p3 = PcmTrack.open(file);
        p3.setKeyLock(true);
        float[] slow = render(p3, RATE, 0.75);
        near("key lock a 0.75x mantiene el tono", freq(slow, 2048, RATE - 1), tone, tone * 0.06);
        near("key lock a 0.75x alarga", p3.positionMs(), 750, 80);

        // ------------------------------- tempo exacto: no se toca ni una muestra
        PcmTrack p4 = PcmTrack.open(file);
        p4.setKeyLock(true);
        float[] flat = render(p4, 4096, 1.0);
        double maxDiff = 0;
        // La primera ventana entra con Hann desde cero (fade de 35 ms); desde
        // el segundo hop la reconstruccion a tempo 1.0 tiene que ser exacta.
        int fade = Wsola.WINDOW;
        for (int i = fade; i < 4096; i++) {
            double want = Math.sin(2.0 * Math.PI * tone * i / RATE) * 0.5;
            maxDiff = Math.max(maxDiff, Math.abs(flat[i * 2] - want));
        }
        check("a 1.0x no cambia nada", maxDiff < 1e-4, "diferencia " + maxDiff);
        check("a 1.0x pasa por el estirado sin tocarlo", p4.stretchedLast(), null);

        // ------------------------------------------------ barrido de tempos
        double[] steps = {0.6, 0.8, 1.25, 1.75};
        for (double s : steps) {
            PcmTrack p = PcmTrack.open(file);
            p.setKeyLock(true);
            float[] out = render(p, RATE / 2, s);
            double f = freq(out, 2048, RATE / 2 - 1);
            near("barrido " + s + "x mantiene el tono", f, tone, tone * 0.07);
            check("barrido " + s + "x usa el estirado", p.stretchedLast(), null);
            near("barrido " + s + "x avanza el reloj", p.positionMs(), 500 * s, 80);
        }

        // ------------------------------------- cambio de tempo en caliente
        PcmTrack p7 = PcmTrack.open(file);
        p7.setKeyLock(true);
        float[] warp = new float[RATE * 2];
        float[] b = new float[BLOCK * 2];
        int at = 0;
        double[] seq = {1.0, 1.3, 0.7, 1.0, 1.4, 0.85};
        for (double s : seq) {
            for (int k = 0; k < 6; k++) {
                java.util.Arrays.fill(b, 0f);
                boolean more = p7.render(b, BLOCK, s, 1f);
                System.arraycopy(b, 0, warp, at * 2, BLOCK * 2);
                at += BLOCK;
                if (!more) break;
            }
        }
        check("cambio de tempo no genera NaN",
                !Float.isNaN(warp[0]) && !Float.isNaN(warp[(at - 1) * 2]), null);
        near("tras el vaiven el tono sigue", freq(warp, 2048, at - 1), tone, tone * 0.10);
        check("tras el vaiven no hay saltos", maxJump(warp, 2048, at - 1) < 0.2,
                "salto " + maxJump(warp, 2048, at - 1));

        // ------------------------------------------------------- fin de pista
        PcmTrack p5 = PcmTrack.open(file);
        p5.setKeyLock(true);
        p5.seekMs(2800); // quedan 200 ms
        float[] tail = new float[BLOCK * 2];
        int blocks = 0;
        boolean more = true;
        while (more && blocks < 200) {
            java.util.Arrays.fill(tail, 0f);
            more = p5.render(tail, BLOCK, 1.25, 1f);
            blocks++;
        }
        check("key lock termina la pista", !more, "bloques " + blocks);
        check("key lock termina en un numero razonable de bloques", blocks < 40, "bloques " + blocks);
        check("key lock marca el final", p5.atEnd(), null);

        // ----------------------------------- step fuera de rango: no revienta
        PcmTrack p6 = PcmTrack.open(file);
        p6.setKeyLock(true);
        float[] wild = render(p6, BLOCK * 4, 3.0);
        check("step 3.0 no produce NaN",
                !Float.isNaN(wild[0]) && !Float.isNaN(wild[BLOCK * 8 - 1]), null);

        // ------------------------------------------------ el archivo se cierra
        // ------------------------------------------------- coste del estirado
        PcmTrack p8 = PcmTrack.open(file);
        p8.setKeyLock(true);
        float[] perf = new float[BLOCK * 2];
        long t0 = System.nanoTime();
        int nBlocks = 0;
        long totalFrames = 0;
        while (nBlocks < 200) {
            java.util.Arrays.fill(perf, 0f);
            if (!p8.render(perf, BLOCK, 1.05, 1f)) {
                p8.seekMs(0);
                p8.setGainImmediate(1f);
            }
            nBlocks++;
            totalFrames += BLOCK;
        }
        long spentMs = (System.nanoTime() - t0) / 1000000L;
        double audioMs = totalFrames * 1000.0 / RATE;
        check("el estirado va sobrado de CPU", spentMs < audioMs * 0.35,
                spentMs + " ms para " + (int) audioMs + " ms de audio");
        System.out.println("  coste: " + spentMs + " ms por " + (int) audioMs
                + " ms de audio (" + Math.round(spentMs * 100.0 / audioMs) + " % de un nucleo)");

        File[] left = dir.listFiles();
        if (left != null) for (File f : left) f.delete();
        dir.delete();

        System.out.println("TimeStretchTest: " + passed + " casos OK, " + failed + " fallos");
        if (failed > 0) System.exit(1);
    }
}
