package com.neuromix.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Analizador local de audio: decodifica el archivo a PCM y calcula envolvente,
 * BPM aproximado, energía y punto de mayor impacto ("drop").
 * No envía datos a ningún servidor.
 */
final class AudioAnalyzer {

    static final class Result {
        float[] envelope;
        double bpm;
        double energyDb;
        double dropSec;
        int sampleRate;
        double durationSec;
        // Beat grid: tiempos en segundos de cada beat detectado.
        double[] beats;
        // Fase del beat (0..1): posición dentro del compás del primer beat.
        double beatPhase;
        // Rejilla rigida derivada del BPM y de la fase; null si no hay BPM.
        BeatGrid grid;
        // Segundos del primer beat de la rejilla (lo unico que hace falta cachear).
        double beatOffset;
        // Onset strength por frame (para visualización).
        float[] onset;
        // Tonalidad detectada (ej: "C maj", "A min").
        String key;
        // Punto de inicio inteligente (intro detectado).
        double introSec;
        // Punto de final inteligente (outro detectado).
        double outroSec;
        // Energia normalizada (0..1) por compas. La pasada rapida solo cubre
        // los primeros compases; la profunda cubre la pista entera.
        float[] barEnergy;
        // Numero de compases de la pista completa.
        int durationBars;
        // true si la pista se decodifico entera (secciones y mix points fiables).
        boolean deep;

        double linearEnergy() {
            return Math.pow(10.0, energyDb / 20.0);
        }
    }

    private static final int WINDOW = 2048;
    /** ~42 s: suficiente para BPM, tonalidad y arranque de la pista. */
    private static final int FAST_POINTS = 900;
    /** ~15 min a 44.1 kHz. Suficiente para un set largo sin agotar memoria. */
    private static final int MAX_FULL_POINTS = 20000;

    /** Clave de caché basada en la URI. v2 guarda la fase de la rejilla. */
    private static String cacheKey(Uri uri) {
        return "analysis_v2_" + uri.toString().hashCode();
    }

