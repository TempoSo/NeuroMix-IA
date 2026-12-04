package com.neuromix.ai;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.util.Arrays;

/**
 * El motor de mezcla propio: un único hilo de audio que suma los dos decks en
 * un solo {@link AudioTrack}.
 *
 * Antes cada deck era un MediaPlayer y el crossfader solo cambiaba dos
 * volúmenes: Android mezclaba por su cuenta y no había forma de cuadrar nada
 * por muestra. Aquí los dos decks escriben en el mismo búfer y salen por la
 * misma salida, así que la ganancia, el tempo y la posición son exactos.
 *
 * Todo en Java. No hay NDK ni código nativo de terceros.
 */
final class MixEngine {

    static final int RATE = 44100;
    /** 512 frames = 11,6 ms por bloque. Suficiente para que no se note el corte. */
    static final int BLOCK = 512;
    static final int SLOTS = 2;

    interface Listener {
        /** La pista de ese slot llegó al final (se llama en el hilo principal). */
        void onEnd(int slot);
    }

    private static final String TAG = "NeuroMix";

    private static final class Slot {
        volatile PcmTrack pcm;
        volatile boolean playing;
        volatile float gain = 1f;
        volatile double step = 1.0;
        /** Petición de salto en frames de la fuente; -1 = ninguna. */
        volatile long seekFrame = -1;
        /** Frame absoluto del AudioTrack en el que entra el primer sample del slot. */
        volatile long startFrame = -1;
    }

    private final Slot[] slots = new Slot[SLOTS];
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;

    private AudioTrack track;
    private Thread thread;
    private volatile boolean running;
    private boolean available;
    /**
     * Retardo entre escribir una muestra y oírla (búfer de salida del AudioTrack
     * más lo que tarde el equipo). Sirve para cuadrar el paso de MediaPlayer al
     * motor sin que se note un hueco.
     */
    private volatile double latencySec = 0.06;
    /** Hasta cuándo se mantiene el AudioTrack lleno de silencio (ms). */
    private volatile long warmUntil;
    /** Frames escritos desde que se creó el AudioTrack (incluye el silencio). */
    private volatile long framesWritten;
    /** Salida mono real: el downmix se hace en la mezcla, no en cada deck. */
    private volatile boolean monoOutput;
    /** Limitador de picos de la salida master (no un simple recorte). */
    private volatile boolean limiterEnabled = true;
    /** Margen de salida como multiplicador de master (1 = ninguno). */
    private volatile float outMargin = 1f;
    private final MixMath.Limiter limiter = new MixMath.Limiter(RATE);

