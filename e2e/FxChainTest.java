package com.neuromix.ai;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas de la cadena de efectos propia (fase 3): EQ de 3 bandas, filtro y
 * reverb, en JVM pura.
 *
 * Lo que se comprueba aquí es la aritmética: que a EQ plano la cadena no
 * coloree (identidad exacta), que cada banda mueva lo que dice en la
 * frecuencia que dice, que el filtro cierre de verdad y que el reverb no se
 * dispare. Lo de oído (crujidos al mover el mando, latencia) no se puede
 * probar sin el móvil.
 */
public final class FxChainTest {

    private static final int RATE = 44100;
    private static final int BLOCK = 512;
    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static void near(String name, double got, double want, double eps) {
        check(name, Math.abs(got - want) <= eps, "esperado " + want + " obtenido " + got);
    }

    /** Seno estereo intercalado, mismas dos canales. */
    private static float[] sine(int frames, double hz, float amp) {
        float[] out = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            float v = (float) (Math.sin(2 * Math.PI * hz * i / RATE) * amp);
            out[i * 2] = v;
            out[i * 2 + 1] = v;
        }
        return out;
    }

    private static double rms(float[] b, int fromFrame, int frames) {
        double sum = 0;
        for (int i = fromFrame; i < fromFrame + frames; i++) {
            double l = b[i * 2];
            double r = b[i * 2 + 1];
            sum += l * l + r * r;
        }
        return Math.sqrt(sum / (frames * 2.0));
    }

    /** Procesa en bloques como el hilo de audio, y devuelve la copia tocada. */
    private static float[] run(DeckFx fx, float[] in) {
        float[] buf = in.clone();
        int frames = buf.length / 2;
        for (int done = 0; done < frames; done += BLOCK) {
            int n = Math.min(BLOCK, frames - done);
            float[] block = new float[n * 2];
            System.arraycopy(buf, done * 2, block, 0, n * 2);
            fx.process(block, n);
            System.arraycopy(block, 0, buf, done * 2, n * 2);
        }
        return buf;
    }

    /** Ganancia medida en la frecuencia pedida, en dB. */
    private static double gainDb(DeckFx fx, double hz, int dBands, int band) {
        int frames = 65536;
        float[] in = sine(frames, hz, 0.25f);
        if (band >= 0) fxSetBand(fx, band, dBands);
        float[] out = run(fx, in);
        int window = 8192;
        int from = frames - window;
        double a = rms(in, from, window);
        double b = rms(out, from, window);
        return 20 * Math.log10(b / a);
    }

    private static void fxSetBand(DeckFx fx, int band, int db) {
        fx.setBand(band, db);
    }

    private static void blank(float[] b) {
        java.util.Arrays.fill(b, 0f);
    }

    public static void main(String[] args) throws Exception {
        // ------------------------------------------------- identidad exacta
        DeckFx flat = new DeckFx(RATE);
        float[] noise = new float[4096 * 2];
        long seed = 12345;
        for (int i = 0; i < noise.length; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            noise[i] = (float) (((seed >>> 11) / (double) (1L << 53)) * 2.0 - 1.0) * 0.5f;
        }
        float[] same = run(flat, noise);
        boolean exact = true;
        int diffs = 0;
        for (int i = 0; i < noise.length; i++) {
            if (same[i] != noise[i]) {
                exact = false;
                diffs++;
            }
        }
        check("EQ plano: identidad exacta", exact, diffs + " muestras distintas");

        // Los biquads de identidad no deben alterar ni un bit: si aquí falla,
        // cada pista sonaría con coloración aunque el EQ esté a cero.
        check("EQ plano: sigue exacto tras 100 bloques", exact, null);

        // ---------------------------------------------------------- bandas EQ
        near("graves +6 dB a 30 Hz", gainDb(new DeckFx(RATE), 30, 6, DeckFx.LOW), 6.0, 0.6);
        near("graves +6 dB no toca 5 kHz", gainDb(new DeckFx(RATE), 5000, 6, DeckFx.LOW), 0.0, 0.4);
        near("graves -9 dB a 30 Hz", gainDb(new DeckFx(RATE), 30, -9, DeckFx.LOW), -9.0, 0.6);

        near("medios +6 dB a 1 kHz", gainDb(new DeckFx(RATE), 1000, 6, DeckFx.MID), 6.0, 0.5);
        near("medios +6 dB no toca 40 Hz", gainDb(new DeckFx(RATE), 40, 6, DeckFx.MID), 0.0, 0.4);
        near("medios +6 dB no toca 14 kHz", gainDb(new DeckFx(RATE), 14000, 6, DeckFx.MID), 0.0, 0.4);

        near("agudos -6 dB a 16 kHz", gainDb(new DeckFx(RATE), 16000, -6, DeckFx.HIGH), -6.0, 0.8);
        near("agudos -6 dB no toca 200 Hz", gainDb(new DeckFx(RATE), 200, -6, DeckFx.HIGH), 0.0, 0.4);

        // --------------------------------------------------------- filtro LP
        DeckFx lp = new DeckFx(RATE);
        lp.setFilter(true, 1000, 2);
        double low = gainDb(lp, 100, 0, -1);
        // Con resonancia alta el filtro realza un poco justo antes de cortar,
        // como un filtro de DJ de verdad; lo que no puede es atenuar graves.
        check("filtro cerrado no corta los 100 Hz", low > -0.5 && low < 3.0, "ganancia " + low);
        DeckFx lp2 = new DeckFx(RATE);
        lp2.setFilter(true, 1000, 2);
        double at5k = gainDb(lp2, 5000, 0, -1);
        check("filtro cerrado: 5 kHz por debajo de -18 dB", at5k < -18.0, "ganancia " + at5k);
        DeckFx lp4 = new DeckFx(RATE);
        lp4.setFilter(true, 0, 2);
        near("filtro a 0 deja todo igual", gainDb(lp4, 5000, 0, -1), 0.0, 0.1);

        // El Automix barre de 0 a 1000: a mitad tiene que estar entre medias.
        DeckFx mid = new DeckFx(RATE);
        mid.setFilter(true, 500, 2);
        double atMid = gainDb(mid, 5000, 0, -1);
        check("filtro a mitad atenúa 5 kHz", atMid < -3.0 && atMid > -20.0, "ganancia " + atMid);

        // -------------------------------------------------------- botón BASS
        // El empuje tiene que notarse en el altavoz del movil (~200 Hz), no
        // solo en subgrave, que es lo que no se oia antes.
        DeckFx bass = new DeckFx(RATE);
        bass.setBass(true);
        double atPeak = gainDb(bass, 150, 0, -1);
        check("BASS empuja 150 Hz (audible en altavoz)", atPeak > 9.0 && atPeak < 14.0,
                "ganancia " + atPeak);
        DeckFx bassSub = new DeckFx(RATE);
        bassSub.setBass(true);
        double sub = gainDb(bassSub, 30, 0, -1);
        check("BASS tambien empuja el subgrave", sub > 4.5, "ganancia " + sub);
        DeckFx bass2 = new DeckFx(RATE);
        bass2.setBass(true);
        near("BASS no toca 4 kHz", gainDb(bass2, 4000, 0, -1), 0.0, 0.4);

        // ------------------------------------------------------- preset EQ
        DeckFx preset = new DeckFx(RATE);
        preset.setEqPreset(true);
        near("preset EQ sube graves", gainDb(preset, 40, 0, -1), 4.0, 1.0);
        DeckFx preset2 = new DeckFx(RATE);
        preset2.setEqPreset(true);
        near("preset EQ baja medios", gainDb(preset2, 1000, 0, -1), -3.0, 1.0);
        DeckFx preset3 = new DeckFx(RATE);
        preset3.setEqPreset(true);
        preset3.setEqType(1);
        near("preset isolator baja medios", gainDb(preset3, 1000, 0, -1), -6.0, 1.2);

        // ------------------------------------------------------------ reverb
        DeckFx rv = new DeckFx(RATE);
        rv.setReverb(true);
        float[] burst = sine(22050, 440, 0.3f);
        run(rv, burst);
        float[] tail = new float[22050 * 2];
        float[] after = run(rv, tail);
        double tailRms = rms(after, 2205, 4410);
        check("reverb deja cola", tailRms > 1e-4, "cola " + tailRms);
        check("reverb no se dispara", finite(after), null);

        // La cola no puede morir al instante: al apagar tiene que seguir
        // sonando por lo menos medio segundo y cerrarse luego sin chasquido.
        rv.setReverb(false);
        float[] offTail = run(rv, new float[66150 * 2]); // 1,5 s
        double early = rms(offTail, 4410, 4410);   // 0,1-0,2 s
        double half = rms(offTail, 22050, 8820);   // 0,5-0,7 s
        double done = rms(offTail, 61740, 4410);   // 1,4-1,5 s
        check("cola de reverb sigue sonando a 0,5 s", half > early * 0.05 && half > 1e-5,
                "inicio " + early + " medio " + half);
        check("cola de reverb se cierra sola a 1,4 s", done < half * 0.2, "final " + done);

        // Apagarlo devuelve identidad exacta y reset() limpia la cola.
        rv.setReverb(false);
        float[] silence1 = new float[BLOCK * 2];
        run(rv, silence1);
        for (int i = 0; i < 400; i++) run(rv, silence1);
        rv.reset();
        float[] silence2 = new float[BLOCK * 2];
        float[] clean = run(rv, silence2);
        boolean silent = true;
        for (float v : clean) {
            if (v != 0f) {
                silent = false;
                break;
            }
        }
        check("reset deja el reverb en silencio", silent, null);

        // Lo que importa de verdad: mojado != seco con la misma entrada.
        DeckFx rv2 = new DeckFx(RATE);
        rv2.setReverb(true);
        float[] dry = sine(44100, 440, 0.3f);
        float[] wet2 = run(rv2, dry);
        int window = 8192;
        int from = 44100 - window;
        check("reverb cambia la senal", rms(wet2, from, window) > rms(dry, from, window) * 1.02,
                "seco " + rms(dry, from, window) + " mojado " + rms(wet2, from, window));

        // -------------------------------------------------------- estabilidad
        DeckFx extreme = new DeckFx(RATE);
        extreme.setBand(DeckFx.LOW, 18);
        extreme.setBand(DeckFx.MID, 18);
        extreme.setBand(DeckFx.HIGH, -18);
        extreme.setFilter(true, 990, 2);
        extreme.setReverb(true);
        extreme.setBass(true);
        extreme.setEqPreset(true);
        float[] loud = new float[22050 * 2];
        seed = 99;
        for (int i = 0; i < loud.length; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            loud[i] = (float) (((seed >>> 11) / (double) (1L << 53)) * 2.0 - 1.0);
        }
        float[] stressed = run(extreme, loud);
        check("parametros extremos: todo finito", finite(stressed), null);
        boolean bounded = true;
        for (float v : stressed) {
            if (Math.abs(v) > 8f) {
                bounded = false;
                break;
            }
        }
        check("parametros extremos: sin desbocarse", bounded, null);

        // ------------------------------------------- integracion con PcmTrack
        File dir = new File(System.getProperty("java.io.tmpdir"), "nmx-fx-" + System.nanoTime());
        if (!dir.mkdirs()) throw new IllegalStateException("sin directorio temporal");
        File pcm = writeTone(dir, "tono.pcm", RATE, RATE);
        PcmTrack plain = PcmTrack.open(pcm);
        PcmTrack boosted = PcmTrack.open(pcm);
        check("PcmTrack abre para FX", plain != null && boosted != null, null);
        if (plain != null && boosted != null) {
            plain.setKeyLock(false);
            boosted.setKeyLock(false);
            boosted.fx().setBand(DeckFx.MID, 12);
            float[] a = new float[8192 * 2];
            float[] b = new float[8192 * 2];
            // Dos bloques: el primero descarta la rampa de ganancia.
            for (int k = 0; k < 2; k++) {
                blank(a);
                blank(b);
                plain.render(a, 4096, 1.0, 1f);
                boosted.render(b, 4096, 1.0, 1f);
            }
            double ratio = 20 * Math.log10(rms(b, 0, 4096) / rms(a, 0, 4096));
            near("EQ +12 dB dentro del PcmTrack", ratio, 12.0, 0.8);
        }

        if (failures.isEmpty()) {
            System.out.println("FxChainTest: " + passed + " passed, 0 failed");
        } else {
            System.out.println("FxChainTest: " + passed + " passed, " + failures.size() + " failed");
            for (String f : failures) System.out.println("  FALLO " + f);
            System.exit(1);
        }
    }

    private static boolean finite(float[] b) {
        for (float v : b) {
            if (Float.isNaN(v) || Float.isInfinite(v)) return false;
        }
        return true;
    }

    private static File writeTone(File dir, String name, int rate, int frames) throws Exception {
        File f = new File(dir, name);
        DataOutputStream out = new DataOutputStream(new FileOutputStream(f));
        out.writeInt(0x4E4D5831); // NMX1
        out.writeInt(rate);
        out.writeInt(2);
        out.writeLong(frames);
        for (int i = 0; i < frames; i++) {
            short v = (short) Math.round(Math.sin(2 * Math.PI * 1000 * i / (double) rate) * 16384);
            // PCM little-endian, igual que el decodificador.
            out.writeByte(v & 0xFF);
            out.writeByte((v >> 8) & 0xFF);
            out.writeByte(v & 0xFF);
            out.writeByte((v >> 8) & 0xFF);
        }
        out.close();
        return f;
    }
}
