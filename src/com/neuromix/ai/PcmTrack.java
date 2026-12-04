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
    /** Cadena de efectos propia (fase 3): EQ, filtro y reverb. */
    private final DeckFx fx;
    /** Posición fraccionaria en frames de la fuente. */
    private double pos;
    private float gain;
    /** Key lock: el tempo cambia de duración, no de tono. */
    private volatile boolean keyLock = true;
    /** Pide al hilo de audio que resincronice el WSOLA por un seek o un cambio. */
    private volatile boolean stretchDirty = true;
    /** Pide limpiar el estado de los filtros (seek o pista nueva). */
    private volatile boolean fxDirty = true;
    /** Estado del hilo de audio: si la última llamada pasó por WSOLA. */
    private boolean stretching;
    /** Tempo realmente aplicado, acercándose al pedido sin saltos. */
    private double appliedStep = 1.0;
    private float[] rawBuf;
    /** Bucle activo, en frames de la fuente. -1 = sin bucle. */
    private volatile double loopStartFrame = -1;
    private volatile double loopEndFrame = -1;

    private PcmTrack(int rate, long frames, ShortBuffer pcm) {
        this.rate = rate;
        this.frames = frames;
        this.pcm = pcm;
        this.wsola = new Wsola(pcm, frames);
        this.fx = new DeckFx(rate);
    }

    /** Cadena de efectos del deck: EQ, filtro y reverb. */
    DeckFx fx() {
        return fx;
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
        fxDirty = true;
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
     * La cadena de efectos (EQ, filtro, reverb) se aplica a las muestras antes
     * de la ganancia, así que el fader del deck también baja la cola del
     * reverb, igual que en un mezclador de verdad.
     *
     * Devuelve false cuando la pista se ha terminado dentro del bloque.
     */
    /**
     * Activa un bucle entre dos segundos de la fuente. Si el playhead está
     * fuera, el siguiente bloque entra por el inicio. Con {@code endSec <=
     * startSec} se quita el bucle.
     */
    void setLoopSec(double startSec, double endSec) {
        if (!(endSec > startSec)) {
            clearLoop();
            return;
        }
        double a = Math.max(0, startSec) * rate;
        double b = Math.min((double) frames - 1, endSec * rate);
        if (b <= a + 1) {
            clearLoop();
            return;
        }
        loopStartFrame = a;
        loopEndFrame = b;
    }

    void clearLoop() {
        loopStartFrame = -1;
        loopEndFrame = -1;
    }

    boolean hasLoop() {
        return loopStartFrame >= 0 && loopEndFrame > loopStartFrame;
    }

    double loopStartSec() {
        return loopStartFrame < 0 ? -1 : loopStartFrame / rate;
    }

    double loopEndSec() {
        return loopEndFrame < 0 ? -1 : loopEndFrame / rate;
    }

    /** Salta al inicio del bucle conservando el estado de audio limpio. */
    private void jumpToLoopStart() {
        double start = loopStartFrame;
        if (!(start >= 0)) return;
        pos = start;
        wsola.seek(Math.round(start));
        stretchDirty = true;
        fxDirty = true;
    }

    boolean render(float[] mix, int count, double step, float targetGain) {
        if (rawBuf == null || rawBuf.length < count * 2) {
            rawBuf = new float[count * 2];
        }
        if (fxDirty) {
            fxDirty = false;
            fx.reset();
        }
        boolean stretch = keyLock && step >= Wsola.MIN_STEP && step <= Wsola.MAX_STEP;
        int total = 0;
        while (total < count) {
            if (hasLoop() && pos >= loopEndFrame - 1e-6) {
                jumpToLoopStart();
            }
            int chunk = count - total;
            if (hasLoop() && step > 0) {
                // Frames de salida que quedan hasta el final del bucle.
                double toEnd = (loopEndFrame - pos) / step;
                if (toEnd < chunk) chunk = Math.max(1, (int) Math.floor(toEnd));
            }
            int n;
            if (stretch) {
                n = renderStretch(rawBuf, total, chunk, step);
            } else {
                stretching = false;
                n = renderPlain(rawBuf, total, chunk, step);
            }
            total += n;
            if (n < chunk) break; // fin de la pista
        }
        if (total > 0) fx.process(rawBuf, total);
        applyGain(mix, rawBuf, total, count, targetGain);
        return total >= count;
    }

    /** Remuestreo lineal: rápido, exacto a tempo 1.0 y cambia el tono. */
    private int renderPlain(float[] out, int offset, int count, double step) {
        double p = pos;
        int n = 0;
        for (int i = 0; i < count; i++) {
            int f = (int) p;
            if (f + 1 >= frames) break;
            float frac = (float) (p - f);
            int base = f * 2;
            int dst = (offset + i) * 2;
            // Normaliza a -1..1 al vuelo: el motor mezcla en coma flotante.
            out[dst] = (pcm.get(base) * (1f - frac) + pcm.get(base + 2) * frac) * (1f / 32768f);
            out[dst + 1] = (pcm.get(base + 1) * (1f - frac) + pcm.get(base + 3) * frac) * (1f / 32768f);
            p += step;
            n++;
        }
        pos = p;
        if (n < count) pos = frames - 1;
        return n;
    }

    /** WSOLA: misma duración por frame, tono constante. */
    private int renderStretch(float[] out, int offset, int count, double step) {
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
        int n = wsola.render(out, offset, count, appliedStep);
        pos = wsola.position();
        if (n < count) {
            pos = frames - 1;
        }
        return n;
    }

    /**
     * Rampa de ganancia y suma al búfer de mezcla. Se recorre solo lo escrito:
     * cuando la pista acaba a mitad de bloque, el resto del búfer no existe.
     */
    private void applyGain(float[] mix, float[] raw, int n, int count, float targetGain) {
        float g = gain;
        float dg = (targetGain - g) / Math.max(1, count);
        for (int i = 0; i < n; i++) {
            g += dg;
            mix[i * 2] += raw[i * 2] * g;
            mix[i * 2 + 1] += raw[i * 2 + 1] * g;
        }
        gain = g;
    }

    /** Deja el estado listo para volver a sonar desde el principio. */
    void rewind() {
        pos = 0;
        gain = 0f;
        stretchDirty = true;
        fxDirty = true;
    }

    void setGainImmediate(float value) {
        gain = value;
    }
}
