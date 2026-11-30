package com.neuromix.ai;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Locale;

/**
 * Grabación real de la mezcla en WAV usando solo APIs públicas.
 *
 * Requiere Android 10 (API 29) para AudioPlaybackCaptureConfiguration y el
 * consentimiento del usuario vía MediaProjection. Capta únicamente el UID de
 * esta app, así que no graba otras apps ni el micrófono. En versiones previas
 * la app conserva el registro de sesión, pero no puede hacer mixdown.
 */
public final class RecService extends Service {

    static final String ACTION_START = "com.neuromix.ai.REC_START";
    static final String ACTION_STOP = "com.neuromix.ai.REC_STOP";

    private static final int NOTIF_ID = 8801;
    private static final String CHANNEL = "neuromix_rec";
    private static final int SAMPLE_RATE = 44100;

    static volatile boolean running;
    static volatile String outputPath;
    static volatile long startedAt;

    private MediaProjection projection;
    private AudioRecord record;
    private Thread writer;
    private RandomAccessFile file;
    private volatile boolean capturing;
    private volatile long totalBytes;
    private boolean headerPatched;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_STOP.equals(intent.getAction())) {
            stopCapture();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(intent.getAction()) && !running) {
            int resultCode = intent.getIntExtra("resultCode", Activity.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra("data");
            if (resultCode == Activity.RESULT_OK && data != null) {
                startCapture(resultCode, data);
            } else {
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    private void startCapture(int resultCode, Intent data) {
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        if (manager == null) {
            stopSelf();
            return;
        }
        projection = manager.getMediaProjection(resultCode, data);
        showNotification("Capturando la mezcla…");

        if (Build.VERSION.SDK_INT < 29 || !openRecorder()) {
            releaseAll();
            stopSelf();
            return;
        }

        startedAt = System.currentTimeMillis();
        running = true;
        capturing = true;
        writer = new Thread(new Runnable() {
            public void run() { writeLoop(); }
        }, "neuromix-rec");
        writer.start();
    }

    private boolean openRecorder() {
        try {
            int channels = AudioFormat.CHANNEL_IN_STEREO;
            int encoding = AudioFormat.ENCODING_PCM_16BIT;
            int min = AudioRecord.getMinBufferSize(SAMPLE_RATE, channels, encoding);
            if (min <= 0) min = SAMPLE_RATE;

            AudioPlaybackCaptureConfiguration config =
                    new AudioPlaybackCaptureConfiguration.Builder(projection)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .addMatchingUid(getApplicationInfo().uid)
                            .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(channels)
                    .build();
            record = new AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(config)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(Math.max(min, SAMPLE_RATE))
                    .build();
            if (record.getState() != AudioRecord.STATE_INITIALIZED) return false;

            File dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
            if (dir == null) dir = getFilesDir();
            if (dir != null && !dir.exists()) dir.mkdirs();
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                    .format(System.currentTimeMillis());
            File out = new File(dir == null ? getFilesDir() : dir, "neuromix-" + stamp + ".wav");
            file = new RandomAccessFile(out, "rw");
            file.setLength(44);
            writeHeader(0);
            outputPath = out.getAbsolutePath();
            record.startRecording();
            return true;
        } catch (Exception e) {
            outputPath = "error: " + e.getMessage();
            return false;
        }
    }

    private void writeLoop() {
        short[] buffer = new short[8192];
        try {
            while (capturing) {
                int read = record.read(buffer, 0, buffer.length);
                if (read < 0) break;
                if (read == 0) continue;
                ByteBuffer bytes = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN);
                bytes.asShortBuffer().put(buffer, 0, read);
                file.write(bytes.array());
                totalBytes += read * 2L;
            }
        } catch (Exception ignored) {
        } finally {
            patchHeader();
        }
    }

    private void patchHeader() {
        if (headerPatched || file == null) return;
        try {
            writeHeader(totalBytes);
        } catch (IOException ignored) {
        } finally {
            headerPatched = true;
            try { file.close(); } catch (IOException ignored) { }
            file = null;
        }
    }

    private void writeHeader(long dataBytes) throws IOException {
        file.seek(0);
        writeAscii("RIFF");
        writeInt(36 + dataBytes);
        writeAscii("WAVE");
        writeAscii("fmt ");
        writeInt(16);
        writeShort(1);                 // PCM
        writeShort(2);                 // estereo
        writeInt(SAMPLE_RATE);
        writeInt(SAMPLE_RATE * 4);     // byte rate
        writeShort(4);                 // block align
        writeShort(16);                // bits por muestra
        writeAscii("data");
        writeInt(dataBytes);
        file.seek(44 + dataBytes);
    }

    private void writeAscii(String value) throws IOException {
        file.write(value.getBytes("US-ASCII"));
    }

    private void writeInt(long value) throws IOException {
        file.write((int) value & 0xFF);
        file.write((int) (value >> 8) & 0xFF);
        file.write((int) (value >> 16) & 0xFF);
        file.write((int) (value >> 24) & 0xFF);
    }

    private void writeShort(int value) throws IOException {
        file.write(value & 0xFF);
        file.write((value >> 8) & 0xFF);
    }

    private void stopCapture() {
        capturing = false;
        running = false;
        if (writer != null) {
            try { writer.join(1200); } catch (InterruptedException ignored) { }
            writer = null;
        }
        patchHeader();
        releaseAll();
    }

    private void releaseAll() {
        running = false;
        if (record != null) {
            try {
                record.stop();
            } catch (Exception ignored) {
            }
            try {
                record.release();
            } catch (Exception ignored) {
            }
            record = null;
        }
        if (projection != null) {
            try { projection.stop(); } catch (Exception ignored) { }
            projection = null;
        }
        if (Build.VERSION.SDK_INT >= 26) stopForeground(true);
    }

    private void showNotification(String message) {
        NotificationManager manager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    "Grabación NeuroMix", NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }
        Notification notification = builder
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("NeuroMix IA")
                .setContentText(message)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 26) startForeground(NOTIF_ID, notification);
        else manager.notify(NOTIF_ID, notification);
    }

    @Override
    public void onDestroy() {
        stopCapture();
        super.onDestroy();
    }
}
