package com.neuromix.ai;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaTimestamp;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.PresetReverb;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Handler;
import android.util.Log;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;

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
        void onTrackEnded(DeckView deck);
        /** La pista no se pudo abrir ni por MediaPlayer ni por el motor propio. */
        void onTrackMissing(DeckView deck, Track track);
    }

    final String id;
    private final Host host;
    private final int requestCode;

    /** Preferencias de hot cues; una clave por URI de pista. */
    private static final String PREF_CUES = "neuromix_hotcues";

    private final LinearLayout header;
    private final TextView title;
    private final TextView info;
    private final WaveformView wave;
    private final PlatterView platter;
    private final Button play;
    final SeekBar tempo;
    private final SeekBar volume;
    private final LinearLayout tempoRow;
    private final TextView volumeLabel;
    private final TextView tempoLabel;
    private final Button syncBtn;
    private final Button setBtn;
    private final Button cueBtn;
    private final Button keyBtn;
    private final LinearLayout jumpRow;
    private final Button jumpMinus;
    private final Button jumpSizeBtn;
    private final Button jumpPlus;
    private final Button quantizeBtn;
    private final Button[] cuePads = new Button[HotCues.SLOTS];
    private final HotCues cues = new HotCues();
    private final Button loopInBtn;
    private final Button loopOutBtn;
    private final Button loopSizeBtn;
    private final Button loopToggleBtn;
    private int jumpSize = 4;
    private boolean quantize = true;
    /** Division del quantize en beats: 0,25 (1/4), 0,5 (1/2), 1 o 4 (compas). */
    private double quantizeBeats = 1.0;
    private int loopBeats = 4;
    private double loopInSec = -1;
    private double loopOutSec = -1;
    private boolean loopActive;
    private boolean loopPollRunning;
    private double cueSec = -1;
    private int tempoMin = 70;
    private int tempoMax = 130;

    MediaPlayer player;
    /** Motor propio compartido con el otro deck. Null hasta que MainActivity lo crea. */
    MixEngine engine;
    /** PCM decodificado de esta pista; null mientras decodifica o si falló. */
    private PcmTrack pcm;
    /** true cuando el sonido sale del motor propio y no del MediaPlayer. */
    private boolean usingEngine;
    /** El usuario puede volver al reproductor de Android desde Ajustes. */
    private boolean ownEngine = true;
    /** La primera vez que arranca el motor hay que heredar la posición del MediaPlayer. */
    private boolean engineSynced;
    /** Cruce de ganancias en marcha entre el MediaPlayer y el motor. */
    private volatile boolean handoverActive;
    /** Latencia del reproductor medida al empezar el relevo (s). */
    private double handoverPlayerLat = PLAYER_LAT_FALLBACK;
    Uri uri;
    Track track;
    String name = "sin pista";
    AudioAnalyzer.Result analysis;
    /** Mapa de secciones de la pasada profunda (null si no hay). */
    Sections.Section[] sections;
    double tempoMul = 1.0;
    float userVolume = 1.0f;
    /** Ganancia global (Volumen Principal). Se multiplica, no pisa el fader del deck. */
    float masterGain = 1.0f;
    float mixGain = 1.0f;
    float autoGain = 1.0f;
    boolean autoGainEnabled = true;
    boolean limiterEnabled = true;
    boolean monoOutput = false;
    float outputMargin = 1.0f; // 1.0 = sin margen, 0.5 = -6 dB, etc.
    boolean eqTypeIsolator = false;
    boolean keyLock = true; // djay: key lock activo por defecto
    int filterResonance = 2; // 0=Bajo, 1=Medio, 2=Alto
    /** EQ de 3 bandas en dB; 0 = plano. Lo mueve también el Automix. */
    private final int[] eqBands = new int[3];
    private boolean filterOn;
    private int filterStrength;
    private boolean compact;
    /** Estado del MediaPlayer: true tras onPrepared (prepareAsync terminó). */
    private boolean prepared;
    /** play() pedido mientras prepareAsync sigue en curso: arranca en onPrepared. */
    private boolean pendingPlay;
    /** seek() pedido antes de preparar: se aplica en onPrepared. */
    private double pendingSeek = -1;
    private long playDelayMs = 0; // djay default: 0.0 s
    private long pauseDelayMs = 600; // djay default: 0.6 s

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

        int savedJump = host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .getInt("beat_jump_size", 4);
        if (savedJump == 1 || savedJump == 2 || savedJump == 4 || savedJump == 8 || savedJump == 16) {
            jumpSize = savedJump;
        }
        quantize = host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .getBoolean("beat_quantize", true);
        int savedQuarters = host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .getInt("beat_quant_div_q", 4);
        if (savedQuarters == 1) quantizeBeats = 0.25;
        else if (savedQuarters == 2) quantizeBeats = 0.5;
        else if (savedQuarters == 16) quantizeBeats = 4.0;
        else quantizeBeats = 1.0;
        int savedLoop = host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .getInt("loop_beats", 4);
        if (savedLoop == 1 || savedLoop == 2 || savedLoop == 4 || savedLoop == 8
                || savedLoop == 16 || savedLoop == 32) {
            loopBeats = savedLoop;
        }

        Palette p = host.palette();
        setOrientation(VERTICAL);

        // Cabecera tipo consola: título, tiempo/BPM y onda. Tocar = cargar pista.
        header = new LinearLayout(ctx);
        header.setOrientation(VERTICAL);
        header.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
        header.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.requestTrack(requestCode); }
        });
        title = text(ctx, "Toca para cargar", p.text, 14);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(title, matchWidth(ctx));
        info = text(ctx, "-- BPM  ·  --:--", p.muted, 11);
        info.setMaxLines(1);
        info.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(info, matchWidth(ctx));
        wave = new WaveformView(ctx);
        header.addView(wave, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 40)));
        addView(header, matchWidth(ctx));

        platter = new PlatterView(ctx, p);
        platter.setLetter("A".equals(id) ? "1" : "2");
        platter.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { host.requestTrack(requestCode); }
        });
        addView(platter, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 164)));

        syncBtn = consoleButton(ctx, "SYNC", new OnClickListener() {
            public void onClick(View v) { host.onSyncDeck(DeckView.this); }
        });
        addView(syncBtn, buttonParams(ctx, LinearLayout.LayoutParams.MATCH_PARENT, 0));

        LinearLayout cueRow = row(ctx);
        setBtn = consoleButton(ctx, "SET", new OnClickListener() {
            public void onClick(View v) { host.onSetCue(DeckView.this); }
        });
        cueBtn = consoleButton(ctx, "CUE", new OnClickListener() {
            public void onClick(View v) { seek(Math.max(0, cueSec)); }
        });
        cueRow.addView(setBtn, buttonParams(ctx, 0, 1f));
        cueRow.addView(cueBtn, buttonParams(ctx, 0, 1f));
        keyBtn = consoleButton(ctx, "KEY ON", new OnClickListener() {
            public void onClick(View v) { setKeyLock(!keyLock); }
        });
        cueRow.addView(keyBtn, buttonParams(ctx, 0, 1f));
        addView(cueRow, matchWidth(ctx));

        // Beat jump: tamano ciclable + quantize, como los dos botones de salto
        // del original pero con el tamano a la vista.
        jumpRow = row(ctx);
        jumpMinus = smallButton(ctx, "−" + jumpSize, new OnClickListener() {
            public void onClick(View v) { jumpByBeats(-jumpSize); }
        });
        jumpSizeBtn = smallButton(ctx, jumpLabel(), new OnClickListener() {
            public void onClick(View v) { cycleJumpSize(); }
        });
        jumpPlus = smallButton(ctx, "+" + jumpSize, new OnClickListener() {
            public void onClick(View v) { jumpByBeats(jumpSize); }
        });
        quantizeBtn = smallButton(ctx, quantizeLabel(), new OnClickListener() {
            public void onClick(View v) { toggleQuantize(); }
        });
        // Mantener pulsado cambia la division: 1/4, 1/2, 1 beat o 1 compas.
        quantizeBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                cycleQuantizeBeats();
                return true;
            }
        });
        jumpRow.addView(jumpMinus, jumpParams(ctx, 1f));
        jumpRow.addView(jumpSizeBtn, jumpParams(ctx, 1.25f));
        jumpRow.addView(jumpPlus, jumpParams(ctx, 1f));
        jumpRow.addView(quantizeBtn, jumpParams(ctx, 0.9f));
        addView(jumpRow);

        // Hot cues: ocho pads. Toque en vacio = guardar; en ocupado = saltar;
        // mantener pulsado = borrar.
        LinearLayout padRow = row(ctx);
        for (int i = 0; i < HotCues.SLOTS; i++) {
            final int index = i;
            Button pad = smallButton(ctx, String.valueOf(i + 1), new OnClickListener() {
                public void onClick(View v) { onHotCue(index); }
            });
            pad.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    clearHotCue(index);
                    return true;
                }
            });
            cuePads[i] = pad;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(ctx, 34), 1f);
            lp.setMargins(dp(ctx, 1), dp(ctx, 1), dp(ctx, 1), dp(ctx, 4));
            padRow.addView(pad, lp);
        }
        addView(padRow);
        refreshCuePads();

        // Loop manual + auto-loop. IN y OUT marcan el bucle; el boton central
        // cicla el tamano del auto-loop y el de la derecha lo enciende o apaga.
        LinearLayout loopRow = row(ctx);
        loopInBtn = smallButton(ctx, "IN", new OnClickListener() {
            public void onClick(View v) { setLoopIn(); }
        });
        loopOutBtn = smallButton(ctx, "OUT", new OnClickListener() {
            public void onClick(View v) { setLoopOut(); }
        });
        loopSizeBtn = smallButton(ctx, loopLabel(), new OnClickListener() {
            public void onClick(View v) { cycleLoopSize(); }
        });
        loopToggleBtn = smallButton(ctx, "LOOP", new OnClickListener() {
            public void onClick(View v) { toggleLoop(); }
        });
        loopRow.addView(loopInBtn, jumpParams(ctx, 0.8f));
        loopRow.addView(loopOutBtn, jumpParams(ctx, 0.8f));
        loopRow.addView(loopSizeBtn, jumpParams(ctx, 1f));
        loopRow.addView(loopToggleBtn, jumpParams(ctx, 1.1f));
        addView(loopRow);

        // El PLAY vive en la barra inferior, a un lado del crossfader.
        play = new Button(ctx);
        play.setAllCaps(false);
        play.setTextSize(18f);
        play.setPadding(0, 0, 0, 0);
        play.setStateListAnimator(null);
        play.setOnClickListener(new OnClickListener() {
            public void onClick(View v) { togglePlay(); }
        });
        showPlaying(false);

        tempoRow = row(ctx);
        tempoLabel = text(ctx, "Tempo " + tempoMin + "–" + tempoMax + "%", p.muted, 11);
        tempoLabel.setMaxLines(1);
        tempoLabel.setEllipsize(TextUtils.TruncateAt.END);
        tempoLabel.setLayoutParams(weight(ctx));
        tempoRow.addView(tempoLabel, jumpParams(ctx, 2.2f));
        tempoRow.addView(smallButton(ctx, "−", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(tempoPercent() - 1); }
        }), jumpParams(ctx, 0.6f));
        tempoRow.addView(smallButton(ctx, "+", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(tempoPercent() + 1); }
        }), jumpParams(ctx, 0.6f));
        tempoRow.addView(smallButton(ctx, "100", new OnClickListener() {
            public void onClick(View v) { setTempoPercent(100); }
        }), jumpParams(ctx, 0.8f));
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

    Button playButton() {
        return play;
    }

    private void showPlaying(boolean playing) {
        // \uFE0E fuerza el glifo de texto (sin emoji de color).
        play.setText(playing ? "❚❚" : "▶\uFE0E");
        play.setContentDescription((playing ? "Pausar deck " : "Reproducir deck ") + id);
    }

    private Button consoleButton(Context ctx, String label, OnClickListener listener) {
        Button b = new Button(ctx);
        b.setText(label);
        b.setTextSize(12f);
        b.setTypeface(null, android.graphics.Typeface.BOLD);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setOnClickListener(listener);
        return b;
    }

    private static LinearLayout.LayoutParams buttonParams(Context ctx, int width, float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, dp(ctx, 40), w);
        p.setMargins(dp(ctx, 2), dp(ctx, 3), dp(ctx, 2), dp(ctx, 3));
        return p;
    }

    /** Fila de beat jump: baja, compacta y con el mismo peso para los cuatro. */
    private static LinearLayout.LayoutParams jumpParams(Context ctx, float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(ctx, 32), w);
        p.setMargins(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 4));
        return p;
    }

    void applyTheme(Palette p) {
        int accent = p.accent(id);
        header.setBackground(box(getContext(), p.header, p.header, 10));
        info.setTextColor(p.muted);
        for (Button b : new Button[]{syncBtn, setBtn, cueBtn}) {
            b.setBackground(box(getContext(), p.control, p.rim, 8));
            b.setTextColor(p.text);
        }
        GradientDrawable round = box(getContext(), p.control, p.rim, 40);
        round.setShape(GradientDrawable.OVAL);
        play.setBackground(round);
        play.setTextColor(p.text);
        wave.setColors(accent, p.line, p.text, p.highlight,
                android.graphics.Color.argb(18, 255, 255, 255));
        platter.setAccent(accent);
        if (quantizeBtn != null) {
            quantizeBtn.setTextColor(quantize ? p.text : p.muted);
            quantizeBtn.setBackground(box(getContext(),
                    quantize ? p.control : Color.argb(24, 255, 255, 255),
                    quantize ? accent : p.rim, 6));
        }
        refreshQuantizeUi();
        refreshCuePads();
        refreshLoopUi();
    }

    // ------------------------------------------------------------- hot cues

    private void refreshCuePads() {
        Palette p = host.palette();
        if (p == null) return;
        int accent = p.accent(id);
        for (int i = 0; i < HotCues.SLOTS && i < cuePads.length; i++) {
            Button pad = cuePads[i];
            if (pad == null) continue;
            boolean set = cues.isSet(i);
            pad.setText(set ? String.valueOf(i + 1) : "+" + (i + 1));
            pad.setTextColor(set ? p.text : p.muted);
            pad.setBackground(box(getContext(),
                    set ? p.control : Color.argb(20, 255, 255, 255),
                    set ? accent : p.rim, 6));
        }
        refreshWaveMarks();
    }

    /** Pinta en la onda los hot cues fijados y la zona del loop. */
    private void refreshWaveMarks() {
        double d = durationSec();
        if (d <= 0) {
            wave.setHotCues(null);
            wave.setLoopRange(-1f, -1f);
            return;
        }
        float[] fracs = new float[cues.count()];
        int n = 0;
        for (int i = 0; i < HotCues.SLOTS; i++) {
            if (cues.isSet(i)) fracs[n++] = (float) (cues.get(i) / d);
        }
        wave.setHotCues(fracs);
        if (loopActive && loopOutSec > loopInSec) {
            wave.setLoopRange((float) (loopInSec / d), (float) (loopOutSec / d));
        } else {
            wave.setLoopRange(-1f, -1f);
        }
    }

    private void onHotCue(int index) {
        if (cues.isSet(index)) {
            seek(cues.get(index));
            host.status("Deck " + id + " · cue " + (index + 1) + " en "
                    + clock(cues.get(index)));
            Log.d("NeuroMix", "hotcue deck=" + id + " index=" + index
                    + " seek=" + round3(cues.get(index)));
            return;
        }
        double sec = quantizedSec(audibleSec());
        if (!cues.set(index, sec) || (durationSec() > 0 && sec > durationSec())) {
            cues.clear(index);
            host.toast("Ese pad no se puede guardar aqui");
            return;
        }
        refreshCuePads();
        saveHotCues();
        host.status("Deck " + id + " · cue " + (index + 1) + " guardado en " + clock(sec)
                + (quantize && grid() != null ? " · cuantizado" : ""));
        Log.d("NeuroMix", "hotcue deck=" + id + " index=" + index
                + " saved=" + round3(sec) + " q=" + quantize
                + " step=" + round3(quantizeBeats)
                + " grid=" + (grid() == null ? "null" : round3(grid().firstBeat))
                + " raw=" + round3(audibleSec()));
    }

    private void clearHotCue(int index) {
        if (!cues.isSet(index)) return;
        cues.clear(index);
        refreshCuePads();
        saveHotCues();
        host.status("Deck " + id + " · cue " + (index + 1) + " borrado");
    }

    private static String cuePrefsKey(Uri u) {
        return u == null ? "" : "cues:" + u.toString();
    }

    private void loadHotCues(Uri u) {
        cues.clearAll();
        String key = cuePrefsKey(u);
        if (key.isEmpty()) return;
        String raw = host.activity()
                .getSharedPreferences(PREF_CUES, Context.MODE_PRIVATE)
                .getString(key, "");
        HotCues saved = HotCues.decode(raw);
        for (int i = 0; i < HotCues.SLOTS; i++) {
            if (saved.isSet(i)) cues.set(i, saved.get(i));
        }
        refreshCuePads();
    }

    private void saveHotCues() {
        String key = cuePrefsKey(uri);
        if (key.isEmpty()) return;
        String raw = cues.encode();
        android.content.SharedPreferences.Editor ed = host.activity()
                .getSharedPreferences(PREF_CUES, Context.MODE_PRIVATE).edit();
        if (raw.isEmpty()) ed.remove(key);
        else ed.putString(key, raw);
        ed.apply();
    }

    /** Segundos de un hot cue, o -1 si el pad esta libre. */
    double hotCueSec(int i) {
        return cues.get(i);
    }

    private static String clock(double sec) {
        if (Double.isNaN(sec) || Double.isInfinite(sec) || sec < 0) sec = 0;
        int total = (int) Math.round(sec);
        int m = total / 60;
        int s = total % 60;
        return (m < 10 ? "0" : "") + m + ":" + (s < 10 ? "0" : "") + s;
    }

    // ---------------------------------------------------------------- loops

    private String loopLabel() {
        return loopBeats + "B";
    }

    private void refreshLoopUi() {
        Palette p = host.palette();
        if (p == null || loopToggleBtn == null) return;
        int accent = p.accent(id);
        loopToggleBtn.setText(loopActive ? "LOOP ON" : "LOOP");
        loopToggleBtn.setTextColor(loopActive ? p.text : p.muted);
        loopToggleBtn.setBackground(box(getContext(),
                loopActive ? p.control : Color.argb(20, 255, 255, 255),
                loopActive ? accent : p.rim, 6));
        boolean armed = loopInSec >= 0;
        loopInBtn.setTextColor(armed ? p.text : p.muted);
        loopInBtn.setBackground(box(getContext(),
                armed ? p.control : Color.argb(20, 255, 255, 255),
                armed ? accent : p.rim, 6));
        loopOutBtn.setTextColor(loopOutSec > loopInSec ? p.text : p.muted);
        refreshWaveMarks();
    }

    private double loopLengthBeats() {
        double bpm = currentBpm();
        if (bpm <= 0) return 0;
        return 60.0 / bpm;
    }

    /** Marca el inicio del bucle donde esta el playhead audible (cuantizado). */
    void setLoopIn() {
        if (grid() == null) {
            host.toast("Analiza la pista para usar loops por beat");
            return;
        }
        loopInSec = Math.max(0, quantizedSec(audibleSec()));
        loopOutSec = -1;
        loopActive = false;
        engineSetLoop();
        refreshLoopUi();
        host.status("Deck " + id + " · loop IN en " + clock(loopInSec));
        Log.d("NeuroMix", "loop deck=" + id + " in=" + round3(loopInSec));
    }

    /** Marca el final (y activa). Sin IN previo, calcula el tamano elegido. */
    void setLoopOut() {
        if (grid() == null) {
            host.toast("Analiza la pista para usar loops por beat");
            return;
        }
        double out = quantizedSec(audibleSec());
        double beat = loopLengthBeats();
        if (!(beat > 0)) return;
        if (loopInSec < 0) loopInSec = Math.max(0, out - beat * loopBeats);
        if (out <= loopInSec + beat * 0.25) {
            // OUT antes que IN: se toma el tamano elegido desde IN.
            out = loopInSec + beat * loopBeats;
        }
        double dur = durationSec();
        if (dur > 0 && out > dur) out = dur;
        if (out <= loopInSec + 0.02) {
            host.toast("Ese loop es demasiado corto");
            return;
        }
        loopOutSec = out;
        loopActive = true;
        engineSetLoop();
        startLoopPollIfNeeded();
        refreshLoopUi();
        host.status("Deck " + id + " · loop " + clock(loopInSec) + " → " + clock(loopOutSec)
                + " (" + round3(loopOutSec - loopInSec) + " s)");
        Log.d("NeuroMix", "loop deck=" + id + " in=" + round3(loopInSec)
                + " out=" + round3(loopOutSec) + " active=" + loopActive);
    }

    /** Auto-loop del tamano elegido desde el beat actual. */
    void toggleLoop() {
        if (loopActive) {
            stopLoop("loop apagado");
            return;
        }
        if (grid() == null) {
            host.toast("Analiza la pista para usar loops por beat");
            return;
        }
        double beat = loopLengthBeats();
        if (!(beat > 0)) return;
        loopInSec = Math.max(0, quantizedSec(audibleSec()));
        loopOutSec = loopInSec + beat * loopBeats;
        double dur = durationSec();
        if (dur > 0 && loopOutSec > dur) {
            loopOutSec = dur;
            loopInSec = Math.max(0, loopOutSec - beat * loopBeats);
        }
        loopActive = true;
        engineSetLoop();
        startLoopPollIfNeeded();
        refreshLoopUi();
        host.status("Deck " + id + " · loop de " + loopBeats + " beats");
        Log.d("NeuroMix", "loop deck=" + id + " auto beats=" + loopBeats
                + " in=" + round3(loopInSec) + " out=" + round3(loopOutSec));
    }

    private void stopLoop(String message) {
        loopActive = false;
        engineSetLoop();
        refreshLoopUi();
        if (message != null) host.status("Deck " + id + " · " + message);
    }

    void clearLoop() {
        loopInSec = -1;
        loopOutSec = -1;
        stopLoop("loop borrado");
    }

    private void cycleLoopSize() {
        if (loopBeats == 1) loopBeats = 2;
        else if (loopBeats == 2) loopBeats = 4;
        else if (loopBeats == 4) loopBeats = 8;
        else if (loopBeats == 8) loopBeats = 16;
        else if (loopBeats == 16) loopBeats = 32;
        else loopBeats = 1;
        loopSizeBtn.setText(loopLabel());
        host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .edit().putInt("loop_beats", loopBeats).apply();
        if (loopActive) {
            // Un loop activo se recoloca al nuevo tamano.
            toggleLoop();
            toggleLoop();
        }
    }

    /** Aplica (o quita) el bucle en el motor propio; con MediaPlayer, poll. */
    private void engineSetLoop() {
        if (engine == null) return;
        if (loopActive && loopOutSec > loopInSec) {
            engine.setLoop(engineSlot(), loopInSec, loopOutSec);
        } else {
            engine.clearLoop(engineSlot());
        }
    }

    private boolean usesEngineAudio() {
        return usingEngine && engine != null && pcm != null;
    }

    private void startLoopPollIfNeeded() {
        if (loopPollRunning || !loopActive || usesEngineAudio()) return;
        loopPollRunning = true;
        host.handler().post(loopPoll);
    }

    /** Plan B: con el MediaPlayer no hay bucle por muestra, se vigila a 20 ms. */
    private final Runnable loopPoll = new Runnable() {
        public void run() {
            if (!loopActive) {
                loopPollRunning = false;
                return;
            }
            if (usesEngineAudio()) {
                loopPollRunning = false;
                engineSetLoop();
                return;
            }
            if (loopOutSec > loopInSec && audibleSec() >= loopOutSec - 0.01) {
                seek(loopInSec);
            }
            host.handler().postDelayed(this, 20);
        }
    };

    private static GradientDrawable box(Context c, int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setStroke(dp(c, 1), stroke);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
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

    /** Compacto = consola STARTER; el detalle añade tempo, volumen y onda grande. */
    void setCompact(boolean value) {
        compact = value;
        int vis = value ? GONE : VISIBLE;
        tempoRow.setVisibility(vis);
        tempo.setVisibility(vis);
        volumeLabel.setVisibility(vis);
        volume.setVisibility(vis);
        wave.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(getContext(), value ? 40 : 64)));
        updateInfo();
    }

    /** Engancha el motor de mezcla compartido (lo crea MainActivity). */
    void setEngine(MixEngine e) {
        engine = e;
        if (e != null && pcm != null) e.setPcm(engineSlot(), pcm);
        if (e != null) {
            e.setStep(engineSlot(), tempoMul);
            e.setGain(engineSlot(), targetGain());
        }
        if (loopActive) engineSetLoop();
    }

    /** Ajuste del usuario: motor propio o reproductor de Android. */
    void setOwnEngine(boolean on) {
        ownEngine = on;
        if (!on && usingEngine) {
            // Volver al MediaPlayer sin dejar dos fuentes sonando.
            double pos = engine == null ? 0 : engine.positionSec(engineSlot());
            if (engine != null) engine.pause(engineSlot());
            usingEngine = false;
            if (player != null) {
                try {
                    seek(pos);
                    player.start();
                } catch (Exception ignored) {
                }
            }
        }
        if (loopActive) {
            if (on) engineSetLoop();
            else startLoopPollIfNeeded();
        }
        updateInfo();
    }

    private int engineSlot() {
        return "B".equals(id) ? 1 : 0;
    }

    private boolean canUseEngine() {
        return ownEngine && engine != null && engine.available() && pcm != null;
    }

    /**
     * Ganancia del deck antes del master. El margen de salida y el limitador
     * NO van aquí: se aplican una sola vez sobre la mezcla, en {@link MixEngine}.
     */
    private float targetGain() {
        return Math.max(0f, Math.min(1.6f,
                userVolume * mixGain * (autoGainEnabled ? autoGain : 1.0f) * masterGain));
    }

    /**
     * Volumen para el MediaPlayer: no tiene bus master propio, así que el margen
     * se aplica aquí. Android recorta a 1, de modo que el +3/+6 dB solo tiene
     * efecto real por el motor (el camino normal).
     */
    private float playerGain() {
        return Math.max(0f, Math.min(1f, targetGain() * outputMargin));
    }

    /**
     * Decodifica la pista a PCM en segundo plano mientras el MediaPlayer sigue
     * preparándose. Si falla, el deck se queda con el reproductor de Android.
     */
    private void startDecode(final Uri u) {
        final Context ctx = getContext();
        final File file = PcmDecoder.fileFor(ctx, u);
        // Si la pista ya está en la caché (el Automix deja decodificada la
        // siguiente), no hace falta hilo: el motor queda listo antes de que
        // llegue el play y no hay que relevar nada del reproductor.
        if (PcmDecoder.readMeta(file) != null) {
            PcmTrack ready = PcmTrack.open(file);
            if (ready != null) {
                Log.d("NeuroMix", "decode " + id + " ok=true cache sec="
                        + (int) ready.durationSec());
                onDecoded(u, ready);
                return;
            }
        }
        Thread t = new Thread(new Runnable() {
            public void run() {
                boolean ok = PcmDecoder.decode(ctx, u, file, null, null);
                final PcmTrack decoded = ok ? PcmTrack.open(file) : null;
                host.handler().post(new Runnable() {
                    public void run() {
                        onDecoded(u, decoded);
                    }
                });
            }
        }, "nmx-decode-" + id + "-" + (System.currentTimeMillis() % 100000));
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** El PCM ya está listo: se lo queda el deck y, si ya sonaba, pasa al motor. */
    private void onDecoded(Uri u, PcmTrack decoded) {
        if (uri != u) return; // se cargó otra pista mientras decodificaba
        pcm = decoded;
        engineSynced = false;
        if (decoded != null) {
            decoded.setKeyLock(keyLock);
            pushFx(decoded);
        }
        if (engine != null) engine.setPcm(engineSlot(), decoded);
        if (loopActive) engineSetLoop();
        Log.d("NeuroMix", "decode " + id + " ok=" + (decoded != null)
                + (decoded == null ? "" : " sec=" + (int) decoded.durationSec()));
        // Si se le dio play antes de terminar de decodificar, el audio salio por
        // el MediaPlayer y ahi el FX va por los AudioEffect del sistema. Al
        // quedar listo el motor se pasa la posicion y se sigue por el, para que
        // el FX sea el mismo que el de la cadena propia.
        if (decoded != null && ownEngine && engine.available()
                && !usingEngine && player != null && prepared) {
            boolean playing;
            int pos;
            try {
                playing = player.isPlaying();
                pos = player.getCurrentPosition();
            } catch (Exception e) {
                playing = false;
                pos = 0;
            }
            if (playing) {
                int slot = engineSlot();
                decoded.setKeyLock(keyLock);
                pushFx(decoded);
                // El motor tarda un poco en sonar (el búfer de salida) y el
                // MediaPlayer va retrasado respecto a la posición que declara.
                // Se arranca el motor justo donde se está oyendo el
                // reproductor, se espera a que suene y solo entonces se cruza,
                // en un beat si hay rejilla. Las dos copias no llegan a sumarse
                // más de un bloque: así no hay hueco ni cambio de sala.
                double lat = engine.latencySec();
                double latMp = playerLatencySec();
                if (latMp < 0) latMp = PLAYER_LAT_FALLBACK;
                double start = Math.max(0, pos / 1000.0 - latMp + lat);
                engine.seekSec(slot, start);
                engineSynced = true;
                engine.setStep(slot, tempoMul);
                engine.setGain(slot, 0f);
                engine.prime();
                engine.play(slot);
                usingEngine = true;
                handoverPlayerToEngine(slot);
                Log.d("NeuroMix", "deck " + id + " migrado a motor en "
                        + String.format("%.3f", start) + " s (motor "
                        + Math.round(lat * 1000) + " ms, player "
                        + Math.round(latMp * 1000) + " ms)");
            }
        }
        if (decoded == null) {
            host.status(name + ": motor propio no disponible, suena con Android.");
        } else {
            host.status(name + ": motor propio listo ("
                    + String.format("%.1f", decoded.durationSec()) + " s).");
        }
        updateInfo();
    }

    /** El motor avisa de que la pista llegó al final (ya en el hilo principal). */
    void onEngineEnd() {
        usingEngine = false;
        showPlaying(false);
        wave.setProgress(0f);
        host.onTrackEnded(this);
    }

    /** Intentos de apertura con el reproductor de Android antes de rendirse. */
    private static final int MAX_OPEN = 3;
    private int openTry;
    /**
     * Si el equipo no da la marca de tiempo del MediaPlayer, se supone que va
     * unos 80 ms por detrás de la posición que declara. Es preferible un
     * desfase pequeño a un salto hacia delante.
     */
    private static final double PLAYER_LAT_FALLBACK = 0.08;

    void load(Uri u) {
        Log.d("NeuroMix", "deck.load id=" + id);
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
        usingEngine = false;
        engineSynced = false;
        pcm = null;
        if (engine != null) engine.setPcm(engineSlot(), null);
        if (engine != null) engine.prime();
        loadHotCues(u);
        openTry = 0;
        openPlayer(u);
        startDecode(u);
        updateInfo();
        host.status(name + " cargada en deck " + id + ".");
        host.onDeckChanged(this);
    }

    /**
     * Abre la pista con el reproductor de Android. Si el sistema falla al
     * prepararla se reintenta un par de veces: en pruebas reales el archivo a
     * veces no está listo en el primer intento y el segundo va bien. Si aun así
     * no hay manera y el motor propio ya decodificó la pista, suena el motor.
     */
    private void openPlayer(final Uri u) {
        player = new MediaPlayer();
        prepared = false;
        try {
            player.setDataSource(host.activity(), u);
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                public void onPrepared(MediaPlayer mp) {
                    prepared = true;
                    if (openTry > 0) {
                        SessionLog.write("deck" + id, "abierta al intento " + (openTry + 1)
                                + ": " + name);
                        host.status(name + ": abierta al intento " + (openTry + 1) + ".");
                    }
                    applyTempo(tempo.getProgress() + tempoMin);
                    applyGain(host.crossPos());
                    applyFx();
                    updateInfo();
                    // Reproducir/seek pedidos mientras prepareAsync seguía en curso.
                    if (pendingSeek >= 0) {
                        try {
                            mp.seekTo((int) (pendingSeek * 1000));
                        } catch (Exception ignored) {
                        }
                        pendingSeek = -1;
                    }
                    if (pendingPlay) {
                        pendingPlay = false;
                        try {
                            if (!mp.isPlaying()) mp.start();
                            showPlaying(true);
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer mp) {
                    Log.d("NeuroMix", "deck.onCompletion id=" + id);
                    showPlaying(false);
                    wave.setProgress(0f);
                    host.onTrackEnded(DeckView.this);
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    // Un error del reproductor viejo no cuenta contra el nuevo.
                    if (mp != player) return true;
                    // Lo útil de verdad es que la pista suene, no el código de error.
                    onOpenFailed(u, what, extra, null);
                    return true; // evita que llegue un onCompletion falso
                }
            });
            player.prepareAsync();
        } catch (Exception e) {
            onOpenFailed(u, 0, 0, e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : ": " + e.getMessage()));
        }
    }

    /**
     * Un intento de apertura falló. Se anota (sin ADB el logcat es invisible),
     * se reintenta y, si ya no quedan intentos, se cae al motor propio o se
     * avisa en condiciones.
     */
    private void onOpenFailed(final Uri u, int what, int extra, String detail) {
        openTry++;
        SessionLog.write("deck" + id, "no se pudo abrir " + name
                + " what=" + what + " extra=" + extra
                + (detail == null || detail.isEmpty() ? "" : " (" + detail + ")")
                + " intento " + openTry + "/" + MAX_OPEN);

        // Suelta solo el reproductor: el PCM decodificado y el motor siguen vivos.
        if (player != null) {
            try {
                player.reset();
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        prepared = false;
        showPlaying(false);

        if (uri != u) return; // mientras tanto se cargó otra pista
        if (openTry < MAX_OPEN) {
            host.status(name + ": reintentando abrir (" + (openTry + 1) + "/" + MAX_OPEN + ")…");
            host.handler().postDelayed(new Runnable() {
                public void run() {
                    if (uri != u || player != null) return;
                    openPlayer(u);
                }
            }, 250L * openTry);
            return;
        }

        if (pcm != null && engine != null && engine.available()) {
            usingEngine = true;
            engineSynced = false;
            host.status(name + ": Android no pudo abrirla, suena con el motor propio.");
            host.toast(name + ": el reproductor del sistema falló, uso el motor propio.");
            updateInfo();
            if (pendingPlay) {
                pendingPlay = false;
                play();
            }
            return;
        }
        host.toast("No se pudo abrir " + name + ". Prueba otra vez o elige otra pista.");
        host.status(name + ": no se pudo abrir (anotado en registros).");
        // Si ademas el archivo ya no esta, la biblioteca se limpia sola.
        if (track != null) host.onTrackMissing(this, track);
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

    /** true si el PCM ya está decodificado y el motor puede sonar con él. */
    boolean pcmReady() {
        return pcm != null;
    }

    void setAnalysis(AudioAnalyzer.Result result) {
        analysis = result;
        if (track != null && result != null) track.analysis = result;
        updateInfo();
        if (result != null) {
            wave.setData(result.envelope);
            BeatGrid g = result.grid != null ? result.grid
                    : BeatGrid.fromBeats(result.bpm, result.beats, result.durationSec);
            Log.d("NeuroMix", "deck.grid id=" + id
                    + " src=" + (result.grid != null ? "analisis" : "beats")
                    + " bpm=" + round3(result.bpm)
                    + " first=" + (g == null ? "null" : round3(g.firstBeat))
                    + " beat=" + (g == null ? "null" : round3(g.beatSec))
                    + " cache=" + result.beatOffset);
            wave.setBeatGrid(result.bpm, result.durationSec, g == null ? 0 : g.firstBeat);
            // setDropMark espera segundos; la onda ya conoce la duración.
            wave.setDropMark(result.durationSec > 0 ? (float) result.dropSec : -1f);
            sections = Sections.of(result.barEnergy, result.deep);
            int bars = result.durationBars > 0 ? result.durationBars
                    : (result.barEnergy == null ? 0 : result.barEnergy.length);
            wave.setSections(sections, bars);
        } else {
            sections = null;
            wave.setSections(null, 0);
        }
        refreshWaveMarks();
    }

    void setPlayDelay(long ms) { playDelayMs = Math.max(0, ms); }
    void setPauseDelay(long ms) { pauseDelayMs = Math.max(0, ms); }

    private void togglePlay() {
        if (player == null && !canUseEngine()) {
            host.toast("Carga una pista primero");
            return;
        }
        if (isPlaying() || pendingPlay) {
            Runnable r = new Runnable() { public void run() { pause(); } };
            if (pauseDelayMs > 0) host.handler().postDelayed(r, pauseDelayMs);
            else r.run();
        } else {
            Runnable r = new Runnable() { public void run() { play(); } };
            if (playDelayMs > 0) host.handler().postDelayed(r, playDelayMs);
            else r.run();
        }
    }

    void seek(double seconds) {
        if (loopActive && loopOutSec > loopInSec
                && (seconds < loopInSec - 0.01 || seconds > loopOutSec)) {
            // Saltar fuera del bucle lo traslada con el playhead, como reloop.
            double len = loopOutSec - loopInSec;
            loopInSec = Math.max(0, seconds);
            loopOutSec = loopInSec + len;
            engineSetLoop();
            refreshLoopUi();
        }
        if (usingEngine && engine != null && pcm != null) {
            double d = pcm.durationSec();
            engine.seekSec(engineSlot(), Math.max(0, d > 0 ? Math.min(d, seconds) : seconds));
            engineSynced = true;
            return;
        }
        if (player == null) {
            if (pcm != null && engine != null) engine.seekSec(engineSlot(), seconds);
            return;
        }
        if (!prepared) {
            // getDuration/seekTo fallan antes de onPrepared: se aplica al terminar.
            pendingSeek = Math.max(0, seconds);
            return;
        }
        try {
            int ms = (int) Math.max(0, Math.min(player.getDuration(), seconds * 1000));
            player.seekTo(ms);
        } catch (Exception ignored) {
        }
    }

    void applyTempo(int pct) {
        tempoMul = pct / 100.0;
        Log.d("NeuroMix", "deck.tempo id=" + id + " mul=" + tempoMul + " key=" + keyLock
                + " src=" + (canUseEngine() ? "engine" : "player"));
        if (engine != null) engine.setStep(engineSlot(), tempoMul);
        if (player == null) return;
        try {
            // Ojo: setPlaybackParams sobre un MediaPlayer preparado lo ARRANCA.
            // Solo se aplica si ya está sonando; si no, se hace en play().
            if (!player.isPlaying()) return;
            PlaybackParams pp = player.getPlaybackParams();
            pp.setSpeed((float) tempoMul);
            // Key lock: el tempo cambia, el tono no.
            pp.setPitch(keyLock ? 1.0f : (float) tempoMul);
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
        // Durante el relevo mandan las dos curvas del cruce, no el fader: si no,
        // un paso del Automix subiría el motor antes de que baje el reproductor.
        if (handoverActive) return;
        float v = targetGain();
        if (engine != null) engine.setGain(engineSlot(), v);
        if (player == null) return;
        try {
            float pv = playerGain();
            player.setVolume(pv, pv);
        } catch (Exception ignored) {
        }
    }

    double currentBpm() {
        return analysis == null ? 0 : analysis.bpm * tempoMul;
    }

    double baseBpm() {
        return analysis == null ? 0 : analysis.bpm;
    }

    double[] beats() {
        return analysis == null ? null : analysis.beats;
    }

    /** Rejilla de beats de la pista, o null si el analisis no trae BPM fiable. */
    BeatGrid grid() {
        if (analysis == null) return null;
        if (analysis.grid != null) return analysis.grid;
        return BeatGrid.fromBeats(analysis.bpm, analysis.beats, analysis.durationSec);
    }

    double beatPhase() {
        return beatPhaseAt(audibleSec());
    }

    /** Fase dentro del beat (0 = justo en el golpe) para una posición dada. */
    private double beatPhaseAt(double pos) {
        BeatGrid g = grid();
        if (g != null) return g.phaseAt(pos);
        if (analysis == null || analysis.beats == null || analysis.beats.length == 0) return 0;
        double bpm = baseBpm();
        if (bpm <= 0) return 0;
        double beatInterval = 60.0 / bpm;
        double phase = 0;
        for (int i = 0; i < analysis.beats.length; i++) {
            if (analysis.beats[i] <= pos) {
                phase = (pos - analysis.beats[i]) / beatInterval;
            } else {
                break;
            }
        }
        return phase;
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
        if (usingEngine && engine != null) return engine.isPlaying(engineSlot());
        try {
            return player != null && player.isPlaying();
        } catch (Exception ignored) {
            return false;
        }
    }

    double positionSec() {
        if (usingEngine && engine != null) return engine.positionSec(engineSlot());
        try {
            return player == null ? 0 : player.getCurrentPosition() / 1000.0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    double durationSec() {
        if (analysis != null && analysis.durationSec > 0) return analysis.durationSec;
        if (pcm != null) return pcm.durationSec();
        try {
            return player == null ? 0 : player.getDuration() / 1000.0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * Posicion que se esta oyendo de verdad. Las decisiones musicales (saltos,
     * cues, loops) tienen que usar esto, no la posicion del bufer: el motor
     * escribe por delante de lo que suena y el MediaPlayer declara latencia.
     */
    double audibleSec() {
        if (usingEngine && engine != null) return engine.audibleSec(engineSlot());
        if (player != null) {
            try {
                double lat = playerLatencySec();
                if (lat < 0) lat = PLAYER_LAT_FALLBACK;
                return Math.max(0, player.getCurrentPosition() / 1000.0 - lat);
            } catch (Exception ignored) {
            }
        }
        return positionSec();
    }

    /** Lleva un segundo a la rejilla mas cercana si el quantize esta activo. */
    double quantizedSec(double sec) {
        return quantizedSec(sec, quantizeBeats);
    }

    double quantizedSec(double sec, double stepBeats) {
        BeatGrid g = grid();
        if (!quantize || g == null) return sec;
        return g.quantize(sec, stepBeats);
    }

    boolean quantizeEnabled() {
        return quantize;
    }

    /** Texto corto del boton: Q 1/4, Q 1/2, Q 1, Q 4B o Q OFF. */
    private String quantizeLabel() {
        if (!quantize) return "Q OFF";
        if (quantizeBeats <= 0.26) return "Q ¼";
        if (quantizeBeats <= 0.51) return "Q ½";
        if (quantizeBeats >= 4) return "Q 4B";
        return "Q 1";
    }

    private void refreshQuantizeUi() {
        if (quantizeBtn != null) quantizeBtn.setText(quantizeLabel());
    }

    /** Cambia la division del quantize sin apagarlo. */
    private void cycleQuantizeBeats() {
        if (quantizeBeats <= 0.26) quantizeBeats = 0.5;
        else if (quantizeBeats <= 0.51) quantizeBeats = 1.0;
        else if (quantizeBeats < 4) quantizeBeats = 4.0;
        else quantizeBeats = 0.25;
        quantize = true;
        host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("beat_quantize", true)
                .putInt("beat_quant_div_q", (int) Math.round(quantizeBeats * 4))
                .apply();
        refreshQuantizeUi();
        applyTheme(host.palette());
        host.status("Deck " + id + " · quantize "
                + quantizeLabel().substring(2).trim());
    }

    void setQuantize(boolean on) {
        quantize = on;
        refreshQuantizeUi();
        host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .edit().putBoolean("beat_quantize", on).apply();
        applyTheme(host.palette());
    }

    private void toggleQuantize() {
        setQuantize(!quantize);
    }

    private String jumpLabel() {
        return jumpSize + (jumpSize == 1 ? " BEAT" : " BEATS");
    }

    private void cycleJumpSize() {
        if (jumpSize == 1) jumpSize = 2;
        else if (jumpSize == 2) jumpSize = 4;
        else if (jumpSize == 4) jumpSize = 8;
        else if (jumpSize == 8) jumpSize = 16;
        else jumpSize = 1;
        jumpMinus.setText("−" + jumpSize);
        jumpSizeBtn.setText(jumpLabel());
        jumpPlus.setText("+" + jumpSize);
        host.activity().getSharedPreferences("neuromix_settings", Context.MODE_PRIVATE)
                .edit().putInt("beat_jump_size", jumpSize).apply();
    }

    /** Beat jump relativo; con quantize se cuenta desde el beat actual. */
    void jumpByBeats(int beats) {
        BeatGrid g = grid();
        if (g == null) {
            host.toast("Analiza la pista para saltar por beats");
            return;
        }
        double from = audibleSec();
        double to = g.jump(from, beats, quantize);
        seek(to);
        host.status("Deck " + id + " · " + (beats > 0 ? "+" : "") + beats + " beats");
        Log.d("NeuroMix", "beatjump deck=" + id + " beats=" + beats + " q=" + quantize
                + " from=" + round3(from) + " to=" + round3(to));
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    void play() {
        Log.d("NeuroMix", "deck.play id=" + id + " prepared=" + prepared
                + " src=" + (canUseEngine() ? "engine" : "player"));
        if (canUseEngine()) {
            int slot = engineSlot();
            double lat = engine.latencySec();
            boolean playerPlaying = false;
            if (player != null) {
                try {
                    playerPlaying = player.isPlaying();
                } catch (Exception ignored) {
                }
            }
            double latMp = playerPlaying ? playerLatencySec() : -1;
            if (latMp < 0) latMp = PLAYER_LAT_FALLBACK;
            if (!engineSynced) {
                // Hereda la posición que se está oyendo del MediaPlayer: si venía
                // sonando por él, el motor entra justo donde iba, ni atrás ni
                // adelante, y se cruzan las dos señales.
                if (player != null && prepared) {
                    try {
                        double posSec = Math.max(0, player.getCurrentPosition() / 1000.0);
                        engine.seekSec(slot, Math.max(0, posSec - (playerPlaying ? latMp : 0) + lat));
                    } catch (Exception ignored) {
                    }
                }
                engineSynced = true;
            }
            usingEngine = true;
            engine.setStep(slot, tempoMul);
            engine.prime();
            if (playerPlaying) {
                // El reproductor ya suena: el motor entra desde cero, se espera
                // a que suene y se cruza en un beat. Nada de solapar las dos
                // copias, que es lo que se oía como un cambio de sala.
                engine.setGain(slot, 0f);
                if (!engine.isPlaying(slot)) engine.play(slot);
                Log.d("NeuroMix", "deck " + id + " relevo de player a motor (motor "
                        + Math.round(lat * 1000) + " ms, player "
                        + Math.round(latMp * 1000) + " ms)");
                handoverPlayerToEngine(slot);
            } else {
                engine.setGain(slot, targetGain());
                if (!engine.isPlaying(slot)) engine.play(slot);
            }
            pendingPlay = false;
            showPlaying(true);
            return;
        }
        if (player == null) return;
        if (!prepared) {
            // prepareAsync en curso: arrancará en onPrepared (deck mudo si no).
            pendingPlay = true;
            showPlaying(true);
            return;
        }
        try {
            if (!player.isPlaying()) {
                // El tempo se aplica aquí: en reposo, setPlaybackParams arrancaría solo.
                try {
                    PlaybackParams pp = player.getPlaybackParams();
                    pp.setSpeed((float) tempoMul);
                    pp.setPitch(keyLock ? 1.0f : (float) tempoMul);
                    player.setPlaybackParams(pp);
                } catch (Exception ignored) {
                }
                player.start();
                showPlaying(true);
                if (engine != null) engine.prime();
            }
        } catch (Exception ignored) {
        }
    }

    void pause() {
        Log.d("NeuroMix", "deck.pause id=" + id);
        pendingPlay = false;
        if (handoverActive) {
            // Se corta el cruce a medias: el reproductor se calla y el motor se
            // queda con el nivel que le toque antes de pausarse.
            handoverActive = false;
            if (player != null) {
                try {
                    player.setVolume(0f, 0f);
                    if (player.isPlaying()) player.pause();
                } catch (Exception ignored) {
                }
            }
        }
        if (usingEngine && engine != null) {
            engine.setGain(engineSlot(), targetGain());
            engine.pause(engineSlot());
            showPlaying(false);
            return;
        }
        if (player == null) return;
        try {
            if (player.isPlaying()) player.pause();
        } catch (Exception ignored) {
        }
        showPlaying(false);
    }

    /**
     * Relevo del MediaPlayer al motor sin hueco ni cambio de color.
     *
     * El motor arranca justo donde se está oyendo el reproductor y con la
     * ganancia a cero. Se espera a que su primer sample salga de verdad por el
     * altavoz (lo dice la cabeza de reproducción del AudioTrack, no una
     * estimación) y, si hay rejilla de beats, a que caiga en un beat: ahí se
     * cambia de fuente en 12 ms. Las dos copias solo conviven esos 12 ms, así
     * que no da tiempo a que se sumen con retraso y suenen huecas.
     */
    private void handoverPlayerToEngine(final int slot) {
        final MediaPlayer mp = player;
        if (mp == null) return;
        handoverActive = true;
        double lat = playerLatencySec();
        handoverPlayerLat = lat < 0 ? PLAYER_LAT_FALLBACK : lat;
        Log.d("NeuroMix", "deck " + id + " relevo en " + handoverWaitMs(slot) + " ms (player "
                + Math.round(handoverPlayerLat * 1000) + " ms)");
        tickHandover(slot, mp);
    }

    /**
     * Posición que se está oyendo por el MediaPlayer: la que declara menos su
     * latencia (marca de tiempo de presentación).
     */
    private double playerAudibleSec() {
        if (player == null) return 0;
        try {
            return Math.max(0, player.getCurrentPosition() / 1000.0 - handoverPlayerLat);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Espera al momento bueno para el cruce. Mientras espera, el reproductor
     * sigue siendo el único que suena y su volumen sigue al fader: la espera no
     * congela el nivel del deck.
     */
    private void tickHandover(final int slot, final MediaPlayer mp) {
        if (!handoverActive) return;
        if (player != mp) {
            handoverActive = false;
            return;
        }
        if (handoverWaitMs(slot) > 8) {
            try {
                float g = playerGain();
                mp.setVolume(g, g);
            } catch (Exception ignored) {
            }
            host.handler().postDelayed(new Runnable() {
                public void run() {
                    tickHandover(slot, mp);
                }
            }, 10);
            return;
        }
        switchToEngine(slot, mp);
    }

    /** Cruce corto: el reproductor se calla mientras el motor entra. */
    private void switchToEngine(final int slot, final MediaPlayer mp) {
        if (!handoverActive) return;
        if (player != mp) {
            handoverActive = false;
            return;
        }
        // Diagnóstico para el móvil: cuánto va el motor por delante o por detrás
        // de lo que se está oyendo. Con desfase 0 el cruce es inaudible.
        double pAudible = playerAudibleSec();
        double eAudible = engine == null ? 0 : engine.audibleSec(slot);
        Log.d("NeuroMix", "deck " + id + " relevo: player "
                + String.format("%.3f", pAudible) + " s / motor "
                + String.format("%.3f", eAudible) + " s (desfase "
                + Math.round((eAudible - pAudible) * 1000) + " ms)");
        final int steps = 3;
        for (int i = 1; i <= steps; i++) {
            final double t = (double) i / steps;
            host.handler().postDelayed(new Runnable() {
                public void run() {
                    if (!handoverActive || player != mp) return;
                    float base = targetGain();
                    float pb = playerGain();
                    float pv = (float) Math.cos(t * Math.PI / 2) * pb;
                    try {
                        mp.setVolume(pv, pv);
                    } catch (Exception ignored) {
                    }
                    if (engine != null) {
                        engine.setGain(slot, (float) Math.sin(t * Math.PI / 2) * base);
                    }
                }
            }, (long) i * 4);
        }
        host.handler().postDelayed(new Runnable() {
            public void run() {
                handoverActive = false;
                if (player == mp) {
                    try {
                        if (mp.isPlaying()) mp.pause();
                        float v = playerGain();
                        mp.setVolume(v, v);
                    } catch (Exception ignored) {
                    }
                }
                if (engine != null) engine.setGain(slot, targetGain());
            }
        }, (long) (steps + 1) * 4 + 8);
    }

    /**
     * Espera hasta el cruce: lo que tarda el motor en sonar y, desde ahí, hasta
     * el siguiente beat de la pista (en tiempo real, contando el tempo).
     */
    private int handoverWaitMs(int slot) {
        double engineMs = engine == null ? 60 : engine.msUntilAudible(slot);
        if (engineMs < 0) engineMs = 0;
        double bpm = currentBpm();
        if (analysis != null && analysis.beats != null && analysis.beats.length > 0
                && bpm > 0 && tempoMul > 0.2) {
            double interval = 60.0 / bpm / tempoMul * 1000.0;
            // El beat se cuenta desde lo que se oye por el reproductor, que es lo
            // único que suena mientras el motor espera con la ganancia a cero.
            double phase = beatPhaseAt(playerAudibleSec());
            if (phase < 0 || phase > 1) phase = 0;
            double toBeat = (1.0 - phase) * interval;
            // Si el motor tarda más que ese beat, se espera al primero que caiga
            // después de que ya se esté oyendo.
            int guard = 0;
            while (toBeat < engineMs && guard++ < 16) toBeat += interval;
            engineMs = Math.max(engineMs, toBeat);
        }
        return (int) Math.round(Math.max(0, Math.min(1500, engineMs)));
    }

    /**
     * Latencia del MediaPlayer: diferencia entre la posición que declara y la
     * que de verdad se está oyendo, según su marca de tiempo. Devuelve -1 si el
     * equipo no la da.
     */
    private double playerLatencySec() {
        MediaPlayer mp = player;
        if (mp == null) return -1;
        try {
            MediaTimestamp ts = mp.getTimestamp();
            if (ts == null || ts.equals(MediaTimestamp.TIMESTAMP_UNKNOWN)) return -1;
            long anchorUs = ts.getAnchorMediaTimeUs();
            long anchorNs = ts.getAnchorSystemNanoTime();
            if (anchorUs <= 0 || anchorNs <= 0) return -1;
            double clock = ts.getMediaClockRate();
            if (clock <= 0 || clock > 4) clock = 1.0;
            double audibleSec = anchorUs / 1e6 + (System.nanoTime() - anchorNs) / 1e9 * clock;
            double declared = mp.getCurrentPosition() / 1000.0;
            double lat = declared - audibleSec;
            // Solo se hace caso a valores razonables: si el equipo da una marca
            // rara, mejor el valor por defecto que un salto de medio segundo.
            if (lat < -0.05 || lat > 0.35) return -1;
            return Math.max(0, lat);
        } catch (Exception e) {
            return -1;
        }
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

    void setAutoGainEnabled(boolean enabled) {
        autoGainEnabled = enabled;
        applyGain(host.crossPos());
    }

    void setLimiterEnabled(boolean enabled) {
        limiterEnabled = enabled;
        if (engine != null) engine.setLimiter(enabled);
        Log.d("NeuroMix", "deck.out id=" + id + " limiter=" + enabled
                + " gr=" + String.format("%.1f", engine == null ? 0f : engine.limiterReductionDb()));
        applyGain(host.crossPos());
    }

    void setMonoOutput(boolean enabled) {
        monoOutput = enabled;
        if (engine != null) engine.setMono(enabled);
        Log.d("NeuroMix", "deck.out id=" + id + " mono=" + enabled);
        applyGain(host.crossPos());
    }

    void setOutputMarginIndex(int idx) {
        // djay: margen de salida. 0=+6 dB, 1=+3 dB, 2=Ninguno, 3=-6, 4=-9, 5=-12, 6=-24
        float factor;
        switch (idx) {
            case 0: factor = 2.0f; break;
            case 1: factor = 1.4f; break;
            case 3: factor = 0.5f; break;
            case 4: factor = 0.35f; break;
            case 5: factor = 0.25f; break;
            case 6: factor = 0.06f; break;
            default: factor = 1.0f; break;
        }
        outputMargin = factor;
        if (engine != null) engine.setOutputMargin(factor);
        Log.d("NeuroMix", "deck.out id=" + id + " marginIdx=" + idx
                + " margin=" + factor);
        applyGain(host.crossPos());
    }

    void setEqTypeIndex(int idx) {
        // 0 = Clasico, 1 = Isolator
        eqTypeIsolator = (idx == 1);
        if (pcm != null) pcm.fx().setEqType(idx);
        applyFx();
    }
    void setKeyLock(boolean on) {
        keyLock = on;
        keyBtn.setText(on ? "KEY ON" : "KEY OFF");
        if (pcm != null) pcm.setKeyLock(on);
        applyTempo(tempoPercent());
    }

    boolean isKeyLock() { return keyLock; }

    void setFilterResonance(int resonance) {
        filterResonance = resonance;
        if (pcm != null) pcm.fx().setFilter(filterOn, filterStrength, resonance);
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

    /**
     * Efectos del deck. Con el motor propio van dentro de la cadena de audio
     * ({@link DeckFx}); el {@code MediaPlayer} queda como plan B y ahí sí se
     * usan los {@code AudioEffect} del sistema.
     */
    void setFx(String type, boolean on) {
        if ("BASS".equals(type)) {
            fxBass = on;
            if (pcm != null) pcm.fx().setBass(on);
        } else if ("EQ".equals(type)) {
            fxEq = on;
            if (pcm != null) pcm.fx().setEqPreset(on);
        } else if ("REVERB".equals(type)) {
            fxReverb = on;
            if (pcm != null) pcm.fx().setReverb(on);
        }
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
                short preset = 0;
                if (!eqTypeIsolator && equalizer.getNumberOfPresets() > 3) {
                    preset = 3;
                }
                if (equalizer.getNumberOfPresets() > preset) equalizer.usePreset(preset);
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

    /** Ajusta la ganancia de una banda del ecualizador (-18..+18 dB). */
    void setEqBand(int band, int gain) {
        if (band >= 0 && band < eqBands.length) {
            eqBands[band] = gain;
            if (pcm != null) pcm.fx().setBand(band, gain);
        }
        // Plan B: el ecualizador del sistema sobre el MediaPlayer.
        applyFx();
        if (equalizer == null) return;
        try {
            if (band < 0 || band >= equalizer.getNumberOfBands()) return;
            equalizer.setBandLevel((short) band, (short) (gain * 100)); // gain en centésimas de dB
        } catch (Exception ignored) {
        }
    }

    /**
     * Filtro de barrido: strength 0 = abierto, 1000 = casi cerrado. Lo usa el
     * Automix (estilo FILTRO) y el ajuste de resonancia de Ajustes.
     */
    void setFilter(boolean on, int strength) {
        filterOn = on;
        filterStrength = Math.max(0, Math.min(1000, strength));
        if (pcm != null) pcm.fx().setFilter(filterOn, filterStrength, filterResonance);
        // Plan B: BassBoost sobre el MediaPlayer.
        applyFx();
        if (bassBoost == null) return;
        try {
            bassBoost.setEnabled(on);
            if (on) {
                // Ajustar fuerza según resonancia.
                int baseStrength = strength;
                if (filterResonance == 0) baseStrength = (int)(strength * 0.5);
                else if (filterResonance == 2) baseStrength = (int)(strength * 1.2);
                bassBoost.setStrength((short) Math.min(1000, Math.max(0, baseStrength)));
            }
        } catch (Exception ignored) {
        }
    }

    /** Activa/desactiva el reverb del deck. */
    void setReverb(boolean on) {
        fxReverb = on;
        if (pcm != null) pcm.fx().setReverb(on);
        // Plan B: PresetReverb sobre el MediaPlayer.
        applyFx();
        if (reverb == null) return;
        try {
            reverb.setEnabled(on);
        } catch (Exception ignored) {
        }
    }

    /** Copia el estado de los mandos de FX al PCM recién decodificado. */
    private void pushFx(PcmTrack track) {
        DeckFx f = track.fx();
        f.setEqType(eqTypeIsolator ? 1 : 0);
        f.setBand(0, eqBands[0]);
        f.setBand(1, eqBands[1]);
        f.setBand(2, eqBands[2]);
        f.setBass(fxBass);
        f.setEqPreset(fxEq);
        f.setFilter(filterOn, filterStrength, filterResonance);
        f.setReverb(fxReverb);
    }

    void updateInfo() {
        double base = analysis == null ? 0 : analysis.bpm;
        double bpmNow = base * tempoMul;
        String bpm = bpmNow > 0 ? String.format("%.1f", bpmNow) : "--";
        String pitch = String.format("%+d%%", tempoPercent() - 100);
        double d = durationSec();
        double left = d > 0 ? Math.max(0, d - positionSec()) : 0;
        String remain = d > 0 ? String.format("-%02d:%02d", (int) left / 60, (int) left % 60) : "--:--";
        // Tonalidad util (Camelot) y seccion actual si la pista tiene mapa.
        String key = Camelot.fromKey(analysis == null ? null : analysis.key);
        String section = "";
        if (sections != null) {
            Sections.Section s = Sections.at(sections, Sections.barAt(positionSec(), base));
            if (s != null) section = s.label() + "  ·  ";
        }
        title.setText(uri == null ? "Toca para cargar" : name);
        title.setTextColor(uri == null ? host.palette().muted : host.palette().text);
        info.setText(section + remain + "  ·  " + bpm + " BPM"
                + (key.isEmpty() ? "" : "  ·  " + key)
                + (compact ? "" : "  ·  " + pitch));
    }

    void refresh() {
        if (usingEngine && engine != null && pcm != null) {
            double d = pcm.durationSec();
            if (d > 0) {
                double pos = engine.positionSec(engineSlot());
                wave.setProgress((float) (pos / d));
                // 33⅓ rpm = 200 grados por segundo.
                platter.setSpin((float) (pos * 200.0));
            }
        } else if (player != null) {
            try {
                int dur = player.getDuration();
                if (dur > 0) {
                    float pos = (float) player.getCurrentPosition() / dur;
                    wave.setProgress(pos);
                    // 33⅓ rpm = 200 grados por segundo.
                    platter.setSpin(player.getCurrentPosition() * 0.2f);
                }
            } catch (Exception ignored) {
            }
        }
        if (analysis != null && wave.getDataLength() == 0) wave.setData(analysis.envelope);
        // BPM, pitch y tiempo restante deben seguir al reloj, no solo al cargar.
        updateInfo();
    }

    void release() {
        prepared = false;
        pendingPlay = false;
        pendingSeek = -1;
        handoverActive = false;
        usingEngine = false;
        engineSynced = false;
        pcm = null;
        if (engine != null) engine.setPcm(engineSlot(), null);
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
        wave.setSections(null, 0);
        sections = null;
        autoGain = 1.0f;
        cueSec = -1;
        cues.clearAll();
        refreshCuePads();
        loopActive = false;
        loopInSec = -1;
        loopOutSec = -1;
        loopPollRunning = false;
        host.handler().removeCallbacks(loopPoll);
        if (loopToggleBtn != null) refreshLoopUi();
        showPlaying(false);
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
