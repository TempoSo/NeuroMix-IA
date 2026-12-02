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
    private final Wsola wsola;
    /** Posición fraccionaria en frames de la fuente. */
    private double pos;
    private float gain;
    /** Key lock: el tempo cambia de duración, no de tono. */
    private volatile boolean keyLock = true;
    /** Pide al hilo de audio que resincronice el WSOLA por un seek o un cambio. */
    private volatile boolean stretchDirty = true;
    /** Estado del hilo de audio: si la última llamada pasó por WSOLA. */
    private boolean stretching;
    /** Tempo realmente aplicado, acercándose al pedido sin saltos. */
    private double appliedStep = 1.0;
    private float[] stretchBuf;

    private PcmTrack(int rate, long frames, ShortBuffer pcm) {
        this.rate = rate;
        this.frames = frames;
        this.pcm = pcm;
        this.wsola = new Wsola(pcm, frames);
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
        stretchDirty = true;
    }

    boolean atEnd() {
        return pos >= frames - 1;
    }

    /**
     * Activa o desactiva el key lock del motor. Se puede llamar desde el hilo
     * principal: solo toca banderas y el hilo de audio hace el resto.
     */
    void setKeyLock(boolean on) {
        if (keyLock == on) return;
        keyLock = on;
        stretchDirty = true;
    }

    boolean isKeyLock() {
        return keyLock;
    }

    /** Solo para las pruebas: true si la última llamada de audio pasó por WSOLA. */
    boolean stretchedLast() {
        return stretching;
    }

    /**
     * Suma {@code count} frames a {@code mix} (estéreo intercalado) aplicando
     * la ganancia con una rampa para no chasquear. {@code step} son frames de
     * la fuente por frame de salida: 1.0 es velocidad normal.
     *
     * Con key lock y un tempo distinto de 1.0, la duración cambia pero el tono
     * no: se estira con {@link Wsola}. Sin key lock (o a tempo normal) es un
     * remuestreo lineal, que sube el tono con la velocidad.
     *
     * Devuelve false cuando la pista se ha terminado dentro del bloque.
     */
    boolean render(float[] mix, int count, double step, float targetGain) {
        // Con key lock, el WSOLA manda incluso a 1.0: si se saltara a la rama
        // lineal al volver al tempo original, el estado se reiniciaria y la
        // union dejaria el fade-in de la ventana (un escalon audible).
        boolean stretch = keyLock && step >= Wsola.MIN_STEP && step <= Wsola.MAX_STEP;
        if (stretch) return renderStretch(mix, count, step, targetGain);
        stretching = false;
        return renderPlain(mix, count, step, targetGain);
    }

    /** Remuestreo lineal: rápido, exacto a tempo 1.0 y cambia el tono. */
    private boolean renderPlain(float[] mix, int count, double step, float targetGain) {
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

    /** WSOLA: misma duración por frame, tono constante. */
    private boolean renderStretch(float[] mix, int count, double step, float targetGain) {
        if (!stretching || stretchDirty) {
            wsola.seek(Math.round(pos));
            // Arranque limpio (play o seek): el tempo entra tal cual.
            appliedStep = step;
            stretchDirty = false;
            stretching = true;
        } else {
            // Sin rampa: el WSOLA realinea la fase en cada ventana y el hueco
            // entre hops no se nota. Suavizar el tempo (lo que se hizo para el
            // clic de BUG-12) era lo que se oia como goma elastica al mover el
            // fader rapido.
            appliedStep = step;
        }
        if (stretchBuf == null || stretchBuf.length < count * 2) {
            stretchBuf = new float[count * 2];
        }
        int n = wsola.render(stretchBuf, count, appliedStep);
        float g = gain;
        float dg = (targetGain - g) / Math.max(1, count);
        for (int i = 0; i < n; i++) {
            g += dg;
            mix[i * 2] += stretchBuf[i * 2] * g;
            mix[i * 2 + 1] += stretchBuf[i * 2 + 1] * g;
        }
        gain = g;
        pos = wsola.position();
        if (n < count) {
            pos = frames - 1;
            return false;
        }
        return true;
    }

    /** Deja el estado listo para volver a sonar desde el principio. */
    void rewind() {
        pos = 0;
        gain = 0f;
        stretchDirty = true;
    }

    void setGainImmediate(float value) {
        gain = value;
    }
}
