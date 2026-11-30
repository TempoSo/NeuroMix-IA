package com.neuromix.ai;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.PresetReverb;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Handler;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Un deck completo: plato, onda, transporte, tempo y ganancia. */
final class DeckView extends LinearLayout {

    interface Host {
        Activity activity();
        Handler handler();
        Palette palette();
        float crossPos();
        int crossCurve();
        void toast(String msg);
        void status(String msg);
        void requestTrack(int requestCode);
        void onDeckChanged(DeckView deck);
        void onSyncDeck(DeckView deck);
        void onSetCue(DeckView deck);
    }

    final String id;
    private final Host host;
    private final int requestCode;

    private final TextView tag;
    private final TextView info;
    private final WaveformView wave;
    private final PlatterView platter;
    private final View waveWrap;
    private final View platterWrap;
    private final Button play;
    final SeekBar tempo;
    private final SeekBar volume;
    private final LinearLayout tempoRow;
    private final TextView volumeLabel;
    private final Button loadBtn;
    private final TextView tempoLabel;
    private final TextView metaOverlay;
    private final Button syncBtn;
    private final Button setBtn;
    private double cueSec = -1;
    private int tempoMin = 70;
    private int tempoMax = 130;

    MediaPlayer player;
    Uri uri;
    Track track;
    String name = "sin pista";
    AudioAnalyzer.Result analysis;
    double tempoMul = 1.0;
    float userVolume = 1.0f;
    /** Ganancia global (Volumen Principal). Se multiplica, no pisa el fader del deck. */
    float masterGain = 1.0f;
    float mixGain = 1.0f;
    float autoGain = 1.0f;
    private boolean compact;

    private boolean fxBass;
    private boolean fxEq;
    private boolean fxReverb;
    private BassBoost bassBoost;
    private Equalizer equalizer;
    private PresetReverb reverb;