    MixEngine(Listener listener) {
        this.listener = listener;
        for (int i = 0; i < SLOTS; i++) slots[i] = new Slot();
        try {
            int min = AudioTrack.getMinBufferSize(RATE,
                    AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = BLOCK * 4;
            // Cuatro bloques: margen de sobra para que un bloque lento no corte.
            int bytes = Math.max(min, BLOCK * 2 * 2 * 4);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(bytes)
                    .build();
            available = track != null && track.getState() == AudioTrack.STATE_INITIALIZED;
            if (available) {
                latencySec = bufferLatency();
                track.play();
                running = true;
                thread = new Thread(new Runnable() {
                    public void run() { loop(); }
                }, "nmx-mixer");
                thread.start();
            }
        } catch (Exception e) {
            Log.w(TAG, "motor propio no disponible: " + e);
            available = false;
        }
    }

    boolean available() {
        return available;
    }

    /** Retardo de salida estimado en segundos (lo que tarda en oírse lo escrito). */
    double latencySec() {
        return latencySec;
    }

    /**
     * Mantiene el AudioTrack lleno de silencio un rato. Se llama al cargar o
     * arrancar por el MediaPlayer: así, cuando el motor toma el relevo, ya hay
     * búfer lleno y no se oye el hueco del arranque en frío.
     */
    void prime() {
        warmUntil = System.currentTimeMillis() + 60000;
    }

    /** Retardo por tamaño de búfer, si el equipo no da la marca de tiempo. */
    private double bufferLatency() {
        try {
            int frames = track.getBufferSizeInFrames();
            if (frames > 0) return Math.max(0.02, (double) frames / RATE);
        } catch (Exception ignored) {
        }
        return 0.06;
    }

    /** Recalcula el retardo real con la marca de tiempo de presentación. */
    private void refreshLatency() {
        try {
            AudioTimestamp ts = new AudioTimestamp();
            if (track != null && track.getTimestamp(ts) && ts.nanoTime > 0) {
                double l = (System.nanoTime() - ts.nanoTime) / 1e9;
                if (l > 0.004 && l < 0.30) {
                    latencySec = l;
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        latencySec = bufferLatency();
    }

    // ------------------------------------------------------------------ decks

    /** Asigna (o quita, con null) el PCM de un slot. Se para antes de cambiar. */
    void setPcm(int slot, PcmTrack pcm) {
        Slot s = slot(slot);
        if (s == null) return;
        s.playing = false;
        s.pcm = pcm;
        s.seekFrame = -1;
    }

    PcmTrack pcm(int slot) {
        Slot s = slot(slot);
        return s == null ? null : s.pcm;
    }

    void play(int slot) {
        Slot s = slot(slot);
        if (s == null || s.pcm == null) return;
        if (s.pcm.atEnd()) s.seekFrame = 0;
        // Arranque desde cero con rampa: sin chasquido al pulsar play.
        s.pcm.setGainImmediate(0f);
        s.startFrame = framesWritten;
        s.playing = true;
    }

    void pause(int slot) {
        Slot s = slot(slot);
        if (s != null) s.playing = false;
    }

    /**
     * Frame del AudioTrack que se está oyendo ahora mismo. La marca de
     * presentación dice qué frame salió por el altavoz y cuándo, así que
     * incluye el búfer y lo que tarde el equipo; la cabeza de reproducción se
     * queda corta (dice lo que ya consumió el mezclador, no lo que se oye).
     */
    private long audibleFrame() {
        try {
            AudioTimestamp ts = new AudioTimestamp();
            if (track != null && track.getTimestamp(ts) && ts.nanoTime > 0) {
                long elapsed = System.nanoTime() - ts.nanoTime;
                // Una marca vieja (o del futuro) no sirve: mejor la cabeza.
                if (elapsed >= 0 && elapsed < 500000000L) {
                    long frame = ts.framePosition + (long) (elapsed * (double) RATE / 1e9);
                    return frame < 0 ? 0 : frame;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            if (track != null) return track.getPlaybackHeadPosition() & 0xFFFFFFFFL;
        } catch (Exception ignored) {
        }
        return 0;
    }

    /**
     * Milisegundos que faltan para que se oiga el primer sample de ese slot.
     * Se mide por la marca de presentación del AudioTrack: cuando llega a cero,
     * el sonido del motor está saliendo de verdad por el altavoz.
     */
    double msUntilAudible(int slot) {
        Slot s = slot(slot);
        if (s == null || s.startFrame < 0) return latencySec * 1000.0;
        long pending = s.startFrame - audibleFrame();
        if (pending <= 0) return 0;
        return pending * 1000.0 / RATE;
    }

    /** Segundos de pista que se están oyendo ahora mismo en ese slot. */
    double audibleSec(int slot) {
        Slot s = slot(slot);
        if (s == null || s.pcm == null) return 0;
        double sec = s.pcm.positionMs() / 1000.0 - latencySec;
        return sec < 0 ? 0 : sec;
    }

    boolean isPlaying(int slot) {
        Slot s = slot(slot);
        return s != null && s.playing;
    }

    void seekSec(int slot, double sec) {
        Slot s = slot(slot);
        if (s == null || s.pcm == null) return;
        long frame = (long) (Math.max(0, sec) * s.pcm.rate);
        if (frame > s.pcm.frames - 2) frame = Math.max(0, s.pcm.frames - 2);
        s.seekFrame = frame;
    }

    double positionSec(int slot) {
        Slot s = slot(slot);
        if (s == null || s.pcm == null) return 0;
        return s.pcm.positionMs() / 1000.0;
    }

    /** Bucle en segundos de la fuente. {@code end <= start} lo quita. */
    void setLoop(int slot, double startSec, double endSec) {
        Slot s = slot(slot);
        if (s == null || s.pcm == null) return;
        if (endSec > startSec) s.pcm.setLoopSec(startSec, endSec);
        else s.pcm.clearLoop();
    }

    void clearLoop(int slot) {
        Slot s = slot(slot);
        if (s != null && s.pcm != null) s.pcm.clearLoop();
    }

    boolean hasLoop(int slot) {
        Slot s = slot(slot);
        return s != null && s.pcm != null && s.pcm.hasLoop();
    }

    /** 1.0 = velocidad normal. 0.92 = -8 % (más lento y más grave). */
    void setStep(int slot, double step) {
        Slot s = slot(slot);
        if (s == null) return;
        if (step < 0.2) step = 0.2;
        if (step > 3.0) step = 3.0;
        s.step = step;
    }

    /** Ganancia ya calculada por el deck (fader, volumen, master, margen). */
    void setGain(int slot, float gain) {
        Slot s = slot(slot);
        if (s == null) return;
        s.gain = gain < 0f ? 0f : (gain > 1.6f ? 1.6f : gain);
    }

    /** Salida mono real: mezcla L y R a partes iguales en el bus master. */
    void setMono(boolean on) {
        monoOutput = on;
    }

    /** Limitador de picos de la salida (true por defecto). */
    void setLimiter(boolean on) {
        limiterEnabled = on;
        if (!on) limiter.reset();
    }

    /** Margen de salida: 2 = +6 dB, 1 = ninguno, 0.5 = -6 dB. */
    void setOutputMargin(float factor) {
        outMargin = factor < 0f ? 0f : (factor > 4f ? 4f : factor);
    }

    boolean isMono() {
        return monoOutput;
    }

    boolean isLimiter() {
        return limiterEnabled;
    }

    float outputMargin() {
        return outMargin;
    }

    /** Última reducción del limitador en dB (0 = sin actuar). */
    float limiterReductionDb() {
        return limiter.reductionDb();
    }

    private Slot slot(int index) {
        if (index < 0 || index >= SLOTS) return null;
        return slots[index];
    }

    void release() {
        running = false;
        for (int i = 0; i < SLOTS; i++) {
            slots[i].playing = false;
        }
        if (thread != null) {
            try {
                thread.join(400);
            } catch (InterruptedException ignored) {
            }
            thread = null;
        }
        if (track != null) {
            try {
                track.pause();
                track.flush();
                track.release();
            } catch (Exception ignored) {
            }
            track = null;
        }
        available = false;
    }

    // ------------------------------------------------------------ hilo audio

    private void loop() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        } catch (Exception ignored) {
        }
        float[] mix = new float[BLOCK * 2];
        short[] out = new short[BLOCK * 2];
        AudioTrack t = track;
        int blocks = 0;
        while (running) {
            Arrays.fill(mix, 0f);
            boolean audible = false;
            for (int i = 0; i < SLOTS; i++) {
                Slot s = slots[i];
                PcmTrack p = s.pcm;
                if (p == null) continue;
                long seek = s.seekFrame;
                if (seek >= 0) {
                    s.seekFrame = -1;
                    p.seekMs((int) (seek * 1000L / p.rate));
                    // Sin rampa al saltar: el silencio evita el chasquido del corte.
                    p.setGainImmediate(0f);
                }
                if (!s.playing) continue;
                audible = true;
                if (!p.render(mix, BLOCK, s.step, s.gain)) {
                    s.playing = false;
                    final int done = i;
                    main.post(new Runnable() {
                        public void run() {
                            if (listener != null) listener.onEnd(done);
                        }
                    });
                }
            }
            if (!audible && System.currentTimeMillis() >= warmUntil) {
                // Nada suena y nadie espera relevo: no gastamos audio ni
                // llenamos el log. El AudioTrack queda callado por sí solo.
                try {
                    Thread.sleep(8);
                } catch (InterruptedException ignored) {
                }
                continue;
            }
            // Master: margen de salida, limitador y mono, en ese orden. El
            // limitador va después del margen (para poder domar un +6 dB) y
            // antes del mono (el downmix nunca sube el pico).
            float margin = outMargin;
            if (margin != 1f) {
                for (int i = 0; i < mix.length; i++) mix[i] *= margin;
            }
            if (limiterEnabled) limiter.process(mix, BLOCK);
            if (monoOutput) MixMath.toMono(mix, BLOCK);

            for (int i = 0; i < out.length; i++) out[i] = MixMath.toPcm(mix[i]);
            if (blocks % 256 == 0) {
                float gr = limiterEnabled ? limiter.reductionDb() : 0f;
                if (monoOutput || margin != 1f || gr < -0.1f) {
                    Log.d(TAG, "engine.out mono=" + monoOutput + " limiter=" + limiterEnabled
                            + " margin=" + margin
                            + " peak=" + String.format("%.3f", MixMath.peak(mix, BLOCK))
                            + " gr=" + String.format("%.1f", gr) + "dB");
                }
            }
            try {
                t.write(out, 0, out.length);
                framesWritten += BLOCK;
            } catch (Exception e) {
                Log.w(TAG, "fallo escribiendo audio: " + e);
                break;
            }
            // Cada ~0,75 s se refresca el retardo real de la salida.
            if (++blocks % 64 == 0) refreshLatency();
        }
    }
}
