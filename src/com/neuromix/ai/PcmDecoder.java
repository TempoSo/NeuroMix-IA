package com.neuromix.ai;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.util.Log;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Decodifica una pista a PCM estéreo de 16 bits en la caché, para que el motor
 * pueda mezclarla muestra a muestra.
 *
 * Usa solo API pública de Android (MediaExtractor + MediaCodec), la misma que
 * usa djay en su MediaFileDecoder. No copia nada suyo: el archivo resultante es
 * PCM crudo generado aquí, con una cabecera propia de 20 bytes (NMX1).
 *
 * La decodificación entera se hace antes de sonar. Es el precio de la fase 1:
 * djay arranca al instante porque decodifica en streaming hacia el motor. La
 * ventaja es que luego no hay ni una lectura de codec en el hilo de audio.
 */
final class PcmDecoder {

    private static final String TAG = "NeuroMix";
    interface Progress {
        void onProgress(int percent);
    }

    static final class Meta {
        int rate;
        int channels;
        long frames;

        double durationSec() {
            return rate <= 0 ? 0 : (double) frames / rate;
        }
    }

    private PcmDecoder() {
    }

    static File dir(Context ctx) {
        File d = new File(ctx.getCacheDir(), "pcm");
        if (!d.exists() && !d.mkdirs()) {
            Log.w(TAG, "no se pudo crear la cache de PCM");
        }
        return d;
    }

    /** Archivo de caché estable para una URI (el mismo tema siempre el mismo). */
    static File fileFor(Context ctx, Uri uri) {
        // pcm2-: las cachés de la 1.3 y anteriores pueden estar a 48 kHz (el
        // motor no remuestreaba) y sonarían lentas. Con el prefijo nuevo se
        // ignoran y se vuelven a decodificar.
        String name = "pcm2-" + sha1(uri.toString()) + ".pcm";
        return new File(dir(ctx), name);
    }

