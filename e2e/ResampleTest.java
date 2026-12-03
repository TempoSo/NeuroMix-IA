package com.neuromix.ai;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Pruebas del remuestreador a 44,1 kHz, en JVM pura.
 *
 * Lo importante que se comprueba aqui es el fallo que tenia la 1.3: una pista a
 * 48 kHz se reproducia a 44,1 kHz tal cual y sonaba un 8,8 % mas lenta. Ahora
 * la duracion tiene que salir igual, el tono tiene que mantenerse y lo que
 * quede por encima de la Nyquist de salida tiene que caer, no plegarse dentro
 * de la banda audible.
 */
public final class ResampleTest {

    private static final double TWO_PI = 2 * Math.PI;
    private static int passed;
    private static final List<String> failures = new ArrayList<String>();

    public static void main(String[] args) throws Exception {
        check("44100 se copia sin tocar", bypassIsExact(), null);

        duration(48000, 3.0, 0.003);
        duration(96000, 3.0, 0.003);
        duration(32000, 3.0, 0.003);
        duration(22050, 3.0, 0.003);

        // Nivel: 0.5 de amplitud son -9,03 dBFS de RMS a cualquier frecuencia
        // que pase el filtro.
        level("48k 1 kHz", 48000, 1000.0, -9.03, 0.15);
        level("48k 10 kHz", 48000, 10000.0, -9.03, 0.25);
        level("48k 18 kHz", 48000, 18000.0, -9.03, 0.60);
        level("96k 15 kHz", 96000, 15000.0, -9.03, 0.40);
        level("32k 12 kHz", 32000, 12000.0, -9.03, 0.40);

        // Antialias: por encima de 22,05 kHz no debe quedar nada audible.
        reject("48k 23,5 kHz", 48000, 23500.0, -60.0);
        reject("48k 23,9 kHz", 48000, 23900.0, -55.0);
        reject("96k 30 kHz", 96000, 30000.0, -60.0);

        // Continua y canales independientes.
        dcGain();
        stereoIndependent();
        boundedBuffer();

        System.out.println("ResampleTest: " + passed + " casos OK, "
                + failures.size() + " fallos");
        for (String f : failures) System.out.println("  FALLO " + f);
        if (!failures.isEmpty()) System.exit(1);
    }

    private static void check(String name, boolean ok, String detail) {
        if (ok) passed++;
        else failures.add(name + (detail == null ? "" : " -> " + detail));
    }

    private static void near(String name, double got, double want, double eps) {
        check(name, Math.abs(got - want) <= eps, "esperado " + want + " obtenido " + got);
    }

    private static short[] tone(int rate, double hz, double seconds) {
        int n = (int) Math.round(rate * seconds);
        short[] out = new short[n * 2];
        for (int i = 0; i < n; i++) {
            short s = (short) Math.round(0.5 * 32767 * Math.sin(TWO_PI * hz * i / rate));
            out[i * 2] = s;
            out[i * 2 + 1] = s;
        }
        return out;
    }

