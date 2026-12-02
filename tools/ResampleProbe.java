package com.neuromix.ai;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Comprueba el remuestreador fuera del movil: tono puro a varias frecuencias de
 * entrada, se pasa por {@link Resample} y se mide lo que sale.
 *
 * El nivel se mide en RMS y no en pico: cerca de la Nyquist de salida un tono
 * de 20 kHz cae entre muestras y el pico muestreado no es el de la senal.
 *
 * Uso: java -cp build\realcls com.neuromix.ai.ResampleProbe
 */
public final class ResampleProbe {

    private static final int BLOCK = 4096;

    public static void main(String[] args) throws Exception {
        check(96000, 1000.0, 3.0);
        check(48000, 1000.0, 3.0);
        check(32000, 1000.0, 3.0);
        check(22050, 1000.0, 3.0);
        check(48000, 18000.0, 2.0);   // banda alta: debe pasar casi entera
        check(48000, 20000.0, 2.0);   // borde de la transicion
        check(48000, 23500.0, 2.0);   // por encima: debe caer, no plegarse
        check(96000, 30000.0, 2.0);   // idem con entrada de 96 kHz
        check(44100, 1000.0, 2.0);    // sin remuestreo
    }

    private static void check(int inRate, double tone, double seconds) throws Exception {
        int n = (int) (inRate * seconds);
        short[] in = new short[n * 2];
        for (int i = 0; i < n; i++) {
            double v = 0.5 * Math.sin(2 * Math.PI * tone * i / inRate);
            short s = (short) Math.round(v * 32767);
            in[i * 2] = s;
            in[i * 2 + 1] = s;
        }

        Resample rs = new Resample(inRate);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bo);
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i += BLOCK) {
            int k = Math.min(BLOCK, n - i);
            short[] part = new short[k * 2];
            System.arraycopy(in, i * 2, part, 0, k * 2);
            rs.push(part, k, out);
        }
        rs.finish(out);
        out.flush();
        long ms = (System.nanoTime() - t0) / 1000000L;

        byte[] raw = bo.toByteArray();
        int frames = raw.length / 4;
        short[] y = new short[frames * 2];
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < frames * 2; i++) y[i] = bb.getShort();

        // Se salta el arranque (la ventana necesita llenarse) y el final.
        int from = 8192, to = frames - 8192;
        double sum = 0;
        for (int i = from; i < to; i++) {
            double v = y[i * 2] / 32768.0;
            sum += v * v;
        }
        double rms = to > from ? Math.sqrt(sum / (to - from)) : 0;
        double freq = zeroCross(y, from, to);
        System.out.printf("%6d Hz -> %d Hz  tono %7.0f Hz  medido %8.1f Hz  "
                        + "rms %6.1f dBFS  dur %5.2f -> %5.2f s  %4d ms%n",
                inRate, Resample.OUT_RATE, tone, freq,
                20 * Math.log10(rms + 1e-12),
                seconds, frames / (double) Resample.OUT_RATE, ms);
    }

    /** Frecuencia por cruces por cero, util para tonos limpios. */
    private static double zeroCross(short[] y, int from, int to) {
        int first = -1, last = -1, count = 0;
        for (int i = from; i < to - 1; i++) {
            if (y[i * 2] <= 0 && y[(i + 1) * 2] > 0) {
                if (first < 0) {
                    first = i;
                } else {
                    count++;
                }
                last = i;
            }
        }
        if (count <= 0 || last <= first) return 0;
        return count * Resample.OUT_RATE / (double) (last - first);
    }
}
