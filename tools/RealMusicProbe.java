package com.neuromix.ai;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Pasa una pista real por el motor de audio fuera del movil y vuelca lo que
 * sale, para medirlo despues con tools/audio_compare.py.
 *
 * Entrada: un .nmx (el formato intermedio del proyecto, ver PcmFormat).
 * Uso: java -cp <clases> com.neuromix.ai.RealMusicProbe build/real/song.nmx build/real/out
 *
 * Escribe <out>-<etiqueta>.f32 (float32 LE estereo intercalado) y el coste de
 * cada pasada. No forma parte de la suite: es una herramienta de medida.
 */
public final class RealMusicProbe {

    private static final int BLOCK = 1024;
    private static final int MAX_SECONDS = 60;

    public static void main(String[] args) throws Exception {
        File in = new File(args[0]);
        String prefix = args[1];
        new File(prefix).getParentFile().mkdirs();

        // Sin lista: las pasadas de referencia. Con lista: "0.8,1.25,1.25k"
        // donde la k final desactiva el key lock (para validar medidas).
        String[] tokens = args.length > 2
                ? args[2].split(",")
                : new String[] {"1.0", "0.8", "0.75", "1.2", "1.25", "1.25k"};
        for (String tok : tokens) {
            boolean keyLock = !tok.endsWith("k");
            double step = Double.parseDouble(keyLock ? tok : tok.substring(0, tok.length() - 1));
            String tag = String.format(java.util.Locale.ROOT, "%.2f", step)
                    + (keyLock ? "" : "-keyoff");
            run(in, prefix, tag, step, keyLock);
        }
    }

    private static void run(File in, String prefix, String tag, double step, boolean keyLock)
            throws Exception {
        PcmTrack track = PcmTrack.open(in);
        track.setKeyLock(keyLock);
        track.setGainImmediate(1f);

        File out = new File(prefix + "-" + tag + ".f32");
        DataOutputStream os = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(out), 1 << 20));
        ByteBuffer bb = ByteBuffer.allocate(BLOCK * 8).order(ByteOrder.LITTLE_ENDIAN);
        float[] mix = new float[BLOCK * 2];

        long limit = 44100L * MAX_SECONDS;
        long written = 0;
        long t0 = System.nanoTime();
        while (written < limit) {
            Arrays.fill(mix, 0f);
            boolean more = track.render(mix, BLOCK, step, 1f);
            for (int i = 0; i < BLOCK * 2; i++) bb.putFloat(mix[i]);
            os.write(bb.array());
            bb.clear();
            written += BLOCK;
            if (!more) break;
        }
        os.close();
        double ms = (System.nanoTime() - t0) / 1e6;
        double audioMs = written * 1000.0 / 44100.0;
        System.out.printf("%-12s %6.1f s de audio en %7.0f ms (%.1f%% de un nucleo)%n",
                tag, audioMs / 1000.0, ms, 100.0 * ms / audioMs);
    }
}