    private static short[] run(int inRate, short[] in, int[] framesOut) throws Exception {
        Resample rs = new Resample(inRate);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bo);
        int block = 4096;
        for (int i = 0; i < in.length / 2; i += block) {
            int k = Math.min(block, in.length / 2 - i);
            short[] part = new short[k * 2];
            System.arraycopy(in, i * 2, part, 0, k * 2);
            rs.push(part, k, out);
        }
        rs.finish(out);
        out.flush();
        byte[] raw = bo.toByteArray();
        short[] y = new short[raw.length / 2];
        int o = 0;
        for (int i = 0; i + 1 < raw.length; i += 2) {
            y[o++] = (short) ((raw[i] & 0xFF) | (raw[i + 1] << 8));
        }
        framesOut[0] = raw.length / 4;
        return y;
    }

    private static boolean bypassIsExact() throws Exception {
        short[] in = new short[20000];
        for (int i = 0; i < in.length; i++) in[i] = (short) ((i * 7919) % 60000 - 30000);
        int[] frames = new int[1];
        short[] out = run(44100, in, frames);
        if (out.length != in.length) return false;
        for (int i = 0; i < in.length; i++) if (out[i] != in[i]) return false;
        return true;
    }

    /** Corta el arranque y la cola, donde la ventana aun no esta llena. */
    private static int[] body(int frames) {
        int from = Math.min(8192, frames / 4);
        int to = frames - from;
        return new int[]{from, to};
    }

    private static void duration(int rate, double seconds, double toleranceSec) throws Exception {
        int[] frames = new int[1];
        run(rate, tone(rate, 1000, seconds), frames);
        double got = frames[0] / (double) Resample.OUT_RATE;
        near("duracion " + rate + " Hz", got, seconds, toleranceSec);
    }

    private static double rmsDb(short[] y, int rate) {
        int[] b = body(y.length / 2);
        double sum = 0;
        for (int i = b[0]; i < b[1]; i++) {
            double v = y[i * 2] / 32768.0;
            sum += v * v;
        }
        return 20 * Math.log10(Math.sqrt(sum / Math.max(1, b[1] - b[0])) + 1e-12);
    }

    private static void level(String name, int rate, double hz, double wantDb, double eps)
            throws Exception {
        int[] frames = new int[1];
        short[] y = run(rate, tone(rate, hz, 2.0), frames);
        near(name + " nivel", rmsDb(y, rate), wantDb, eps);
    }

    private static void reject(String name, int rate, double hz, double belowDb) throws Exception {
        int[] frames = new int[1];
        short[] y = run(rate, tone(rate, hz, 2.0), frames);
        double got = rmsDb(y, rate);
        check(name + " rechazado", got < belowDb, "quedo en " + got + " dBFS");
    }

    private static void dcGain() throws Exception {
        short[] in = new short[48000 * 2];
        for (int i = 0; i < in.length; i++) in[i] = 16384;
        int[] frames = new int[1];
        short[] y = run(48000, in, frames);
        int[] b = body(frames[0]);
        double sum = 0;
        for (int i = b[0]; i < b[1]; i++) sum += y[i * 2];
        double mean = sum / Math.max(1, b[1] - b[0]) / 32768.0;
        near("continua a 48 kHz", mean, 0.5, 0.002);
    }

    private static void stereoIndependent() throws Exception {
        int n = 48000 * 2;
        short[] in = new short[n * 2];
        for (int i = 0; i < n; i++) {
            in[i * 2] = (short) Math.round(0.5 * 32767 * Math.sin(TWO_PI * 1000 * i / 48000.0));
            in[i * 2 + 1] = 0;
        }
        int[] frames = new int[1];
        short[] y = run(48000, in, frames);
        int[] b = body(frames[0]);
        double sl = 0, sr = 0;
        for (int i = b[0]; i < b[1]; i++) {
            double l = y[i * 2] / 32768.0;
            double r = y[i * 2 + 1] / 32768.0;
            sl += l * l;
            sr += r * r;
        }
        double dl = 10 * Math.log10(sl / Math.max(1, b[1] - b[0]) + 1e-24);
        double dr = 10 * Math.log10(sr / Math.max(1, b[1] - b[0]) + 1e-24);
        check("izquierda suena", dl > -13, "nivel " + dl);
        check("derecha queda en silencio", dr < -80, "nivel " + dr);
    }

    /**
     * Una pista larga a 48 kHz no puede acumularse en memoria: el bufer tiene
     * que quedarse en miles de muestras aunque se le entregue todo de golpe.
     * Sin esto, un WAV de 3 minutos se comia la pista entera y reventaba con
     * OutOfMemoryError (visto en el movil con nmx-test.wav).
     */
    private static void boundedBuffer() throws Exception {
        short[] in = tone(48000, 440, 20.0);
        Resample rs = new Resample(48000);
        DataOutputStream out = new DataOutputStream(new java.io.OutputStream() {
            @Override
            public void write(int b) {
            }

            @Override
            public void write(byte[] b, int off, int len) {
            }
        });
        rs.push(in, in.length / 2, out);
        rs.finish(out);
        java.lang.reflect.Field f = Resample.class.getDeclaredField("buf");
        f.setAccessible(true);
        int floats = ((float[]) f.get(rs)).length;
        check("bufer acotado con pista larga a 48 kHz", floats < (1 << 20),
                floats + " floats");
    }
}