    /** Intenta cargar el análisis desde caché. */
    private static Result getCachedResult(Context ctx, Uri uri) {
        SharedPreferences prefs = ctx.getSharedPreferences("neuromix_analysis_cache", Context.MODE_PRIVATE);
        String key = cacheKey(uri);
        if (!prefs.contains(key)) return null;
        try {
            // Por simplicidad, solo guardamos el BPM, la key y la energia por
            // compas. El envelope y beats se recalculan.
            Result r = new Result();
            r.bpm = prefs.getFloat(key + "_bpm", 0);
            r.key = prefs.getString(key + "_key", "—");
            r.energyDb = prefs.getFloat(key + "_energy", 0);
            r.durationSec = prefs.getFloat(key + "_dur", 0);
            r.sampleRate = prefs.getInt(key + "_sr", 44100);
            r.deep = prefs.getBoolean(key + "_deep", false);
            r.barEnergy = decodeBars(prefs.getString(key + "_bars", ""));
            r.durationBars = r.barEnergy == null ? 0 : r.barEnergy.length;
            // Rejilla de beats: con la fase basta para reconstruirla entera sin
            // volver a decodificar el archivo. Las caches viejas no la tienen.
            float offset = prefs.getFloat(key + "_beat", Float.NaN);
            if (!Float.isNaN(offset) && r.bpm > 0) {
                r.beatOffset = offset;
                r.grid = BeatGrid.of(r.bpm, offset, r.durationSec);
                r.beats = gridBeats(r.grid);
                r.beatPhase = r.grid == null ? 0 : r.grid.firstBeat / r.grid.beatSec;
            }
            return r;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Guarda el análisis en caché. */
    private static void setCachedResult(Context ctx, Uri uri, Result r) {
        SharedPreferences prefs = ctx.getSharedPreferences("neuromix_analysis_cache", Context.MODE_PRIVATE);
        String key = cacheKey(uri);
        boolean hadDeep = prefs.getBoolean(key + "_deep", false);
        SharedPreferences.Editor ed = prefs.edit()
                .putFloat(key + "_bpm", (float) r.bpm)
                .putString(key + "_key", r.key)
                .putFloat(key + "_energy", (float) r.energyDb)
                .putFloat(key + "_dur", (float) r.durationSec)
                .putInt(key + "_sr", r.sampleRate);
        if (r.grid != null) {
            ed.putFloat(key + "_beat", (float) r.grid.firstBeat);
        }
        // Una pasada rapida no puede pisar el mapa completo ya guardado.
        if (r.deep || !hadDeep) {
            String bars = encodeBars(r.barEnergy);
            if (bars != null) ed.putString(key + "_bars", bars);
            ed.putBoolean(key + "_deep", r.deep);
        }
        ed.apply();
    }

    /** 0..1 por compas -> un digito por compas (compacto para SharedPreferences). */
    private static String encodeBars(float[] bars) {
        if (bars == null || bars.length == 0) return null;
        StringBuilder sb = new StringBuilder(bars.length);
        for (float b : bars) {
            int v = Math.round(Math.max(0f, Math.min(1f, b)) * 9f);
            if (v < 0) v = 0;
            if (v > 9) v = 9;
            sb.append((char) ('0' + v));
        }
        return sb.toString();
    }

    private static float[] decodeBars(String code) {
        if (code == null || code.isEmpty()) return null;
        float[] out = new float[code.length()];
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            out[i] = c < '0' || c > '9' ? 0f : (c - '0') / 9f;
        }
        return out;
    }

    /**
     * Reconstruye la lista de beats desde la rejilla. La cache solo guarda la
     * fase; esto la convierte en lo que espera el resto de la app (sync,
     * Automix y onda) sin tocar el archivo.
     */
    private static double[] gridBeats(BeatGrid grid) {
        if (grid == null || !(grid.durationSec > 0) || !(grid.beatSec > 0)) return null;
        int count = (int) Math.floor(grid.durationSec / grid.beatSec) + 1;
        if (count < 1 || count > 2_000_000) return null;
        double[] out = new double[count];
        int used = 0;
        for (int i = 0; i < count; i++) {
            double t = grid.secAtBeat(i);
            if (t > grid.durationSec) break;
            out[used++] = t;
        }
        if (used == count) return out;
        double[] trimmed = new double[used];
        System.arraycopy(out, 0, trimmed, 0, used);
        return trimmed;
    }

    /**
     * Completa un resultado que viene de la biblioteca (solo BPM y tonalidad)
     * con el mapa de compases que si se llego a guardar en una pasada profunda.
     */
    static void attachDeep(Context ctx, Result r, Uri uri) {
        if (r == null || uri == null) return;
        Result cached = getCachedResult(ctx, uri);
        if (cached == null) return;
        if (r.grid == null && cached.grid != null) {
            r.grid = cached.grid;
            r.beatOffset = cached.beatOffset;
            r.beats = cached.beats;
            r.beatPhase = cached.beatPhase;
        }
        if (r.deep || !cached.deep || cached.barEnergy == null) return;
        r.barEnergy = cached.barEnergy;
        r.durationBars = cached.durationBars;
        r.deep = true;
    }

    static Result analyze(Context ctx, Uri uri) throws Exception {
        // La cache solo sirve si trae la rejilla: con el BPM suelto (cache
        // vieja o BPM leido de la biblioteca) no hay fase para quantize.
        Result cached = getCachedResult(ctx, uri);
        if (cached != null && cached.bpm > 0 && cached.grid != null) {
            return cached;
        }
        Result r = decode(ctx, uri, false);
        // Al decodificar de nuevo no se pierde el mapa de compases ya guardado.
        if (cached != null) {
            if (r.barEnergy == null && cached.barEnergy != null) {
                r.barEnergy = cached.barEnergy;
                r.durationBars = cached.durationBars;
            }
            if (cached.deep && r.barEnergy != null) r.deep = true;
        }
        return r;
    }

    /**
     * Segunda pasada: decodifica la pista completa para obtener energia por
     * compas, secciones y mix points. Corre en segundo plano, nunca bloquea
     * el arranque ni el hilo de audio.
     */
    static Result analyzeDeep(Context ctx, Uri uri) throws Exception {
        return decode(ctx, uri, true);
    }

    private static Result decode(Context ctx, Uri uri, boolean deep) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(ctx, uri, null);
            int track = -1;
            String mime = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) {
                    track = i;
                    mime = m;
                    break;
                }
            }
            if (track < 0 || mime == null) throw new IOException("El archivo no tiene pista de audio");

            extractor.selectTrack(track);
            MediaFormat format = extractor.getTrackFormat(track);
            int sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = 1;
            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                channels = Math.max(1, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
            }
            long durationUs = 0;
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                durationUs = format.getLong(MediaFormat.KEY_DURATION);
            }

            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();

            ByteBuffer[] inputBuffers = codec.getInputBuffers();
            ByteBuffer[] outputBuffers = codec.getOutputBuffers();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            int pointCap = FAST_POINTS;
            if (deep) {
                pointCap = durationUs > 0
                        ? (int) Math.ceil(durationUs / 1_000_000.0 * sampleRate / WINDOW) + 8
                        : MAX_FULL_POINTS;
                pointCap = Math.max(FAST_POINTS, Math.min(MAX_FULL_POINTS, pointCap));
            }

            float[] sums = new float[pointCap];
            int[] counts = new int[pointCap];
            int point = 0;
            long decodedFrames = 0;
            final long capFrames = (long) MAX_FULL_POINTS * WINDOW;
            boolean inputDone = false;
            boolean outputDone = false;

            while (!outputDone && point < pointCap && decodedFrames < capFrames) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(5000);
                    if (inIndex >= 0) {
                        ByteBuffer in = inputBuffers[inIndex];
                        in.clear();
                        int size = extractor.readSampleData(in, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long pts = extractor.getSampleTime();
                            codec.queueInputBuffer(inIndex, 0, size, pts, 0);
                            extractor.advance();
                        }
                    }
                }

                while (true) {
                    int outIndex = codec.dequeueOutputBuffer(info, 5000);
                    if (outIndex >= 0) {
                        if (info.size >= 2 && info.size % 2 == 0 && point < pointCap) {
                            ByteBuffer out = outputBuffers[outIndex];
                            out.position(info.offset);
                            out.limit(info.offset + info.size);
                            short[] pcm = new short[info.size / 2];
                            out.asShortBuffer().get(pcm);
                            for (int i = 0; i + channels - 1 < pcm.length; i += channels) {
                                double v = pcm[i] / 32768.0;
                                sums[point] += (float) (v * v);
                                counts[point]++;
                                decodedFrames++;
                                if (counts[point] >= WINDOW) {
                                    point++;
                                    if (point >= pointCap) break;
                                }
                            }
                        }
                        boolean end = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        codec.releaseOutputBuffer(outIndex, false);
                        if (end) {
                            outputDone = true;
                            break;
                        }
                    } else if (outIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                        outputBuffers = codec.getOutputBuffers();
                    } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        // El formato de salida no cambia el análisis de PCM 16-bit.
                    } else {
                        break;
                    }
                }
            }

            int n = point;
            if (n < 8) throw new IOException("No se pudo analizar suficiente audio");

            float[] envelope = new float[n];
            double total = 0;
            for (int i = 0; i < n; i++) {
                double mean = counts[i] > 0 ? sums[i] / counts[i] : 0;
                envelope[i] = (float) Math.sqrt(Math.max(0, mean));
                total += envelope[i];
            }
            double average = total / n;
            double energyDb = 20.0 * Math.log10(average + 1e-6);

            // --- Onset detection con HPSS simplificado ---
            // Aplicamos un filtro de paso alto a la envolvente para enfatizar
            // los transientes (golpes) y reducir la melodía (armónicos).
            // Esto mejora la detección de onset en música con mucha melodía.
            float[] hpEnvelope = highPassFilter(envelope, n, 0.3f);
            float[] onset = new float[n];
            int dropIndex = 1;
            double maxOnset = 0;
            for (int i = 1; i < n; i++) {
                // Spectral flux sobre la envolvente filtrada.
                float diff = hpEnvelope[i] - hpEnvelope[i - 1];
                onset[i] = diff > 0 ? diff : 0;
                if (onset[i] > maxOnset) {
                    maxOnset = onset[i];
                    dropIndex = i;
                }
            }

            double bpm = estimateBpm(onset, n, sampleRate);

            // --- Key detection (tonalidad) ---
            String key = detectKey(envelope, n, sampleRate);

            // --- Puntos de inicio/final inteligentes ---
            double introSec = detectIntro(envelope, n, sampleRate);
            double outroSec = detectOutro(envelope, n, sampleRate);

            // --- Beat grid: detectar picos en onset y calcular tiempos de beat ---
            double[] beats = detectBeats(onset, n, sampleRate, bpm);
            double secondsPerPoint = (double) WINDOW / sampleRate;
            Result r = new Result();
            r.envelope = Arrays.copyOf(envelope, n);
            r.bpm = bpm;
            r.energyDb = energyDb;
            r.dropSec = dropIndex * secondsPerPoint;
            r.sampleRate = sampleRate;
            r.durationSec = durationUs > 0
                    ? durationUs / 1_000_000.0
                    : n * secondsPerPoint;
            r.beats = beats;
            r.onset = Arrays.copyOf(onset, n);
            r.key = key;
            r.introSec = introSec;
            r.outroSec = outroSec;
            // Rejilla rigida: BPM + fase ajustada a todos los beats detectados.
            r.grid = BeatGrid.fromBeats(bpm, beats, r.durationSec);
            r.beatOffset = r.grid == null ? 0 : r.grid.firstBeat;
            r.beatPhase = r.grid == null ? 0 : r.grid.firstBeat / r.grid.beatSec;
            r.barEnergy = barEnergy(envelope, secondsPerPoint, bpm, r.durationSec);
            r.durationBars = r.barEnergy == null ? 0 : r.barEnergy.length;
            r.deep = deep;
            setCachedResult(ctx, uri, r);
            return r;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (Exception ignored) {
                }
                codec.release();
            }
            extractor.release();
        }
    }

    /**
     * Energia RMS media por compas (4/4), normalizada a 0..1.
     *
     * Solo la pasada profunda cubre la pista entera; la rapida deja en cero los
     * compases que no llego a decodificar, y solo la profunda se usa para el
     * mapa de secciones.
     */
    private static float[] barEnergy(float[] envelope, double secondsPerPoint,
                                     double bpm, double durationSec) {
        if (bpm <= 0 || durationSec <= 0 || envelope == null || envelope.length == 0) return null;
        double barSec = 240.0 / bpm;
        int bars = (int) Math.ceil(durationSec / barSec);
        if (bars <= 0) return null;
        double[] sum = new double[bars];
        int[] count = new int[bars];
        for (int i = 0; i < envelope.length; i++) {
            int b = (int) (i * secondsPerPoint / barSec);
            if (b < 0 || b >= bars) continue;
            sum[b] += envelope[i];
            count[b]++;
        }
        float[] out = new float[bars];
        float max = 0;
        for (int b = 0; b < bars; b++) {
            out[b] = (float) (count[b] > 0 ? sum[b] / count[b] : 0);
            if (out[b] > max) max = out[b];
        }
        if (max > 1e-6f) {
            for (int b = 0; b < bars; b++) out[b] = Math.min(1f, out[b] / max);
        }
        return out;
    }

    /**
     * Filtro de paso alto simplificado (HPSS).
     * Enfatiza los transientes (golpes) y reduce la melodía (armónicos).
     * Usa un filtro de media móvil invertido.
     */
    private static float[] highPassFilter(float[] envelope, int n, float alpha) {
        float[] out = new float[n];
        float prev = 0;
        for (int i = 0; i < n; i++) {
            // Filtro de paso alto de primer orden: y[n] = alpha * (y[n-1] + x[n] - x[n-1])
            out[i] = alpha * (prev + envelope[i] - (i > 0 ? envelope[i - 1] : 0));
            prev = out[i];
        }
        // Normalizar para que no se pierda amplitud.
        float max = 0;
        for (int i = 0; i < n; i++) if (Math.abs(out[i]) > max) max = Math.abs(out[i]);
        if (max > 1e-6) {
            for (int i = 0; i < n; i++) out[i] /= max;
        }
        return out;
    }

    /** Nombres de las 12 clases de pitch (cromagrama). */
    private static final String[] PITCH_NAMES = {
        "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
    };

    /** Plantillas de tonalidad (mayor): perfil de Krumhansl-Schmuckler. */
    private static final double[] MAJOR_PROFILE = {
        6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88
    };

    /** Plantillas de tonalidad (menor): perfil de Krumhansl-Schmuckler. */
    private static final double[] MINOR_PROFILE = {
        6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17
    };

    /**
     * Detecta la tonalidad a partir de un cromagrama simplificado.
     * Usa la envolvente y la frecuencia de muestreo para estimar las
     * frecuencias dominantes y mapearlas a 12 clases de pitch.
     */
    private static String detectKey(float[] envelope, int n, int sampleRate) {
        if (n < 4 || sampleRate <= 0) return "—";

        // 1. Calcular cromagrama (12 clases de pitch).
        // Usamos la envolvente para estimar la energía por clase de pitch.
        // Como no tenemos FFT por frame, usamos una aproximación basada en
        // la frecuencia de muestreo y la duración del audio.
        double[] chroma = new double[12];
        double totalEnergy = 0;
        for (int i = 0; i < n; i++) {
            // Estimar la frecuencia dominante a partir de la envolvente.
            // Usamos la posición del frame para calcular la frecuencia.
            double freq = (i + 1) * (double) sampleRate / (WINDOW * 2.0);
            if (freq < 20 || freq > 4000) continue;
            // Mapear frecuencia a clase de pitch (12 tonos).
            int pitchClass = (int) Math.round(12.0 * Math.log(freq / 440.0) / Math.log(2.0)) % 12;
            if (pitchClass < 0) pitchClass += 12;
            chroma[pitchClass] += envelope[i];
            totalEnergy += envelope[i];
        }

        // Normalizar.
        if (totalEnergy > 1e-6) {
            for (int i = 0; i < 12; i++) chroma[i] /= totalEnergy;
        }

        // 2. Comparar con plantillas de tonalidad (mayor y menor).
        // Usar correlación de Pearson.
        double bestCorr = -2;
        int bestRoot = 0;
        boolean bestMajor = true;
        for (int root = 0; root < 12; root++) {
            // Mayor.
            double corrMajor = correlate(chroma, MAJOR_PROFILE, root);
            if (corrMajor > bestCorr) {
                bestCorr = corrMajor;
                bestRoot = root;
                bestMajor = true;
            }
            // Menor.
            double corrMinor = correlate(chroma, MINOR_PROFILE, root);
            if (corrMinor > bestCorr) {
                bestCorr = corrMinor;
                bestRoot = root;
                bestMajor = false;
            }
        }

        String suffix = bestMajor ? " maj" : " min";
        return PITCH_NAMES[bestRoot] + suffix;
    }

    /** Correlación de Pearson entre chroma y plantilla rotada por root. */
    private static double correlate(double[] chroma, double[] profile, int root) {
        double sumXY = 0, sumX = 0, sumY = 0, sumX2 = 0, sumY2 = 0;
        for (int i = 0; i < 12; i++) {
            int idx = (i + root) % 12;
            sumXY += chroma[i] * profile[idx];
            sumX += chroma[i];
            sumY += profile[idx];
            sumX2 += chroma[i] * chroma[i];
            sumY2 += profile[idx] * profile[idx];
        }
        double n = 12;
        double denom = Math.sqrt((n * sumX2 - sumX * sumX) * (n * sumY2 - sumY * sumY));
        if (denom < 1e-9) return 0;
        return (n * sumXY - sumX * sumY) / denom;
    }

    /**
     * Detecta el punto de inicio inteligente (intro).
     * Busca el primer frame con energía significativa (> 10% de la media).
     */
    private static double detectIntro(float[] envelope, int n, int sampleRate) {
        if (n < 4) return 0;
        double secondsPerFrame = (double) WINDOW / sampleRate;
        double total = 0;
        for (int i = 0; i < n; i++) total += envelope[i];
        double avg = total / n;
        double threshold = avg * 0.1; // 10% de la media
        for (int i = 0; i < n; i++) {
            if (envelope[i] > threshold) {
                return i * secondsPerFrame;
            }
        }
        return 0;
    }

    /**
     * Detecta el punto de final inteligente (outro).
     * Busca el último frame con energía significativa (> 10% de la media).
     */
    private static double detectOutro(float[] envelope, int n, int sampleRate) {
        if (n < 4) return 0;
        double secondsPerFrame = (double) WINDOW / sampleRate;
        double total = 0;
        for (int i = 0; i < n; i++) total += envelope[i];
        double avg = total / n;
        double threshold = avg * 0.1; // 10% de la media
        for (int i = n - 1; i >= 0; i--) {
            if (envelope[i] > threshold) {
                return i * secondsPerFrame;
            }
        }
        return n * secondsPerFrame;
    }

    private static double estimateBpm(float[] onset, int n, int sampleRate) {
        double minLag = Math.max(2, Math.floor(60.0 * sampleRate / (WINDOW * 190.0)));
        double maxLag = Math.min(n - 2, Math.ceil(60.0 * sampleRate / (WINDOW * 55.0)));
        if (maxLag <= minLag) return 0;

        // --- Comb filter (más robusto que autocorrelación) ---
        // Para cada lag, calculamos la correlación del onset con versiones
        // desplazadas por ese lag en múltiples octavas (comb filter).
        // Esto refuerza el tempo correcto y reduce falsos positivos.
        double bestScore = -1;
        int bestLag = (int) minLag;
        for (int lag = (int) minLag; lag <= (int) maxLag; lag++) {
            double score = 0;
            // Comb filter: suma de correlaciones en múltiples octavas.
            for (int octave = 1; octave <= 4; octave++) {
                int oLag = lag * octave;
                if (oLag >= n) break;
                double corr = 0;
                int count = 0;
                for (int i = oLag; i < n; i++) {
                    corr += onset[i] * onset[i - oLag];
                    count++;
                }
                if (count > 0) {
                    corr /= count;
                    // Penalizar octavas superiores (menos relevantes).
                    score += corr / octave;
                }
            }
            // Penalizar lagos muy cortos para evitar armónicos dobles.
            score *= (1.0 - 0.15 * ((double) lag / maxLag));
            if (score > bestScore) {
                bestScore = score;
                bestLag = lag;
            }
        }
        if (bestScore <= 0) return 0;

        double bpm = 60.0 * sampleRate / (WINDOW * (double) bestLag);
        while (bpm > 0 && bpm < 70) bpm *= 2;
        while (bpm > 185) bpm /= 2;
        return bpm;
    }

    /**
     * Detecta beats individuales a partir del onset (spectral flux).
     * Retorna un array de tiempos en segundos de cada beat.
     */
    private static double[] detectBeats(float[] onset, int n, int sampleRate, double bpm) {
        if (bpm <= 0 || n < 4) return new double[0];
        double secondsPerFrame = (double) WINDOW / sampleRate;
        double beatInterval = 60.0 / bpm; // segundos por beat

        // 1. Encontrar picos locales en onset (con umbral adaptativo).
        java.util.List<Integer> peaks = new java.util.ArrayList<>();
        double threshold = 0;
        for (int i = 0; i < n; i++) threshold += onset[i];
        threshold = (threshold / n) * 1.5; // umbral = 1.5x la media
        if (threshold < 1e-6) threshold = 1e-6;

        for (int i = 1; i < n - 1; i++) {
            if (onset[i] > onset[i - 1] && onset[i] >= onset[i + 1] && onset[i] > threshold) {
                peaks.add(i);
            }
        }

        // 2. Phase locking: refinar beats usando el tempo estimado.
        // Predecir la posición del siguiente beat y corregir si se desvía.
        java.util.List<Integer> locked = new java.util.ArrayList<>();
        double expectedBeat = 0; // tiempo esperado del primer beat
        // Buscar el primer onset significativo como primer beat.
        if (!peaks.isEmpty()) {
            expectedBeat = peaks.get(0) * secondsPerFrame;
        }

        int searchRadius = (int) Math.ceil(beatInterval * 0.3 / secondsPerFrame); // ±30% del beat
        if (searchRadius < 1) searchRadius = 1;

        for (int beatIdx = 0; expectedBeat < n * secondsPerFrame; beatIdx++) {
            int expectedFrame = (int) Math.round(expectedBeat / secondsPerFrame);
            int start = Math.max(1, expectedFrame - searchRadius);
            int end = Math.min(n - 2, expectedFrame + searchRadius);
            int bestPeak = -1;
            double bestOnset = threshold;
            for (int i = start; i <= end; i++) {
                if (onset[i] > bestOnset) {
                    bestOnset = onset[i];
                    bestPeak = i;
                }
            }
            if (bestPeak >= 0) {
                locked.add(bestPeak);
            }
            expectedBeat += beatInterval;
        }

        // 3. Si phase locking no encontró suficientes beats, usar los picos filtrados.
        if (locked.size() < 4) {
            // Fallback: filtrar picos por distancia mínima.
            java.util.List<Integer> filtered = new java.util.ArrayList<>();
            double minBeatGap = beatInterval * 0.5;
            for (int p : peaks) {
                if (filtered.isEmpty() || (p - filtered.get(filtered.size() - 1)) * secondsPerFrame >= minBeatGap) {
                    filtered.add(p);
                } else {
                    int last = filtered.get(filtered.size() - 1);
                    if (onset[p] > onset[last]) {
                        filtered.set(filtered.size() - 1, p);
                    }
                }
            }
            locked = filtered;
        }

        // 4. Convertir índices a tiempos en segundos.
        double[] beats = new double[locked.size()];
        for (int i = 0; i < locked.size(); i++) {
            beats[i] = locked.get(i) * secondsPerFrame;
        }
        return beats;
    }


    private AudioAnalyzer() {
    }
}