    DeckView(Context ctx, String id, Host host, int requestCode) {
        super(ctx);
        this.id = id;
        this.host = host;
        this.requestCode = requestCode;

        Palette p = host.palette();
        setOrientation(VERTICAL);
        setBackground(rounded(p.surfaceAlt, 14));
        int pad = dp(ctx, 10);
        setPadding(pad, pad, pad, pad);

        LinearLayout head = row(ctx);
        tag = text(ctx, "DECK " + id, p.accent(id), 15);
        tag.setTypeface(null, android.graphics.Typeface.BOLD);
        head.addView(tag);
        head.addView(text(ctx, "   " + id, p.muted, 12));
        addView(head);

        // FrameLayout para poder sobreponer artista / título / tiempo restante
        // sobre el plato, como en la consola de djay (sin copiar sus recursos).
        FrameLayout platterBox = new FrameLayout(ctx);
        platter = new PlatterView(ctx);
        platter.setLetter(id);
        platter.setLayoutParams(new FrameLayout.LayoutParams(
                dp(ctx, 120), dp(ctx, 120), Gravity.CENTER));
        platterBox.addView(platter);
        metaOverlay = text(ctx, "", p.text, 11);
        metaOverlay.setGravity(Gravity.CENTER);
        metaOverlay.setMaxLines(2);
        FrameLayout.LayoutParams metaParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        metaParams.setMargins(0, 0, 0, dp(ctx, 2));
        metaOverlay.setLayoutParams(metaParams);
        platterBox.addView(metaOverlay);
        platterWrap = platterBox;
        addView(platterWrap);

        loadBtn = new Button(ctx);
        loadBtn.setText("CARGAR " + id);
        loadBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.requestTrack(requestCode); }
        });
        addView(loadBtn, matchWidth(ctx));

        info = text(ctx, name + "  ·  BPM --  ·  --:--", p.muted, 11);
        info.setMaxLines(1);
        info.setEllipsize(TextUtils.TruncateAt.END);
        addView(info);

        wave = new WaveformView(ctx);
        wave.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 80)));
        waveWrap = wave;
        addView(waveWrap);

        LinearLayout controls = row(ctx);
        play = new Button(ctx);
        play.setText("▶ Play");
        play.setAllCaps(false);
        play.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { togglePlay(); }
        });
        controls.addView(play, weight(ctx));

        Button cue = new Button(ctx);
        cue.setText("⏮ Cue");
        cue.setAllCaps(false);
        cue.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { seek(0); }
        });
        controls.addView(cue, weight(ctx));

        syncBtn = new Button(ctx);
        syncBtn.setText("⟳ Sync");
        syncBtn.setAllCaps(false);
        syncBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.onSyncDeck(DeckView.this); }
        });
        controls.addView(syncBtn, weight(ctx));

        setBtn = new Button(ctx);
        setBtn.setText("📍 Set");
        setBtn.setAllCaps(false);
        setBtn.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.onSetCue(DeckView.this); }
        });
        controls.addView(setBtn, weight(ctx));
        addView(controls);

        tempoRow = row(ctx);
        tempoLabel = text(ctx, "Tempo " + tempoMin + "–" + tempoMax + "%", p.muted, 11);
        tempoLabel.setLayoutParams(weight(ctx));
        tempoRow.addView(tempoLabel);
        tempoRow.addView(smallButton(ctx, "−", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(tempoPercent() - 1); }
        }));
        tempoRow.addView(smallButton(ctx, "+", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(tempoPercent() + 1); }
        }));
        tempoRow.addView(smallButton(ctx, "100", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(100); }
        }));
        addView(tempoRow);

        tempo = new SeekBar(ctx);
        // setMin() requiere API 26; minSdk es 24. El rango se mapea a 0..(max-min).
        tempo.setMax(tempoMax - tempoMin);
        tempo.setProgress(100 - tempoMin);
        tempo.setOnSeekBarChangeListener(new SimpleSeek() {
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                applyTempo(value + tempoMin);
            }
        });
        addView(tempo, matchWidth(ctx));

        volumeLabel = text(ctx, "Volumen / ganancia", p.muted, 11);
        addView(volumeLabel);
        volume = new SeekBar(ctx);
        volume.setMax(100);
        volume.setProgress(100);
        volume.setOnSeekBarChangeListener(new SimpleSeek() {
            public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                setUserVolume(value);
            }
        });
        addView(volume, matchWidth(ctx));

        applyTheme(p);
    }

    void applyTheme(Palette p) {
        int accent = p.accent(id);
        setBackground(rounded(p.surfaceAlt, 14));
        tag.setTextColor(accent);
        info.setTextColor(p.muted);
        loadBtn.setBackground(rounded(p.line, 8));
        loadBtn.setTextColor(p.text);
        play.setBackground(rounded(accent, 8));
        play.setTextColor(p.onAccent);
        syncBtn.setBackground(rounded(accent, 6));
        syncBtn.setTextColor(p.onAccent);
        setBtn.setBackground(rounded(p.line, 6));
        setBtn.setTextColor(p.text);
        metaOverlay.setTextColor(p.text);
        wave.setColors(accent, p.line, p.text, p.highlight,
                android.graphics.Color.argb(35, 255, 255, 255));
        platter.setAccent(accent);
        platter.setHighlight(p.highlight);
    }

    private static Button smallButton(Context ctx, String label, OnClickListener listener) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setTextSize(10f);
        b.setMinimumWidth((int) (ctx.getResources().getDisplayMetrics().density * 34));
        b.setPadding((int) (ctx.getResources().getDisplayMetrics().density * 4), 0,
                (int) (ctx.getResources().getDisplayMetrics().density * 4), 0);
        b.setBackground(rounded(Color.argb(30, 255, 255, 255), 6));
        b.setTextColor(Color.rgb(230, 235, 242));
        b.setOnClickListener(listener);
        return b;
    }

    private static GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * 3f);
        return g;
    }

    /** Compacto = el plato y el transporte caben lado a lado con el otro deck. */
    void setCompact(boolean value) {
        compact = value;
        int vis = value ? GONE : VISIBLE;
        loadBtn.setVisibility(vis);
        tempoRow.setVisibility(vis);
        tempo.setVisibility(vis);
        volumeLabel.setVisibility(vis);
        volume.setVisibility(vis);
        platterWrap.setVisibility(VISIBLE);
        // La onda también se muestra en la consola compacta: en djay va sobre
        // cada deck, no solo en la vista detallada.
        waveWrap.setVisibility(VISIBLE);
        wave.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(getContext(), value ? 44 : 72)));
        int h = dp(getContext(), value ? 88 : 132);
        platter.setLayoutParams(new FrameLayout.LayoutParams(h, h, Gravity.CENTER));
        platter.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.requestTrack(requestCode); }
        });
        syncBtn.setVisibility(VISIBLE);
        setBtn.setVisibility(VISIBLE);
        int pad = dp(getContext(), value ? 8 : 10);
        setPadding(pad, pad, pad, pad);
        updateInfo();
    }

    void load(Uri u) {
        release();
        uri = u;
        track = null;
        name = displayName(u);
        platter.setCover(name);
        analysis = null;
        tempoMul = 1.0;
        tempo.setProgress(100 - tempoMin);
        userVolume = 1.0f;
        autoGain = 1.0f;
        volume.setProgress(100);
        player = new MediaPlayer();
        try {
            player.setDataSource(host.activity(), u);
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                public void onPrepared(MediaPlayer mp) {
                    applyTempo(tempo.getProgress() + tempoMin);
                    applyGain(host.crossPos());
                    applyFx();
                    updateInfo();
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer mp) {
                    play.setText("PLAY");
                    wave.setProgress(0f);
                }
            });
            player.prepareAsync();
            updateInfo();
            host.status(name + " cargada en deck " + id + ".");
            host.onDeckChanged(this);
        } catch (Exception e) {
            release();
            host.toast("No se pudo cargar: " + e.getMessage());
        }
    }

    /** Carga una pista de la biblioteca y aplica su análisis si ya está listo. */
    void load(Track t) {
        if (t == null) return;
        load(t.uri);
        track = t;
        name = t.name;
        platter.setCover(name);
        if (t.analysis != null) setAnalysis(t.analysis);
        updateInfo();
    }

    Track currentTrack() {
        return track;
    }

    void setAnalysis(AudioAnalyzer.Result result) {
        analysis = result;
        if (track != null && result != null) track.analysis = result;
        updateInfo();
        if (result != null) {
            wave.setData(result.envelope);
            wave.setBeatGrid(result.bpm, result.durationSec);
            // setDropMark espera segundos; la onda ya conoce la duración.
            wave.setDropMark(result.durationSec > 0 ? (float) result.dropSec : -1f);
        }
    }

    private void togglePlay() {
        if (player == null) {
            host.toast("Carga una pista primero");
            return;
        }
        try {
            if (player.isPlaying()) {
                player.pause();
                play.setText("PLAY");
            } else {
                player.start();
                play.setText("PAUSA");
            }
        } catch (Exception e) {
            host.toast("No se pudo reproducir");
        }
    }

    void seek(double seconds) {
        if (player == null) return;
        try {
            int ms = (int) Math.max(0, Math.min(player.getDuration(), seconds * 1000));
            player.seekTo(ms);
        } catch (Exception ignored) {
        }
    }

    void applyTempo(int pct) {
        tempoMul = pct / 100.0;
        if (player == null) return;
        try {
            PlaybackParams pp = player.getPlaybackParams();
            pp.setSpeed((float) tempoMul);
            pp.setPitch((float) tempoMul);
            player.setPlaybackParams(pp);
        } catch (Exception ignored) {
        }
    }

    void setMasterGain(int pct) {
        masterGain = Math.max(0f, Math.min(1f, pct / 100f));
        applyGain(host.crossPos());
    }

    void setUserVolume(int pct) {
        userVolume = Math.max(0f, Math.min(1f, pct / 100f));
        applyGain(host.crossPos());
    }

    void applyGain(float cross) {
        float t = Math.max(0f, Math.min(1f, cross));
        boolean a = "A".equals(id);
        double g;
        switch (host.crossCurve()) {
            case 1: // lineal
                g = a ? 1.0 - t : t;
                break;
            case 2: // corte
                g = a ? (t < 0.5f ? 1.0 : 0.0) : (t >= 0.5f ? 1.0 : 0.0);
                break;
            default: // energía constante
                g = a ? Math.cos(t * Math.PI / 2.0) : Math.sin(t * Math.PI / 2.0);
                break;
        }
        mixGain = (float) g;
        if (player == null) return;
        try {
            float v = Math.max(0f, Math.min(1f,
                    userVolume * mixGain * autoGain * masterGain));
            player.setVolume(v, v);
        } catch (Exception ignored) {
        }
    }

    double currentBpm() {
        return analysis == null ? 0 : analysis.bpm * tempoMul;
    }

    double baseBpm() {
        return analysis == null ? 0 : analysis.bpm;
    }

    double energy() {
        return analysis == null ? 0 : analysis.linearEnergy();
    }

    int tempoPercent() {
        return tempo.getProgress() + tempoMin;
    }

    int tempoMin() { return tempoMin; }

    int tempoMax() { return tempoMax; }

    boolean isPlaying() {
        try {
            return player != null && player.isPlaying();
        } catch (Exception ignored) {
            return false;
        }
    }

    double positionSec() {
        try {
            return player == null ? 0 : player.getCurrentPosition() / 1000.0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    double durationSec() {
        if (analysis != null && analysis.durationSec > 0) return analysis.durationSec;
        try {
            return player == null ? 0 : player.getDuration() / 1000.0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    void play() {
        if (player == null) return;
        try {
            if (!player.isPlaying()) {
                player.start();
                play.setText("PAUSA");
            }
        } catch (Exception ignored) {
        }
    }

    void pause() {
        if (player == null) return;
        try {
            if (player.isPlaying()) player.pause();
        } catch (Exception ignored) {
        }
        play.setText("PLAY");
    }

    void setTempoPercent(int pct) {
        int value = Math.max(tempoMin, Math.min(tempoMax, pct));
        tempo.setProgress(value - tempoMin);
        applyTempo(value);
    }

    /** Cambia el rango en caliente conservando el porcentaje que sonaba. */
    void setTempoRange(int min, int max) {
        int current = tempoPercent();
        tempoMin = Math.max(20, Math.min(190, min));
        tempoMax = Math.max(tempoMin + 1, Math.min(200, max));
        tempo.setMax(tempoMax - tempoMin);
        setTempoPercent(current);
        tempoLabel.setText("Tempo " + tempoMin + "–" + tempoMax + "%");
    }

    /** Ganancia adicional usada por los estilos del Automix. */
    void setAutoGain(float value) {
        autoGain = Math.max(0f, Math.min(1.6f, value));
        applyGain(host.crossPos());
    }

    void setAutomixRange(float start, float end, float transition) {
        wave.setMarkers(start, end, transition);
    }

    /** Botón SET: marca el punto de inicio manual sobre la onda. */
    void setCueSec(double sec) {
        cueSec = Math.max(0, sec);
        double d = durationSec();
        if (d > 0 && cueSec <= d) {
            wave.setMarkers((float) (cueSec / d), -1f, -1f);
        }
    }

    double cueSec() { return cueSec; }

    /** Efectos propios apoyados en los AudioEffect públicos de Android. */
    void setFx(String type, boolean on) {
        if ("BASS".equals(type)) fxBass = on;
        else if ("EQ".equals(type)) fxEq = on;
        else if ("REVERB".equals(type)) fxReverb = on;
        applyFx();
    }

    boolean isFx(String type) {
        if ("BASS".equals(type)) return fxBass;
        if ("EQ".equals(type)) return fxEq;
        if ("REVERB".equals(type)) return fxReverb;
        return false;
    }

    private void applyFx() {
        if (player == null) return;
        final int session;
        try {
            session = player.getAudioSessionId();
        } catch (Exception ignored) {
            return;
        }
        if (session == 0) return;
        try {
            if (fxBass) {
                if (bassBoost == null) bassBoost = new BassBoost(0, session);
                bassBoost.setStrength((short) 800);
                bassBoost.setEnabled(true);
            } else if (bassBoost != null) {
                bassBoost.setEnabled(false);
            }
            if (fxEq) {
                if (equalizer == null) equalizer = new Equalizer(0, session);
                if (equalizer.getNumberOfPresets() > 3) equalizer.usePreset((short) 3);
                equalizer.setEnabled(true);
            } else if (equalizer != null) {
                equalizer.setEnabled(false);
            }
            if (fxReverb) {
                if (reverb == null) reverb = new PresetReverb(0, session);
                reverb.setPreset(PresetReverb.PRESET_LARGEHALL);
                reverb.setEnabled(true);
            } else if (reverb != null) {
                reverb.setEnabled(false);
            }
        } catch (Exception ignored) {
            // El dispositivo puede no soportar algun efecto; el audio sigue sonando.
        }
    }

    void updateInfo() {
        double base = analysis == null ? 0 : analysis.bpm;
        double bpmNow = base * tempoMul;
        String bpm = bpmNow > 0 ? String.format("%.1f", bpmNow) : "--";
        String pitch = String.format("%+d%%", tempoPercent() - 100);
        double d = durationSec();
        String dur = d > 0 ? String.format("%02d:%02d", (int) d / 60, (int) d % 60) : "--:--";
        double left = d > 0 ? Math.max(0, d - positionSec()) : 0;
        String remain = d > 0 ? String.format("-%02d:%02d", (int) left / 60, (int) left % 60) : "";
        if (compact) {
            // Ancho de media pantalla: nombre, BPM con decimal, pitch y restante.
            info.setText(name + "  ·  " + bpm + " BPM  ·  " + pitch + "  ·  " + remain);
        } else {
            info.setText(name + "  ·  BPM " + bpm + "  ·  " + pitch + "  ·  " + dur);
        }
        metaOverlay.setText(name + (remain.isEmpty() ? "" : "\n" + remain));
    }

    void refresh() {
        if (player == null) return;
        try {
            int dur = player.getDuration();
            if (dur > 0) {
                float pos = (float) player.getCurrentPosition() / dur;
                wave.setProgress(pos);
                platter.setSpin(pos * 1440f);
            }
        } catch (Exception ignored) {
        }
        if (analysis != null && wave.getDataLength() == 0) wave.setData(analysis.envelope);
        // BPM, pitch y tiempo restante deben seguir al reloj, no solo al cargar.
        updateInfo();
    }

    void release() {
        if (player != null) {
            try {
                if (player.isPlaying()) player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
        if (bassBoost != null) { try { bassBoost.release(); } catch (Exception ignored) { } bassBoost = null; }
        if (equalizer != null) { try { equalizer.release(); } catch (Exception ignored) { } equalizer = null; }
        if (reverb != null) { try { reverb.release(); } catch (Exception ignored) { } reverb = null; }
        wave.setData(null);
        wave.setProgress(0f);
        wave.setBeatGrid(0, 0);
        wave.setDropMark(-1f);
        wave.setMarkers(-1f, -1f, -1f);
        autoGain = 1.0f;
        cueSec = -1;
        metaOverlay.setText("");
        play.setText("PLAY");
    }

    private String displayName(Uri u) {
        String value = u.getLastPathSegment();
        ContentResolver cr = host.activity().getContentResolver();
        Cursor c = cr.query(u, null, null, null, null);
        if (c != null) {
            try {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    String v = c.getString(idx);
                    if (v != null && !v.isEmpty()) value = v;
                }
            } finally {
                c.close();
            }
        }
        return value == null ? "pista" : value;
    }

    private static TextView text(Context c, String value, int color, float size) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextColor(color);
        tv.setTextSize(size);
        return tv;
    }

    private static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private static int dp(Context c, int value) {
        return (int) (value * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static LinearLayout.LayoutParams matchWidth(Context c) {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams weight(Context c) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        public void onProgressChanged(SeekBar s, int p, boolean fromUser) { }
        public void onStartTrackingTouch(SeekBar s) { }
        public void onStopTrackingTouch(SeekBar s) { }
    }
}
