package com.neuromix.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

/**
 * Sesión de audio de la app: foco de audio, wake lock, MediaSession y notificación.
 *
 * Todo esto lo hace djay en su capa Java (AudioFocusHandler, PlaybackService,
 * AudioBecomingNoisyReceiver, MediaButtonReceiver). Aquí se replica con APIs
 * públicas de Android, sin servicio en primer plano: la notificación se muestra
 * mientras hay reproducción y se retira al parar.
 */
final class AudioSession {

    interface Listener {
        /** Pulsaron play en la notificación o en unos auriculares. */
        void onTransportPlay();

        /** Pulsaron pausa en la notificación o en unos auriculares. */
        void onTransportPause();

        /** Hay que callar: se perdió el foco de audio o se desenchufaron los auriculares. */
        void onAudioLost();
    }

    private static final String TAG = "NeuroMix";
    private static final String CHANNEL = "neuromix_playback";
    private static final int NOTIF_ID = 4210;
    private static final long WAKE_TIMEOUT_MS = 10 * 60 * 1000L;

    private final Context ctx;
    private final Listener listener;
    private final AudioManager audio;
    private final NotificationManager notif;
    private final PowerManager.WakeLock wake;
    private final MediaSession session;

    private AudioFocusRequest focusRequest;
    private boolean playing;
    private boolean pausedByFocus;
    private String nowPlaying = "NeuroMix IA";

    private final AudioManager.OnAudioFocusChangeListener focusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                public void onAudioFocusChange(int change) {
                    Log.d(TAG, "audio focus: " + change);
                    if (change == AudioManager.AUDIOFOCUS_LOSS
                            || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        if (playing) {
                            pausedByFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
                            listener.onAudioLost();
                            sync(false);
                        }
                    } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                        if (pausedByFocus) {
                            pausedByFocus = false;
                            listener.onTransportPlay();
                        }
                    }
                }
            };

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(i.getAction())) {
                Log.d(TAG, "auriculares fuera: pausa");
                listener.onAudioLost();
                sync(false);
            }
        }
    };

    AudioSession(Context context, Listener listener) {
        this.ctx = context.getApplicationContext();
        this.listener = listener;
        this.audio = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        this.notif = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        this.wake = pm == null ? null
                : pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NeuroMix:playback");
        if (wake != null) wake.setReferenceCounted(false);

        this.session = new MediaSession(ctx, "NeuroMix");
        session.setCallback(new MediaSession.Callback() {
            public void onPlay() { listener.onTransportPlay(); }

            public void onPause() { listener.onTransportPause(); }

            public void onStop() {
                listener.onAudioLost();
                sync(false);
            }
        });
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setActive(true);

        if (notif != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    "Reproducción NeuroMix", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            notif.createNotificationChannel(ch);
        }

        IntentFilter filter = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                ctx.registerReceiver(noisy, filter);
            }
        } catch (Exception e) {
            Log.w(TAG, "no se pudo registrar noisy: " + e);
        }
    }

    /** Título que se muestra en la notificación. */
    void setNowPlaying(String text) {
        if (text == null || text.isEmpty() || text.equals(nowPlaying)) return;
        nowPlaying = text;
        if (playing) publish(true);
    }

    /** Ajusta el estado del sistema al estado real de los decks. */
    void sync(boolean isPlaying) {
        if (isPlaying == playing) return;
        playing = isPlaying;

        if (playing) {
            if (!requestFocus()) {
                Log.w(TAG, "sin foco de audio");
            }
            if (wake != null && !wake.isHeld()) wake.acquire(WAKE_TIMEOUT_MS);
            publish(true);
        } else {
            if (wake != null && wake.isHeld()) wake.release();
            if (notif != null) notif.cancel(NOTIF_ID);
            abandonFocus();
        }
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_PLAY_PAUSE)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        nowPlayingPosition(), playing ? 1f : 0f)
                .build());
    }

    boolean isPlaying() {
        return playing;
    }

    private long nowPlayingPosition() {
        return android.os.SystemClock.elapsedRealtime();
    }

    private boolean requestFocus() {
        if (audio == null) return false;
        int result;
        if (Build.VERSION.SDK_INT >= 26) {
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(focusListener)
                        .setWillPauseWhenDucked(true)
                        .build();
            }
            result = audio.requestAudioFocus(focusRequest);
        } else {
            result = audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() {
        if (audio == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            if (focusRequest != null) audio.abandonAudioFocusRequest(focusRequest);
        } else {
            audio.abandonAudioFocus(focusListener);
        }
    }

    private void publish(boolean show) {
        if (notif == null || !show) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            b = new Notification.Builder(ctx, CHANNEL);
        } else {
            b = new Notification.Builder(ctx);
        }

        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent content = PendingIntent.getActivity(ctx, 0, open, flags);

        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("NeuroMix IA")
                .setContentText(nowPlaying)
                .setContentIntent(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .addAction(action(android.R.drawable.ic_media_pause, "Pausa", 1))
                .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Parar", 2));

        if (Build.VERSION.SDK_INT >= 21) {
            b.setStyle(new Notification.MediaStyle()
                    .setMediaSession(session.getSessionToken())
                    .setShowActionsInCompactView(0, 1));
        }
        notif.notify(NOTIF_ID, b.build());
    }

    private Notification.Action action(int icon, String title, final int what) {
        Intent i = new Intent(ctx, AudioRelay.class);
        i.setAction(AudioRelay.ACTION);
        i.putExtra(AudioRelay.EXTRA_WHAT, what);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, what, i, flags);
        return new Notification.Action.Builder(icon, title, pi).build();
    }

    /** Llegan las acciones de la notificación (play/pausa/parar). */
    void handleAction(int what) {
        if (what == 1) listener.onTransportPause();
        else if (what == 2) listener.onAudioLost();
        sync(false);
    }

    void release() {
        try {
            ctx.unregisterReceiver(noisy);
        } catch (Exception ignored) {
        }
        if (wake != null && wake.isHeld()) wake.release();
        abandonFocus();
        session.setActive(false);
        session.release();
        if (notif != null) notif.cancel(NOTIF_ID);
    }
}
