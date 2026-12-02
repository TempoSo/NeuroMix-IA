package com.neuromix.ai;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Convierte un .nmx de cualquier frecuencia a 44,1 kHz, igual que hace
 * {@link PcmDecoder} al decodificar. Sirve para probar la cadena completa
 * fuera del movil: .nmx de origen -> remuestreo -> RealMusicProbe.
 *
 * Uso: java -cp build\realcls com.neuromix.ai.NmxResample entrada.nmx salida.nmx
 */
public final class NmxResample {

    private static final int BLOCK = 4096;

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("uso: NmxResample entrada.nmx salida.nmx");
            return;
        }
        File in = new File(args[0]);
        File out = new File(args[1]);
        RandomAccessFile raf = new RandomAccessFile(in, "r");
        int magic = raf.readInt();
        int rate = raf.readInt();
        int channels = raf.readInt();
        long frames = raf.readLong();
        if (magic != PcmFormat.MAGIC) throw new IllegalArgumentException("no es NMX1");
        if (raf.length() != PcmFormat.HEADER + frames * 4L) {
            throw new IllegalArgumentException("tamano que no cuadra");
        }

        File tmp = new File(out.getPath() + ".tmp");
        // Cabecera provisional y luego los datos detras: si se escribiera al
        // final encima del fichero, se comeria las primeras muestras.
        RandomAccessFile w = new RandomAccessFile(tmp, "rw");
        w.setLength(0);
        w.writeInt(PcmFormat.MAGIC);
        w.writeInt(Resample.OUT_RATE);
        w.writeInt(channels);
        w.writeLong(0);
        w.close();

        DataOutputStream data = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(tmp, true), 1 << 16));
        Resample rs = new Resample(rate);
        long written = 0;
        byte[] bytes = new byte[BLOCK * 4];
        short[] block = new short[BLOCK * 2];
        for (long done = 0; done < frames; ) {
            int n = (int) Math.min(BLOCK, frames - done);
            raf.readFully(bytes, 0, n * 4);
            ByteBuffer.wrap(bytes, 0, n * 4).order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer().get(block, 0, n * 2);
            if (rs.bypass()) {
                for (int i = 0; i < n * 2; i++) data.writeShort(block[i]);
                written += n;
            } else {
                written += rs.push(block, n, data);
            }
            done += n;
        }
        if (!rs.bypass()) written += rs.finish(data);
        raf.close();
        data.flush();
        data.close();

        w = new RandomAccessFile(tmp, "rw");
        w.seek(12);
        w.writeLong(written);
        w.close();
        if (out.exists() && !out.delete()) throw new IllegalStateException("no se puede borrar");
        if (!tmp.renameTo(out)) throw new IllegalStateException("no se puede renombrar");
        System.out.println(rate + " Hz x " + frames + " -> " + Resample.OUT_RATE
                + " Hz x " + written + " frames");
    }
}