    private static String sha1(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] raw = md.digest(text.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : raw) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode());
        }
    }

    /** Lee la cabecera. Devuelve null si el archivo no sirve. */
    static Meta readMeta(File f) {
        if (f == null || !f.exists() || f.length() < PcmFormat.HEADER) return null;
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(f, "r");
            if (raf.readInt() != PcmFormat.MAGIC) return null;
            Meta m = new Meta();
            m.rate = raf.readInt();
            m.channels = raf.readInt();
            m.frames = raf.readLong();
            if (m.rate < 8000 || m.rate > 192000) return null;
            if (m.channels < 1 || m.channels > 8) return null;
            if (m.frames <= 0) return null;
            if (f.length() != PcmFormat.HEADER + m.frames * PcmFormat.BYTES_PER_FRAME) return null;
            return m;
        } catch (IOException e) {
            return null;
        } finally {
            close(raf);
        }
    }

    /** Pistas que se están decodificando ahora mismo, por ruta de caché. */
    private static final Object DECODING = new Object();
    private static final java.util.Set<String> BUSY = new java.util.HashSet<>();

    /**
     * Decodifica la URI a {@code out}. Devuelve true si hay audio.
     * Si el archivo ya existe y está completo, no hace nada y devuelve true.
     * Dos llamadas para la misma pista no se pisan: la segunda espera a la
     * primera, porque el calentado de la cola puede coincidir con un deck.
     */
    static boolean decode(Context ctx, Uri uri, File out, Progress progress,
                          boolean[] cancel) {
        if (readMeta(out) != null) {
            if (progress != null) progress.onProgress(100);
            return true;
        }
        String key = out.getAbsolutePath();
        synchronized (DECODING) {
            while (BUSY.contains(key)) {
                try {
                    DECODING.wait(100);
                } catch (InterruptedException e) {
                    return false;
                }
            }
            if (readMeta(out) != null) {
                if (progress != null) progress.onProgress(100);
                return true;
            }
            BUSY.add(key);
        }
        try {
            return decodeNow(ctx, uri, out, progress, cancel);
        } finally {
            synchronized (DECODING) {
                BUSY.remove(key);
                DECODING.notifyAll();
            }
        }
    }

    /**
     * Deja la pista en la caché de PCM para que el deck arranque al instante.
     * Llamar desde un hilo de fondo; si ya estaba, vuelve enseguida.
     */
    static void warm(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return;
        File out = fileFor(ctx, uri);
        if (readMeta(out) != null) return;
        decode(ctx, uri, out, null, null);
    }

    private static boolean decodeNow(Context ctx, Uri uri, File out, Progress progress,
                                     boolean[] cancel) {
        if (cancel != null && cancel[0]) return false;

        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        DataOutputStream data = null;
        try {
            extractor.setDataSource(ctx, uri, null);
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    format = f;
                    break;
                }
            }
            if (track < 0 || format == null) return false;
            long durationUs = format.containsKey(MediaFormat.KEY_DURATION)
                    ? format.getLong(MediaFormat.KEY_DURATION) : 0;
            extractor.selectTrack(track);

            String mime = format.getString(MediaFormat.KEY_MIME);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            File parent = out.getParentFile();
            if (parent != null) parent.mkdirs();
            File tmp = new File(out.getAbsolutePath() + ".part");
            data = new DataOutputStream(new BufferedOutputStream(
                    new FileOutputStream(tmp), 1 << 16));
            // Cabecera provisional; se reescribe al terminar.
            data.writeInt(PcmFormat.MAGIC);
            data.writeInt(0);
            data.writeInt(0);
            data.writeLong(0);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            int rate = 44100;
            int channels = 2;
            int encoding = 2; // AudioFormat.ENCODING_PCM_16BIT
            long frames = 0;
            int lastPercent = -1;
            // El motor solo reproduce a 44,1 kHz: si la pista viene a otra
            // frecuencia hay que remuestrear al vuelo (ver Resample).
            Resample resample = null;

            while (!outputDone) {
                if (cancel != null && cancel[0]) {
                    data.close();
                    tmp.delete();
                    return false;
                }
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        int size = in == null ? -1 : extractor.readSampleData(in, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                            if (progress != null && durationUs > 0) {
                                int pct = (int) Math.min(99,
                                        extractor.getSampleTime() * 100 / durationUs);
                                if (pct != lastPercent) {
                                    lastPercent = pct;
                                    progress.onProgress(pct);
                                }
                            }
                        }
                    }
                }

                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    }
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    }
                    if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        encoding = of.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    }
                    // Se crea con el primer bloque de salida, no aqui: si el
                    // decodificador no anuncia el formato, el primer bloque ya
                    // trae la frecuencia buena y no se cuela un 44,1 por defecto.
                    resample = null;
                } else if (outIndex >= 0) {
                    if (info.size > 0) {
                        ByteBuffer buf = codec.getOutputBuffer(outIndex);
                        if (buf != null) {
                            buf.position(info.offset);
                            buf.limit(info.offset + info.size);
                            if (resample == null) {
                                resample = new Resample(rate);
                                if (!resample.bypass()) {
                                    Log.d(TAG, "pista a " + rate + " Hz: se remuestrea a "
                                            + Resample.OUT_RATE + " Hz");
                                }
                            }
                            if (!resample.bypass()) {
                                short[] stereo = toStereo(buf, channels, encoding);
                                if (stereo != null) {
                                    frames += resample.push(stereo, stereo.length / 2, data);
                                }
                            } else {
                                frames += writeStereo(buf, channels, encoding, data);
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }

            if (resample != null && !resample.bypass()) {
                frames += resample.finish(data);
            }
            data.flush();
            data.close();
            data = null;

            if (frames <= 0) {
                tmp.delete();
                return false;
            }

            RandomAccessFile raf = new RandomAccessFile(tmp, "rw");
            try {
                raf.seek(0);
                raf.writeInt(PcmFormat.MAGIC);
                // La caché siempre queda a 44,1 kHz: es la frecuencia del motor.
                raf.writeInt(Resample.OUT_RATE);
                raf.writeInt(channels);
                raf.writeLong(frames);
            } finally {
                close(raf);
            }

            if (out.exists()) out.delete();
            if (!tmp.renameTo(out)) {
                tmp.delete();
                return false;
            }
            if (progress != null) progress.onProgress(100);
            trimCache(ctx);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "no se pudo decodificar: " + e);
            return false;
        } finally {
            closeQuietly(data);
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Exception ignored) {
                }
                try {
                    codec.release();
                } catch (Exception ignored) {
                }
            }
            try {
                extractor.release();
            } catch (Exception ignored) {
            }
        }
    }

    /** Escribe el búfer del decodificador como PCM estéreo intercalado (LE). */
    private static long writeStereo(ByteBuffer buf, int channels, int encoding,
                                    DataOutputStream out) throws IOException {
        short[] stereo = toStereo(buf, channels, encoding);
        if (stereo == null) return 0;
        int frames = stereo.length / 2;
        byte[] bytes = new byte[frames * 4];
        int o = 0;
        for (int f = 0; f < frames; f++) {
            short l = stereo[f * 2];
            short r = stereo[f * 2 + 1];
            bytes[o++] = (byte) (l & 0xFF);
            bytes[o++] = (byte) ((l >> 8) & 0xFF);
            bytes[o++] = (byte) (r & 0xFF);
            bytes[o++] = (byte) ((r >> 8) & 0xFF);
        }
        out.write(bytes);
        return frames;
    }

    /**
     * Pasa el búfer del decodificador a estéreo intercalado de 16 bits.
     * Devuelve null si no hay ni una muestra.
     */
    private static short[] toStereo(ByteBuffer buf, int channels, int encoding) {
        final boolean isFloat = encoding == 4; // AudioFormat.ENCODING_PCM_FLOAT
        int bytesPerSample = isFloat ? 4 : 2;
        int ch = Math.max(1, channels);
        int frameBytes = bytesPerSample * ch;
        int frames = buf.remaining() / frameBytes;
        if (frames <= 0) return null;
        buf.order(ByteOrder.nativeOrder());

        short[] out = new short[frames * 2];
        int o = 0;
        if (isFloat) {
            java.nio.FloatBuffer fb = buf.asFloatBuffer();
            for (int f = 0; f < frames; f++) {
                int base = f * ch;
                float l = fb.get(base);
                float r = ch > 1 ? fb.get(base + 1) : l;
                out[o++] = toShort(l);
                out[o++] = toShort(r);
            }
        } else {
            ShortBuffer sb = buf.asShortBuffer();
            for (int f = 0; f < frames; f++) {
                int base = f * ch;
                short l = sb.get(base);
                short r = ch > 1 ? sb.get(base + 1) : l;
                out[o++] = l;
                out[o++] = r;
            }
        }
        return out;
    }

    private static short toShort(float v) {
        if (v > 1f) v = 1f;
        if (v < -1f) v = -1f;
        return (short) Math.round(v * 32767f);
    }

    /** Deja como mucho 6 pistas en caché y borra las más antiguas. */
    static void trimCache(Context ctx) {
        File[] files = dir(ctx).listFiles();
        if (files == null) return;
        List<File> list = new ArrayList<File>(Arrays.asList(files));
        // Los .part a medias también se limpian.
        for (File f : list) {
            if (f.getName().endsWith(".part")) f.delete();
        }
        list.clear();
        for (File f : dir(ctx).listFiles()) {
            if (f.isFile() && f.getName().endsWith(".pcm")) list.add(f);
        }
        if (list.size() <= 6) return;
        java.util.Collections.sort(list, new Comparator<File>() {
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (int i = 6; i < list.size(); i++) list.get(i).delete();
    }

    private static void close(RandomAccessFile raf) {
        if (raf != null) {
            try {
                raf.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static void closeQuietly(DataOutputStream out) {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
            }
        }
    }
}
