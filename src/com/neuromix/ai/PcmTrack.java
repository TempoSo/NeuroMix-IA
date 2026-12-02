package com.neuromix.ai;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.ShortBuffer;
import java.nio.channels.FileChannel;

/**
 * Acceso aleatorio al PCM ya decodificado, con remuestreo lineal al vuelo.
 *
 * El archivo se mapea en memoria: leer una muestra es un acceso a un array,
 * sin llamadas al sistema en el hilo de audio. Android libera el mapeo cuando
 * el búfer se recolecta, así que basta con soltar la referencia.
 */
final class PcmTrack {

    final int rate;
    final long frames;

    private final ShortBuffer pcm;
    /** Posición fraccionaria en frames de la fuente. */
    private double pos;
    private float gain;

    private PcmTrack(int rate, long frames, ShortBuffer pcm) {
        this.rate = rate;
        this.frames = frames;
        this.pcm = pcm;
    }

    /** Devuelve null si el archivo no se puede mapear. */
    static PcmTrack open(File file) {
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(file, "r");
            long size = raf.length();
            if (size < PcmFormat.HEADER) return null;
            if (raf.readInt() != PcmFormat.MAGIC) return null;
            int rate = raf.readInt();
            int channels = raf.readInt();
            long frames = raf.readLong();
            if (rate < 8000 || rate > 192000) return null;
            if (channels < 1 || channels > 8) return null;
            if (frames <= 0) return null;
            // Siempre estéreo intercalado: dos shorts por frame.
            if (size != PcmFormat.HEADER + frames * 4L) return null;
            FileChannel ch = raf.getChannel();
            MappedByteBuffer map = ch.map(FileChannel.MapMode.READ_ONLY, 0, size);
            map.position(PcmFormat.HEADER);
            ShortBuffer shorts = map.slice().order(ByteOrder.nativeOrder()).asShortBuffer();
            // Se cierra el descriptor: en Linux el mapeo sigue vivo.
            raf.close();
            raf = null;
            return new PcmTrack(rate, frames, shorts);
        } catch (Exception e) {
            if (raf != null) {
                try {
                    raf.close();
                } catch (Exception ignored) {
                }
            }
            return null;
        }
    }

    double durationSec() {
        return rate <= 0 ? 0 : (double) frames / rate;
    }

    int positionMs() {
        return (int) Math.max(0, Math.min((long) (frames * 1000.0 / rate),
                (long) (pos * 1000.0 / rate)));
    }

    void seekMs(int ms) {
        if (ms < 0) ms = 0;
        double frame = ms * (double) rate / 1000.0;
        if (frame > frames - 2) frame = Math.max(0, frames - 2);
        pos = frame;
    }

    boolean atEnd() {
        return pos >= frames - 1;
    }

    /**
     * Suma {@code count} frames a {@code mix} (estéreo intercalado) aplicando
     * la ganancia con una rampa para no chasquear. {@code step} son frames de
     * la fuente por frame de salida: 1.0 es velocidad normal.
     *
     * Devuelve false cuando la pista se ha terminado dentro del bloque.
     */
    boolean render(float[] mix, int count, double step, float targetGain) {
        float g = gain;
        float dg = (targetGain - g) / Math.max(1, count);
        double p = pos;
        boolean finished = false;
        for (int i = 0; i < count; i++) {
            int f = (int) p;
            if (f + 1 >= frames) {
                finished = true;
                break;
            }
            float frac = (float) (p - f);
            int base = f * 2;
            // Normaliza a -1..1 al vuelo: el motor mezcla en coma flotante.
            float l = (pcm.get(base) * (1f - frac) + pcm.get(base + 2) * frac) * (1f / 32768f);
            float r = (pcm.get(base + 1) * (1f - frac) + pcm.get(base + 3) * frac) * (1f / 32768f);
            g += dg;
            mix[i * 2] += l * g;
            mix[i * 2 + 1] += r * g;
            p += step;
        }
        gain = g;
        pos = p;
        if (finished) pos = frames - 1;
        return !finished;
    }

    /** Deja el estado listo para volver a sonar desde el principio. */
    void rewind() {
        pos = 0;
        gain = 0f;
    }

    void setGainImmediate(float value) {
        gain = value;
    }
}
