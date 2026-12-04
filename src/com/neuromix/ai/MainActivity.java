package com.neuromix.ai;



import android.app.Activity;

import android.content.ClipData;

import android.content.ClipboardManager;

import android.content.Context;

import android.content.Intent;

import android.content.SharedPreferences;

import android.content.pm.PackageManager;

import android.media.projection.MediaProjectionManager;

import android.net.Uri;

import android.os.Build;

import android.os.Bundle;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import android.util.Log;

import android.graphics.drawable.GradientDrawable;

import android.text.TextUtils;

import android.text.Editable;

import android.text.TextWatcher;

import android.view.DragEvent;

import android.view.Gravity;

import android.view.Menu;

import android.view.MenuItem;

import android.view.View;

import android.view.WindowInsets;

import android.view.ViewGroup;

import android.view.inputmethod.EditorInfo;

import android.widget.Button;

import android.widget.EditText;

import android.widget.PopupMenu;

import android.widget.FrameLayout;

import android.widget.HorizontalScrollView;

import android.widget.LinearLayout;

import android.widget.ScrollView;

import android.widget.SeekBar;

import android.widget.TextView;

import android.widget.ProgressBar;

import android.widget.Toast;



import java.util.ArrayList;

import java.util.List;

import java.util.concurrent.ExecutorService;

import java.util.concurrent.Executors;



public class MainActivity extends Activity implements DeckView.Host, AutomixController.Host,

        MidiControl.Host {



    private static final int REQ_A = 101;

    private static final int REQ_B = 102;

    private static final int REQ_LIBRARY = 103;

    private static final int REQ_REC_PROJECTION = 104;



    private static final int MODE_STARTER = 0;

    private static final int MODE_CLASSIC = 1;

    private static final int MODE_AUTOMIX = 2;

    private static final int MODE_LIBRARY = 3;

    private static final int MODE_FX = 4;

    private static final int MODE_REC = 5;

    private static final int MODE_SETTINGS = 6;



    // Pestañas inferiores de la biblioteca, como en djay.

    private static final int LIB_TAB_LISTS = 0;

    private static final int LIB_TAB_SONGS = 1;

    private static final int LIB_TAB_LIBRARY = 2;

    private static final int LIB_TAB_QUEUE = 3;

    private static final int LIB_TAB_HISTORY = 4;



    private static final int[][] TEMPO_RANGES = {

            {70, 130}, {80, 120}, {90, 110}, {60, 140}

    };



    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** Pasada profunda (mapa de secciones): hilo propio para no retrasar el analisis rapido. */
    private final ExecutorService deepExecutor = Executors.newSingleThreadExecutor();

    /** Pistas con analisis profundo en cola o en curso. */
    private final java.util.Set<String> deepQueued =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** Pistas cuyo analisis rapido (BPM/tono) ya esta en cola desde la lista. */
    private final java.util.Set<String> quickQueued =
            java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

    /** Analisis rapidos en curso, para el "analizando N" de la cabecera. */
    private int quickPending;



    private Palette palette;

    private DeckView deckA;

    private DeckView deckB;

    /** Motor de mezcla propio: un AudioTrack y un hilo para los dos decks. */

    private MixEngine mixEngine;

    private LinearLayout mixerPanel;

    private LinearLayout iaPanel;

    private LinearLayout automixPanel;

    private LinearLayout libraryPanel;

    private LinearLayout upNextPanel;

    private LinearLayout songList;

    private LinearLayout queueList;

    private LinearLayout historyList;

    private LinearLayout listsList;

    private LinearLayout songsSection;

    private LinearLayout queueSection;

    private LinearLayout historySection;

    private LinearLayout listsSection;

    private Button[] libTabButtons = new Button[5];

    private Button sortBtn;

    private LinearLayout fxPanel;

    private LinearLayout recPanel;

    private LinearLayout settingsPanel;

    private LinearLayout nowPlayingPanel;

    private LinearLayout miniPlayer;

    private TextView nowTitle;

    private TextView nowMeta;

    private TextView miniTitle;

    private TextView miniMeta;

    private View miniDot;

    private Button miniPlayBtn;

    private WaveformView nowWave;

    private String nowWaveKey = "";

    private Button[] libFilterButtons = new Button[3];

    /** Buscador de la biblioteca y filtros por BPM / match armónico. */
    private EditText librarySearch;

    private Button bpmFilterBtn;

    private Button matchFilterBtn;

    private int bpmFilterStep = LibraryFilter.BPM_OFF;

    private boolean matchFilterOn;



    private SeekBar crossfader;

    private TextView mixerBars;

    private SeekBar beatCount;

    private SeekBar autoBeats;

    private TextView aiStatus;

    private TextView autoStatus;

    private TextView modeNote;

    private TextView lastAction;

    private TextView startLabel;

    private TextView libraryStatus;

    private ProgressBar libraryProgress;

    private TextView upNextText;

    private TextView recStatus;

    private TextView recPreview;

    private TextView settingsStatus;

    private TextView midiStatus;



    private Button startStopBtn;

    private Button styleBtn;

    private Button tempoModeBtn;

    private Button durationBtn;

    private Button maxSongBtn;

    private Button syncBtn;

    private Button shuffleBtn;

    private Button libShuffleBtn;

    private Button libRepeatBtn;

    private Button recStartBtn;

    private Button curveBtn;

    private Button tempoRangeBtn;

    private Button preCueBtn;

    private Button splitBtn;

    private SeekBar masterVolumeBar;

    private TextView masterVolumeLabel;

    private int masterVolume = 100;

    private boolean preCue = false;

    private boolean splitOutput = false;

    private Button midiBtn;

    private Button midiBleBtn;

    private Button midiBleConnectBtn;

    private int settingsSection = 0;

    private Button[] settingsTabButtons = new Button[6];

    private LinearLayout[] settingsSections = new LinearLayout[6];

    private LinearLayout settingsBody;

    private Button[][] fxButtons = new Button[2][3];

    private Button[][] padButtons = new Button[2][4];

    private final double[][] padPos = {{-1, -1, -1, -1}, {-1, -1, -1, -1}};

    private SeekBar startOffset;



    private FrameLayout content;

    private LinearLayout modeBody;

    private Button[] modeButtons;

    private LinearLayout modeMenu;

    private LinearLayout consoleDock;

    private TextView topTitle;

    private int currentMode = MODE_AUTOMIX;

    private float savedBpm = 0;



    private AutomixController automix;

    private Library library;

    private int libraryFilter = Library.FILTER_ALL;

    private int libraryTab = LIB_TAB_LIBRARY;

    private int crossCurve = 0;

    private int tempoRangeIndex = 0;

    private int tempoMin = 70;

    private int tempoMax = 130;

    private int lineFaderCurve = 0;

    private boolean fxRoutePost = true; // Post-fader por defecto (djay)

    private boolean unlinkGain = false;

    private boolean invertTempoSlider = false;

    private SharedPreferences settings;

    private MidiControl midi;

    private MidiBle midiBle;

    private boolean recording;

    private AudioSession audioSession;

    private AudioRoute audioRoute;

    private UsbAudio usbAudio;

    private TextView audioRouteStatus;

    private boolean mixdownActive;

    private final StringBuilder recLog = new StringBuilder();

    private long recStartedAt;



    @Override

    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        // Logcat temporal para depurar botones/crashes (filtrar con: adb logcat -s NeuroMix).

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {

            public void uncaughtException(Thread t, Throwable e) {

                Log.e("NeuroMix", "CRASH en " + t.getName(), e);

            }

        });

        Log.d("NeuroMix", "onCreate");

        // Registro en archivo: sin ADB, el logcat no se puede mirar.
        SessionLog.init(this);

        palette = Palette.of(this);

        settings = getSharedPreferences("neuromix_settings", MODE_PRIVATE);

        crossCurve = Math.max(0, Math.min(2, settings.getInt("cross_curve", 0)));

        tempoRangeIndex = Math.max(0, Math.min(TEMPO_RANGES.length - 1,

                settings.getInt("tempo_range", 0)));

        masterVolume = Math.max(0, Math.min(100, settings.getInt("master_volume", 100)));

        preCue = settings.getBoolean("pre_cue", false);

        splitOutput = settings.getBoolean("split_output", false);

        lineFaderCurve = settings.getInt("snd_line_curve", 0);

        fxRoutePost = settings.getInt("snd_fx_route", 1) == 1;

        unlinkGain = settings.getBoolean("snd_unlink_gain", false);

        invertTempoSlider = settings.getBoolean("gen_invert_slider", false);



        deckA = new DeckView(this, "A", this, REQ_A);

        deckB = new DeckView(this, "B", this, REQ_B);

        // Motor propio: un solo hilo de audio suma los dos decks. Si el

        // dispositivo no lo acepta, los decks siguen con MediaPlayer.

        mixEngine = new MixEngine(new MixEngine.Listener() {

            public void onEnd(int slot) {

                DeckView deck = slot == 1 ? deckB : deckA;

                if (deck != null) deck.onEngineEnd();

            }

        });

        deckA.setEngine(mixEngine);

        deckB.setEngine(mixEngine);

        boolean ownEngine = settings.getBoolean("snd_engine", true);

        deckA.setOwnEngine(ownEngine);

        deckB.setOwnEngine(ownEngine);

        long[] delays = {0, 200, 400, 600, 800, 1000, 1500, 2000};

        int pd = settings.getInt("gen_play_delay", 0);

        int pz = settings.getInt("gen_pause_delay", 3);

        deckA.setPlayDelay(delays[Math.min(pd, delays.length - 1)]);

        deckA.setPauseDelay(delays[Math.min(pz, delays.length - 1)]);

        deckB.setPlayDelay(delays[Math.min(pd, delays.length - 1)]);

        deckB.setPauseDelay(delays[Math.min(pz, delays.length - 1)]);

        automix = new AutomixController(this, handler);

        audioSession = new AudioSession(this, new AudioSession.Listener() {

            public void onTransportPlay() { resumeFromSystem(); }

            public void onTransportPause() { pauseEverything(); }

            public void onAudioLost() { pauseEverything(); }

        });

        AudioRelay.session = audioSession;

        audioRoute = new AudioRoute(this, handler, new AudioRoute.Host() {

            public void onRouteChanged(String summary, boolean newDevice) {

                refreshAudioRouteUi();

                if (newDevice) toast("Nueva salida de audio: " + summary);

            }

        });

        usbAudio = new UsbAudio(this, new UsbAudio.Host() {

            public void onUsbChanged(String summary, boolean newAudioInterface) {

                refreshAudioRouteUi();

                toast(newAudioInterface
                        ? "Interfaz de audio USB conectada: " + summary
                        : "USB: " + summary);

            }

        });

        audioRoute.start();

        usbAudio.start();

        midi = new MidiControl(this, handler, this);

        midiBle = new MidiBle(this, handler, midi);

        library = Library.load(this);

        // Arranque: fuera las filas cuyo archivo ya no existe (se borró o se
        // movió). Va despues de montar la UI para poder avisar con un toast.
        handler.post(new Runnable() {
            public void run() { pruneMissingTracks(); }
        });

        library.setListener(new Library.Listener() {

            public void onChange() {

                handler.post(new Runnable() {

                    public void run() { refreshLibrary(); }

                });

            }

        });

        automix.setShuffle(library.isShuffle());

        automix.setRepeat(library.isRepeat());

        applyTempoRange(false);

        applyAudioSettings(false);

        automix.setMaxSongIndex(Math.max(0, Math.min(AutomixController.MAX_SONG_OPTIONS.length - 1,

                settings.getInt("automix_max_song", 0))));



        LinearLayout root = new LinearLayout(this);

        root.setOrientation(LinearLayout.VERTICAL);

        root.setBackgroundColor(palette.surface);

        root.addView(buildTopBar());



        content = new FrameLayout(this);

        content.setMinimumHeight(dp(200));

        root.addView(content, new LinearLayout.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));



        // Un único ScrollView y un único cuerpo para toda la vida de la Activity.

        // Recrearlos en cada cambio de pestaña dejaba el cuerpo desconectado en

        // los modos sin decks (pantalla negra).

        ScrollView page = new ScrollView(this);

        page.setFillViewport(true);

        modeBody = new LinearLayout(this);

        modeBody.setOrientation(LinearLayout.VERTICAL);

        modeBody.setBackgroundColor(palette.surface);

        int basePad = dp(10);

        modeBody.setPadding(basePad, basePad, basePad, dp(20));

        page.addView(modeBody, new ScrollView.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(page);



        modeMenu = buildModeMenu();

        content.addView(modeMenu, new FrameLayout.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,

                Gravity.TOP));



        // Barra fija: PLAY 1 · crossfader · PLAY 2, siempre a mano.

        consoleDock = new LinearLayout(this);

        consoleDock.setOrientation(LinearLayout.VERTICAL);

        consoleDock.setBackgroundColor(palette.stage);

        consoleDock.setPadding(dp(10), dp(4), dp(10), dp(10));

        applyBottomInset(consoleDock);

        root.addView(consoleDock, matchWidth());



        miniPlayer = buildMiniPlayer();

        root.addView(miniPlayer, new LinearLayout.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));



        ensurePanels();

        consoleDock.addView(mixerPanel, matchWidth());

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 21) {

            getWindow().setStatusBarColor(palette.surface);

            getWindow().setNavigationBarColor(palette.surface);

        }

        showMode(currentMode);

        handler.post(ticker);

    }



    // ------------------------------------------------------------------

    // Navegación / modos

    // ------------------------------------------------------------------



    /** Cabecera mínima: nombre del modo y el disco central que abre el menú. */

    private View buildTopBar() {

        FrameLayout bar = new FrameLayout(this);

        bar.setBackgroundColor(palette.header);

        bar.setPadding(dp(14), dp(8), dp(14), dp(8));



        topTitle = text("", palette.muted, 12);

        topTitle.setTypeface(null, android.graphics.Typeface.BOLD);

        bar.addView(topTitle, new FrameLayout.LayoutParams(

                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,

                Gravity.CENTER_VERTICAL | Gravity.START));



        View disc = new View(this);

        GradientDrawable outer = new GradientDrawable();

        outer.setShape(GradientDrawable.OVAL);

        outer.setColor(palette.highlight);

        outer.setStroke(dp(9), palette.outline);

        disc.setBackground(outer);

        disc.setContentDescription("Menú de modos");

        disc.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                modeMenu.setVisibility(modeMenu.getVisibility() == View.VISIBLE

                        ? View.GONE : View.VISIBLE);

            }

        });

        bar.addView(disc, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));

        applyTopInset(bar);

        return bar;

    }



    /** Menú desplegable: tres modos en tarjetas y los accesos secundarios debajo. */

    private LinearLayout buildModeMenu() {

        LinearLayout menu = new LinearLayout(this);

        menu.setOrientation(LinearLayout.VERTICAL);

        menu.setBackground(rounded(palette.header, 20));

        menu.setPadding(dp(14), dp(14), dp(14), dp(14));

        menu.setClickable(true);

        menu.setElevation(dp(12));

        menu.setVisibility(View.GONE);



        String[] labels = {"STARTER", "CLASSIC", "AUTOMIX", "BIBLIOTECA",

                "FX", "REC", "AJUSTES"};

        int[][] tiles = {palette.starterTile, palette.classicTile, palette.automixTile};

        modeButtons = new Button[labels.length];

        LinearLayout cards = row();

        LinearLayout links = row();

        for (int i = 0; i < labels.length; i++) {

            final int mode = i;

            Button b = new Button(this);

            b.setText(labels[i]);

            b.setTextColor(palette.text);

            b.setStateListAnimator(null);

            b.setPadding(0, 0, 0, 0);

            b.setMinWidth(0);

            b.setMinimumWidth(0);

            b.setOnClickListener(new View.OnClickListener() {

                public void onClick(View v) { showMode(mode); }

            });

            modeButtons[i] = b;

            boolean tile = i < tiles.length;

            b.setTextSize(tile ? 13f : 11f);

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(

                    0, dp(tile ? 88 : 44), 1f);

            p.setMargins(dp(4), dp(4), dp(4), dp(4));

            if (tile) {

                GradientDrawable g = new GradientDrawable(

                        GradientDrawable.Orientation.TL_BR, tiles[i]);

                g.setCornerRadius(dp(14));

                b.setBackground(g);

                b.setTypeface(null, android.graphics.Typeface.BOLD);

                cards.addView(b, p);

            } else {

                links.addView(b, p);

            }

        }

        menu.addView(cards, matchWidth());

        menu.addView(links, matchWidth());

        return menu;

    }



    @Override

    public void onBackPressed() {

        if (modeMenu != null && modeMenu.getVisibility() == View.VISIBLE) {

            modeMenu.setVisibility(View.GONE);

            return;

        }

        super.onBackPressed();

    }



    /** Evita que el título choque con el reloj, el notch o la cámara frontal. */

    private void applyTopInset(final View v) {

        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {

            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {

                int top = insets.getSystemWindowInsetTop();

                if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {

                    top = Math.max(top, insets.getDisplayCutout().getSafeInsetTop());

                }

                // Un overlay flotante (p. ej. grabador de pantalla) puede informar

                // insets desproporcionados: se topan para no comerse la pantalla.

                top = Math.min(top, dp(64));

                view.setPadding(view.getPaddingLeft(), dp(8) + top,

                        view.getPaddingRight(), dp(8));

                return insets.consumeSystemWindowInsets();

            }

        });

    }



    /** Deja aire para la barra de gestos / navegación al final del scroll. */

    private void applyBottomInset(final View v) {

        v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {

            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {

                int bottom = Math.min(insets.getSystemWindowInsetBottom(), dp(48));

                view.setPadding(view.getPaddingLeft(), view.getPaddingTop(),

                        view.getPaddingRight(), dp(16) + bottom);

                return insets.consumeSystemWindowInsets();

            }

        });

    }



    private void showMode(int mode) {

        // Red de seguridad: ningún modo puede mostrarse con los paneles sin

        // construir (p. ej. tras una recreación de la Activity).

        if (mixerPanel == null) ensurePanels();

        LinearLayout body = modeBody;

        body.removeAllViews();

        body.setVisibility(View.VISIBLE);



        currentMode = mode;

        deckA.setCompact(mode != MODE_CLASSIC);

        deckB.setCompact(mode != MODE_CLASSIC);



        if (modeMenu != null) modeMenu.setVisibility(View.GONE);

        String[] titles = {"STARTER", "CLASSIC", "AUTOMIX", "BIBLIOTECA", "FX", "REC", "AJUSTES"};

        topTitle.setText(titles[mode]);



        if (mode == MODE_AUTOMIX) {

            addPanel(body, nowPlayingPanel);

            body.addView(spacer(dp(10)));

            addPanel(body, automixPanel);

            body.addView(spacer(dp(10)));

            addPanel(body, upNextPanel);

            body.addView(spacer(dp(10)));

        }



        if (mode == MODE_LIBRARY) {

            addPanel(body, libraryPanel);

            body.addView(spacer(dp(10)));

        }

        if (mode == MODE_FX) {

            addPanel(body, fxPanel);

            body.addView(spacer(dp(10)));

        }

        if (mode == MODE_REC) {

            addPanel(body, recPanel);

            body.addView(spacer(dp(10)));

        }

        if (mode == MODE_SETTINGS) {

            addPanel(body, settingsPanel);

            body.addView(spacer(dp(10)));

        }



        // Solo STARTER y CLASSIC son vistas de consola. El resto prioriza su

        // propio panel y deja un mini-player fijo con acceso a los decks.

        boolean showDecks = mode == MODE_CLASSIC || mode == MODE_STARTER;

        if (showDecks) {

            // Pestañas 1 | Mix | 2 sobre los platos, como en la consola de djay.

            LinearLayout tabs = row();

            tabs.setGravity(Gravity.CENTER);

            tabs.addView(tab("1", false, new View.OnClickListener() {

                public void onClick(View v) {

                    showMode(MODE_CLASSIC);

                    toast("Deck A al frente");

                }

            }));

            tabs.addView(tab("Mix", true, new View.OnClickListener() {

                public void onClick(View v) { showMode(MODE_STARTER); }

            }));

            tabs.addView(tab("2", false, new View.OnClickListener() {

                public void onClick(View v) {

                    showMode(MODE_CLASSIC);

                    toast("Deck B al frente");

                }

            }));

            // Los decks viven dentro del contenedor "decks" anterior, así que

            // hay que desprenderlos antes de reutilizarlos o Android lanza

            // "The specified child already has a parent" al cambiar de modo.

            LinearLayout decks = row();

            decks.setGravity(Gravity.TOP);

            detach(deckA);

            detach(deckB);

            deckA.setLayoutParams(halfWidth(0, dp(4)));

            deckB.setLayoutParams(halfWidth(dp(4), 0));

            decks.addView(deckA);

            decks.addView(deckB);

            body.addView(decks, matchWidth());

            body.addView(spacer(dp(6)));

            body.addView(tabs, matchWidth());

            if (mode == MODE_STARTER) {

                body.addView(spacer(dp(10)));

                detach(iaPanel);

                body.addView(iaPanel, matchWidth());

            }

        }



        if (!showDecks) {

            body.addView(spacer(dp(2)));

            body.addView(action("ABRIR DECKS COMPLETOS", new View.OnClickListener() {

                public void onClick(View v) { showMode(MODE_CLASSIC); }

            }));

        }



        modeBody.setBackgroundColor(showDecks ? palette.stage : palette.surface);

        consoleDock.setVisibility(showDecks ? View.VISIBLE : View.GONE);

        if (miniPlayer != null) miniPlayer.setVisibility(showDecks ? View.GONE : View.VISIBLE);

        body.invalidate();

        body.requestLayout();



        for (int i = 0; i < modeButtons.length; i++) {

            boolean on = i == mode;

            if (i < 3) {

                // Las tarjetas conservan su degradado; la activa lleva marco.

                GradientDrawable g = (GradientDrawable) modeButtons[i].getBackground();

                g.setStroke(on ? dp(3) : 0, palette.text);

            } else {

                modeButtons[i].setBackground(rounded(on ? palette.highlight : palette.control, 10));

                modeButtons[i].setTextColor(on ? palette.onAccent : palette.text);

            }

        }

    }



    private static void detach(View v) {

        if (v == null) return;

        ViewGroup parent = (ViewGroup) v.getParent();

        if (parent != null) parent.removeView(v);

    }



    /** Monta un panel con ancho completo y altura mínima: nunca colapsa. */

    private void addPanel(LinearLayout body, View panel) {

        if (panel == null) return;

        detach(panel);

        panel.setMinimumHeight(dp(120));

        body.addView(panel, matchWidth());

    }



    // ------------------------------------------------------------------

    // Paneles compartidos

    // ------------------------------------------------------------------



    private void ensurePanels() {

        if (mixerPanel == null) mixerPanel = buildMixer();

        if (iaPanel == null) iaPanel = buildIA();

        if (automixPanel == null) automixPanel = buildAutomix();

        if (upNextPanel == null) upNextPanel = buildUpNext();

        if (libraryPanel == null) libraryPanel = buildLibrary();

        if (fxPanel == null) fxPanel = buildFx();

        if (recPanel == null) recPanel = buildRec();

        if (settingsPanel == null) settingsPanel = buildSettings();

        if (nowPlayingPanel == null) nowPlayingPanel = buildNowPlaying();

        refreshLibrary();

    }



    /** Now Playing del modo Automix: lo esencial, sin dos decks apilados. */

    private LinearLayout buildNowPlaying() {

        LinearLayout card = card(palette.accentA);

        // Fondo oscuro con un borde de acento: jerarquía sin teñir toda la UI.

        GradientDrawable bg = rounded(palette.surfaceAlt, 14);

        bg.setStroke(dp(1), palette.line);

        card.setBackground(bg);



        TextView head = text("EN EMISIÓN", palette.highlight, 12);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        nowTitle = text("—", palette.text, 15);

        nowTitle.setTypeface(null, android.graphics.Typeface.BOLD);

        nowTitle.setMaxLines(1);

        nowTitle.setEllipsize(TextUtils.TruncateAt.END);

        card.addView(nowTitle);



        nowMeta = text("Carga dos pistas para empezar", palette.muted, 11);

        card.addView(nowMeta);



        nowWave = new WaveformView(this);

        nowWave.setLayoutParams(new LinearLayout.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        nowWave.setColors(palette.accentA, palette.line, palette.text, palette.highlight,

                android.graphics.Color.argb(30, 255, 255, 255));

        card.addView(nowWave);



        HorizontalScrollView scroll = new HorizontalScrollView(this);

        LinearLayout buttons = row();

        buttons.addView(action("ABRIR DECKS", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_CLASSIC); }

        }));

        buttons.addView(action("TRANSICIÓN", new View.OnClickListener() {

            public void onClick(View v) {

                automix.performOnce();

                refreshAutomixButtons();

            }

        }));

        scroll.addView(buttons);

        card.addView(scroll);

        return card;

    }



    /** Mini-reproductor fijo para BIBLIOTECA y AUTOMIX. */

    private LinearLayout buildMiniPlayer() {

        LinearLayout bar = new LinearLayout(this);

        bar.setOrientation(LinearLayout.HORIZONTAL);

        bar.setGravity(Gravity.CENTER_VERTICAL);

        GradientDrawable bg = rounded(palette.surfaceAlt, 12);

        bg.setStroke(dp(1), palette.line);

        bar.setBackground(bg);

        bar.setPadding(dp(10), dp(8), dp(10), dp(8));

        bar.setVisibility(View.GONE);



        miniDot = new View(this);

        miniDot.setLayoutParams(new LinearLayout.LayoutParams(dp(9), dp(9)));

        miniDot.setBackground(rounded(palette.accentA, 5));

        bar.addView(miniDot);

        bar.addView(spacerWidth(dp(8)));



        LinearLayout info = new LinearLayout(this);

        info.setOrientation(LinearLayout.VERTICAL);

        info.setLayoutParams(weight());

        miniTitle = text("Sin pista", palette.text, 12);

        miniTitle.setMaxLines(1);

        miniTitle.setEllipsize(TextUtils.TruncateAt.END);

        miniMeta = text("—", palette.muted, 10);

        info.addView(miniTitle);

        info.addView(miniMeta);

        bar.addView(info);



        miniPlayBtn = action("PLAY", new View.OnClickListener() {

            public void onClick(View v) { toggleCurrentDeck(); }

        });

        bar.addView(miniPlayBtn);

        bar.addView(action("DECKS", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_CLASSIC); }

        }));

        applyBottomInset(bar);

        return bar;

    }



    private void refreshNowPlaying() {

        if (nowTitle == null) return;

        DeckView d = currentDeck();

        nowTitle.setText(d.name);

        nowMeta.setText(String.format("%s · %.0f BPM · %s / %s",

                "DECK " + d.id,

                d.currentBpm(), clock(d.positionSec()), clock(d.durationSec())));

        String key = d.id + ":" + d.name;

        if (!nowWaveKey.equals(key)) {

            nowWaveKey = key;

            nowWave.setData(d.analysis == null ? null : d.analysis.envelope);

            nowWave.setBeatGrid(d.currentBpm(), d.durationSec());

            nowWave.setMarkers(-1f, -1f, -1f);

        }

        nowWave.setProgress(d.durationSec() > 0

                ? (float) (d.positionSec() / d.durationSec()) : 0f);

    }



    private void refreshMiniPlayer() {

        if (miniTitle == null || miniPlayer.getVisibility() != View.VISIBLE) return;

        DeckView d = currentDeck();

        miniTitle.setText("DECK " + d.id + " · " + d.name);

        miniMeta.setText(String.format("%.0f BPM · %s / %s",

                d.currentBpm(), clock(d.positionSec()), clock(d.durationSec())));

        miniDot.setBackground(rounded(palette.accent(d.id), 5));

        miniPlayBtn.setText(d.isPlaying() ? "PAUSA" : "PLAY");

    }



    /** Deck al mando: el que tenga el crossfader de su lado. */

    DeckView currentDeck() {

        return crossfader != null && crossfader.getProgress() >= 50 ? deckB : deckA;

    }



    private void toggleCurrentDeck() {

        DeckView d = currentDeck();

        if (d.isPlaying()) d.pause(); else d.play();

        action(d.isPlaying() ? "PAUSA deck " + d.id : "PLAY deck " + d.id);

    }



    private static String clock(double seconds) {

        if (seconds <= 0) return "--:--";

        int s = (int) seconds;

        return String.format("%02d:%02d", s / 60, s % 60);

    }



    private LinearLayout buildMixer() {

        LinearLayout panel = new LinearLayout(this);

        panel.setOrientation(LinearLayout.VERTICAL);



        LinearLayout head = row();

        head.addView(action("FX", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_FX); }

        }));

        mixerBars = text("2 barras", palette.muted, 11);

        mixerBars.setGravity(Gravity.CENTER);

        head.addView(mixerBars, weight());

        head.addView(action("MEZCLAR", new View.OnClickListener() {

            public void onClick(View v) {

                automix.performOnce();

                refreshAutomixButtons();

            }

        }));

        panel.addView(head, matchWidth());



        crossfader = new SeekBar(this);

        crossfader.setMax(100);

        crossfader.setProgress(50);

        crossfader.setContentDescription("Crossfader entre deck 1 y deck 2");

        GradientDrawable handle = rounded(palette.rim, 6);

        handle.setSize(dp(24), dp(52));

        handle.setStroke(dp(8), palette.rim);

        GradientDrawable mark = rounded(palette.text, 2);

        android.graphics.drawable.LayerDrawable thumb = new android.graphics.drawable.LayerDrawable(

                new android.graphics.drawable.Drawable[]{handle, mark});

        thumb.setLayerInset(1, dp(10), dp(6), dp(10), dp(6));

        crossfader.setThumb(thumb);

        GradientDrawable slot = rounded(palette.control, 10);

        slot.setStroke(dp(1), palette.rim);

        crossfader.setBackground(slot);

        crossfader.setProgressDrawable(new android.graphics.drawable.ColorDrawable(0));

        crossfader.setSplitTrack(false);

        crossfader.setPadding(dp(14), dp(2), dp(14), dp(2));

        crossfader.setOnSeekBarChangeListener(new SimpleSeek() {

            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {

                applyCross();

            }

        });



        LinearLayout transport = row();

        transport.addView(deckA.playButton(), new LinearLayout.LayoutParams(dp(62), dp(62)));

        LinearLayout.LayoutParams fader = new LinearLayout.LayoutParams(0, dp(56), 1f);

        fader.setMargins(dp(22), 0, dp(22), 0);

        transport.addView(crossfader, fader);

        transport.addView(deckB.playButton(), new LinearLayout.LayoutParams(dp(62), dp(62)));

        panel.addView(transport, matchWidth());

        return panel;

    }



    private LinearLayout buildIA() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("ASISTENTE IA", palette.highlight, 13);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        aiStatus = text("Carga dos pistas y pulsa ANALIZAR.", palette.text, 12);

        aiStatus.setLayoutParams(matchWidth());

        card.addView(aiStatus);



        HorizontalScrollView scroll = new HorizontalScrollView(this);

        LinearLayout buttons = row();

        buttons.addView(action("ANALIZAR", new View.OnClickListener() {

            public void onClick(View v) { analyzeBoth(); }

        }));

        buttons.addView(action("SYNC BPM", new View.OnClickListener() {

            public void onClick(View v) { syncBpm(); }

        }));

        buttons.addView(action("AUTO MIX", new View.OnClickListener() {

            public void onClick(View v) { automix.performOnce(); }

        }));

        buttons.addView(action("DROP", new View.OnClickListener() {

            public void onClick(View v) { jumpToDrops(); }

        }));

        scroll.addView(buttons);

        card.addView(scroll);



        LinearLayout beatsRow = row();

        beatsRow.addView(text("Beats de transición", palette.muted, 11));

        beatCount = new SeekBar(this);

        // 4..32 mapeado como 0..28 (evita setMin, API 26+).

        beatCount.setMax(28);

        beatCount.setProgress(12);

        beatCount.setOnSeekBarChangeListener(new SimpleSeek() {

            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {

                automix.setBeats(p + 4);

                if (autoBeats != null && autoBeats.getProgress() != p) autoBeats.setProgress(p);

            }

        });

        beatsRow.addView(beatCount, weight());

        card.addView(beatsRow);

        card.addView(paragraph("La IA ajusta tempo, ganancia y crossfader en el dispositivo.",

                palette.muted, 10));

        return card;

    }



    private LinearLayout buildAutomix() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("AUTOMIX  ·  IA LOCAL", palette.highlight, 15);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        autoStatus = text("Carga dos pistas y pulsa INICIAR.", palette.muted, 11);

        autoStatus.setMaxLines(1);

        autoStatus.setEllipsize(TextUtils.TruncateAt.END);

        card.addView(autoStatus);

        lastAction = text("—", palette.muted, 10);

        lastAction.setMaxLines(1);

        lastAction.setEllipsize(TextUtils.TruncateAt.END);

        card.addView(lastAction);



        HorizontalScrollView scroll = new HorizontalScrollView(this);

        LinearLayout buttons = row();

        buttons.addView(action("ANALIZAR", new View.OnClickListener() {

            public void onClick(View v) { analyzeBoth(); }

        }));

        startStopBtn = action("INICIAR", new View.OnClickListener() {

            public void onClick(View v) {

                automix.toggle();

                refreshAutomixButtons();

            }

        });

        buttons.addView(startStopBtn);

        buttons.addView(action("TRANSICIÓN", new View.OnClickListener() {

            public void onClick(View v) {

                automix.performOnce();

                refreshAutomixButtons();

            }

        }));

        buttons.addView(action("DROP", new View.OnClickListener() {

            public void onClick(View v) { jumpToDrops(); }

        }));

        scroll.addView(buttons);

        card.addView(scroll);



        HorizontalScrollSettings settings = new HorizontalScrollSettings();

        styleBtn = action("ESTILO: " + automix.styleName(), new View.OnClickListener() {

            public void onClick(View v) {

                automix.cycleStyle();

                styleBtn.setText("ESTILO: " + automix.styleName());

            }

        });

        settings.add(styleBtn);

        durationBtn = action("DURACIÓN: " + automix.durationLabel(), new View.OnClickListener() {

            public void onClick(View v) {

                automix.cycleDuration();

                durationBtn.setText("DURACIÓN: " + automix.durationLabel());

                updateAutomixRanges();

            }

        });

        settings.add(durationBtn);

        maxSongBtn = action("MAX CANCIÓN: " + automix.maxSongLabel(), new View.OnClickListener() {

            public void onClick(View v) {

                automix.cycleMaxSong();

                maxSongBtn.setText("MAX CANCIÓN: " + automix.maxSongLabel());

                MainActivity.this.settings.edit().putInt("automix_max_song",

                        automix.maxSongIndex()).apply();

            }

        });

        settings.add(maxSongBtn);

        tempoModeBtn = action("TEMPO: " + automix.tempoModeName(), new View.OnClickListener() {

            public void onClick(View v) {

                automix.cycleTempoMode();

                tempoModeBtn.setText("TEMPO: " + automix.tempoModeName());

            }

        });

        settings.add(tempoModeBtn);

        syncBtn = action("SYNC BPM", new View.OnClickListener() {

            public void onClick(View v) {

                automix.setAutoSync(!automix.isAutoSync());

                refreshAutomixButtons();

            }

        });

        settings.add(syncBtn);

        shuffleBtn = action("ALEATORIO", new View.OnClickListener() {

            public void onClick(View v) {

                automix.setShuffle(!automix.isShuffle());

                refreshAutomixButtons();

            }

        });

        settings.add(shuffleBtn);

        card.addView(settings.view());



        LinearLayout startRow = row();

        startLabel = text("Iniciar " + automix.getStartBeforeEnd() + " s antes del final",

                palette.muted, 11);

        startRow.addView(startLabel);

        startOffset = new SeekBar(this);

        // 0..15 s directo (setMin no existe en API 24).

        startOffset.setMax(15);

        startOffset.setProgress(automix.getStartBeforeEnd());

        startOffset.setOnSeekBarChangeListener(new SimpleSeek() {

            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {

                automix.setStartBeforeEnd(p);

                startLabel.setText("Iniciar " + p + " s antes del final");

                updateAutomixRanges();

            }

        });

        startRow.addView(startOffset, weight());

        card.addView(startRow);



        LinearLayout beatsRow = row();

        beatsRow.addView(text("Beats de transición", palette.muted, 11));

        autoBeats = new SeekBar(this);

        autoBeats.setMax(28);

        autoBeats.setProgress(12);

        autoBeats.setOnSeekBarChangeListener(new SimpleSeek() {

            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {

                automix.setBeats(p + 4);

                if (beatCount != null && beatCount.getProgress() != p) beatCount.setProgress(p);

                updateAutomixRanges();

            }

        });

        beatsRow.addView(autoBeats, weight());

        card.addView(beatsRow);



        modeNote = paragraph("Estilo, duración, sync y puntos start/end se aplican también"

                + " a las transiciones manuales.", palette.muted, 10);

        card.addView(modeNote);

        refreshAutomixButtons();

        return card;

    }



    // ------------------------------------------------------------------

    // Fase 2: biblioteca + cola Up Next

    // ------------------------------------------------------------------



    private LinearLayout buildUpNext() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("UP NEXT  ·  COLA DEL AUTOMIX", palette.highlight, 13);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        upNextText = text("Cola vacía · pulsa INICIAR para cargar desde la biblioteca.",

                palette.text, 12);

        card.addView(upNextText);



        HorizontalScrollView scroll = new HorizontalScrollView(this);

        LinearLayout buttons = row();

        buttons.addView(action("AGREGAR MÚSICA", new View.OnClickListener() {

            public void onClick(View v) { requestLibraryFiles(); }

        }));

        buttons.addView(action("VER BIBLIOTECA", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_LIBRARY); }

        }));

        scroll.addView(buttons);

        card.addView(scroll);

        return card;

    }



    private LinearLayout buildLibrary() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("BIBLIOTECA", palette.highlight, 15);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        libraryStatus = text("0 Canciones · —", palette.muted, 11);

        card.addView(libraryStatus);

        libraryProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);

        libraryProgress.setMax(100);

        libraryProgress.setProgress(0);

        libraryProgress.setVisibility(View.GONE);

        card.addView(libraryProgress, matchWidth());



        // Buscador: filtra al escribir, sin botón de "aplicar".

        librarySearch = new EditText(this);

        librarySearch.setSingleLine(true);

        librarySearch.setTextSize(12);

        librarySearch.setTextColor(palette.text);

        librarySearch.setHintTextColor(palette.muted);

        librarySearch.setHint("Buscar título o artista");

        librarySearch.setBackground(rounded(palette.surfaceAlt, 8));

        librarySearch.setPadding(dp(10), dp(6), dp(10), dp(6));

        librarySearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);

        LinearLayout.LayoutParams searchParams = matchWidth();

        searchParams.setMargins(0, dp(4), 0, dp(4));

        librarySearch.setLayoutParams(searchParams);

        librarySearch.addTextChangedListener(new TextWatcher() {

            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            public void afterTextChanged(Editable s) {

                refreshLibrary();

            }

        });

        card.addView(librarySearch);



        // Acción principal, selector de orden, filtros y menú de overflow.

        HorizontalScrollView toolsScroll = new HorizontalScrollView(this);

        LinearLayout tools = row();

        Button add = action("+ AGREGAR", new View.OnClickListener() {

            public void onClick(View v) { requestLibraryFiles(); }

        });

        highlight(add, true);

        tools.addView(add);

        tools.addView(spacerWidth(dp(4)));

        Button phone = action("MÓVIL", new View.OnClickListener() {

            public void onClick(View v) { scanPhoneLibrary(); }

        });

        tools.addView(phone);

        tools.addView(spacerWidth(dp(4)));



        sortBtn = action("ORDEN: " + library.sortName(), new View.OnClickListener() {

            public void onClick(View v) {

                library.cycleSort();

                sortBtn.setText("ORDEN: " + library.sortName());

                library.save(MainActivity.this);

                refreshLibrary();

                action("Orden: " + library.sortName());

            }

        });

        tools.addView(sortBtn);



        Button overflow = action("⋮", new View.OnClickListener() {

            public void onClick(View v) { showLibraryMenu(v); }

        });

        overflow.setMinWidth(dp(34));

        tools.addView(overflow);

        toolsScroll.addView(tools);

        card.addView(toolsScroll);



        // Filtros en su propia fila, pegados al buscador: si van dentro de la
        // fila de acciones quedan fuera de pantalla y nadie los encuentra.

        HorizontalScrollView filterScroll = new HorizontalScrollView(this);

        LinearLayout filterRow = row();

        // Contra la pista que suena: BPM cercano y tonalidad compatible. Van
        // primero porque son los que más se usan al preparar un set.
        bpmFilterBtn = action("BPM", new View.OnClickListener() {

            public void onClick(View v) { cycleBpmFilter(); }

        });

        filterRow.addView(bpmFilterBtn);

        filterRow.addView(spacerWidth(dp(4)));

        matchFilterBtn = action("MATCH", new View.OnClickListener() {

            public void onClick(View v) { toggleMatchFilter(); }

        });

        filterRow.addView(matchFilterBtn);

        filterRow.addView(spacerWidth(dp(8)));

        String[] filters = {"TODO", "FAV", "RECIENTES"};

        for (int i = 0; i < filters.length; i++) {

            final int filter = i;

            libFilterButtons[i] = action(filters[i], new View.OnClickListener() {

                public void onClick(View v) { setLibraryFilter(filter); }

            });

            filterRow.addView(libFilterButtons[i]);

            filterRow.addView(spacerWidth(dp(4)));

        }

        filterScroll.addView(filterRow);

        card.addView(filterScroll);



        listsSection = librarySection("LISTAS  ·  POR ARTISTA");

        listsList = new LinearLayout(this);

        listsList.setOrientation(LinearLayout.VERTICAL);

        listsSection.addView(listsList, matchWidth());

        card.addView(listsSection, matchWidth());



        songsSection = librarySection("CANCIONES");

        songList = new LinearLayout(this);

        songList.setOrientation(LinearLayout.VERTICAL);

        songsSection.addView(songList, matchWidth());

        card.addView(songsSection, matchWidth());



        queueSection = librarySection("COLA  ·  arrastra para reordenar");

        queueList = new LinearLayout(this);

        queueList.setOrientation(LinearLayout.VERTICAL);

        queueSection.addView(queueList, matchWidth());

        card.addView(queueSection, matchWidth());



        historySection = librarySection("HISTORIAL");

        historyList = new LinearLayout(this);

        historyList.setOrientation(LinearLayout.VERTICAL);

        historySection.addView(historyList, matchWidth());

        card.addView(historySection, matchWidth());



        // Navegación inferior estilo djay: Listas / Canciones / Biblioteca / Cola / Historia.

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);

        LinearLayout tabs = row();

        String[] names = {"Listas", "Canciones", "Biblioteca", "Cola", "Historia"};

        final int[] ids = {LIB_TAB_LISTS, LIB_TAB_SONGS, LIB_TAB_LIBRARY,

                LIB_TAB_QUEUE, LIB_TAB_HISTORY};

        for (int i = 0; i < names.length; i++) {

            final int tab = ids[i];

            libTabButtons[i] = action(names[i], new View.OnClickListener() {

                public void onClick(View v) {

                    libraryTab = tab;

                    refreshLibrary();

                }

            });

            tabs.addView(libTabButtons[i]);

        }

        tabScroll.addView(tabs);

        card.addView(tabScroll);

        return card;

    }



    /** Contenedor con título para cada sección de la biblioteca. */

    private LinearLayout librarySection(String title) {

        LinearLayout section = new LinearLayout(this);

        section.setOrientation(LinearLayout.VERTICAL);

        TextView label = text(title, palette.muted, 11);

        label.setTypeface(null, android.graphics.Typeface.BOLD);

        section.addView(label);

        return section;

    }



    /** Acciones masivas y destructivas fuera de la pantalla principal. */

    private void showLibraryMenu(View anchor) {

        PopupMenu popup = new PopupMenu(this, anchor);

        Menu menu = popup.getMenu();

        final MenuItem analyze = menu.add("ANALIZAR TODO");

        final MenuItem shuffle = menu.add("ALEATORIO");

        shuffle.setCheckable(true);

        shuffle.setChecked(library.isShuffle());

        final MenuItem repeat = menu.add("REPETIR");

        repeat.setCheckable(true);

        repeat.setChecked(library.isRepeat());

        final MenuItem clearQueue = menu.add("LIMPIAR COLA");

        final MenuItem clearHistory = menu.add("LIMPIAR HISTORIAL");

        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {

            public boolean onMenuItemClick(MenuItem item) {

                if (item == analyze) {

                    analyzeAll();

                } else if (item == shuffle) {

                    toggleLibraryShuffle();

                } else if (item == repeat) {

                    toggleLibraryRepeat();

                } else if (item == clearQueue) {

                    library.clearQueue();

                    library.save(MainActivity.this);

                    action("Cola limpia");

                } else if (item == clearHistory) {

                    library.clearHistory();

                    library.save(MainActivity.this);

                    action("Historial limpio");

                }

                return true;

            }

        });

        popup.show();

    }



    private void refreshLibrary() {

        if (library == null) return;

        // Los filtros por BPM/tonalidad necesitan una pista de referencia; si
        // se descargan los decks, se apagan solos en vez de dejar la lista vacía.
        Track reference = filterReference();
        if (reference == null || reference.analysis == null || reference.analysis.bpm <= 0) {
            bpmFilterStep = LibraryFilter.BPM_OFF;
        }
        if (reference == null || Camelot.fromKey(filterKey(reference)).isEmpty()) {
            matchFilterOn = false;
        }
        String searchText = librarySearch == null ? "" : librarySearch.getText().toString();
        library.setViewFilter(searchText, reference, bpmFilterStep, matchFilterOn);
        List<Track> visible = library.sorted(libraryFilter);

        // Con un filtro de BPM/tono activo, las pistas sin analizar quedarian
        // fuera por falta de datos: se analizan de fondo y la lista se ajusta
        // sola al terminar cada una.
        if (bpmFilterStep != LibraryFilter.BPM_OFF || matchFilterOn) {

            int queued = 0;

            for (Track t : library.songs()) {

                if (t.analysis != null || t.uri == null) continue;

                if (queued >= 40) break;

                queueAnalysis(t);

                queued++;

            }

        }

        for (int i = 0; i < libFilterButtons.length; i++) {

            if (libFilterButtons[i] != null) highlight(libFilterButtons[i], i == libraryFilter);

        }

        if (bpmFilterBtn != null) {

            bpmFilterBtn.setText(bpmFilterStep == LibraryFilter.BPM_OFF
                    ? "BPM" : LibraryFilter.bpmLabel(bpmFilterStep));

            highlight(bpmFilterBtn, bpmFilterStep != LibraryFilter.BPM_OFF);

        }

        if (matchFilterBtn != null) {

            String refCamelot = Camelot.fromKey(filterKey(reference));

            matchFilterBtn.setText(refCamelot.isEmpty() ? "MATCH" : "MATCH " + refCamelot);

            highlight(matchFilterBtn, matchFilterOn);

        }

        if (sortBtn != null) sortBtn.setText("ORDEN: " + library.sortName());

        for (int i = 0; i < libTabButtons.length; i++) {

            if (libTabButtons[i] != null) highlight(libTabButtons[i], i == libraryTab);

        }

        if (listsSection != null) listsSection.setVisibility(

                libraryTab == LIB_TAB_LISTS ? View.VISIBLE : View.GONE);

        if (songsSection != null) songsSection.setVisibility(

                libraryTab == LIB_TAB_SONGS || libraryTab == LIB_TAB_LIBRARY

                        ? View.VISIBLE : View.GONE);

        if (queueSection != null) queueSection.setVisibility(

                libraryTab == LIB_TAB_QUEUE ? View.VISIBLE : View.GONE);

        if (historySection != null) historySection.setVisibility(

                libraryTab == LIB_TAB_HISTORY ? View.VISIBLE : View.GONE);

        if (libraryStatus != null) {

            String count = library.hasFilter()

                    ? visible.size() + " de " + library.songs().size() + " canciones"

                    : library.songs().size() + " Canciones";

            if (quickPending > 0) count = count + " · analizando " + quickPending;

            libraryStatus.setText(count + " · "

                    + library.totalDurationLabel() + " · "

                    + library.queue().size() + " en cola");

        }

        if (listsList != null) {

            listsList.removeAllViews();

            List<String> artists = library.artistLists();

            if (artists.isEmpty()) {

                listsList.addView(text("Sin artistas todavía", palette.muted, 11));

            } else {

                for (String artist : artists) {

                    int count = 0;

                    for (Track t : library.songs()) {

                        if (artist.equals(t.artist == null ? "—" : t.artist)) count++;

                    }

                    listsList.addView(text("♪  " + artist + "  ·  " + count + " pistas",

                            palette.text, 12));

                }

            }

        }

        if (upNextText != null) {

            Track next = library.first();

            upNextText.setText(next == null

                    ? "Cola vacía · pulsa INICIAR para cargar desde la biblioteca."

                    : "Siguiente: " + next.label()

                    + "  (+" + Math.max(0, library.queue().size() - 1) + " en cola)");

        }

        if (songList != null) {

            songList.removeAllViews();

            List<Track> list = visible;

            if (list.isEmpty()) {

                songList.addView(text(library.hasFilter()

                        ? "Nada coincide con la búsqueda o el filtro."

                        : "Sin pistas aquí. Pulsa AGREGAR.", palette.muted, 11));

            } else {

                for (int i = 0; i < list.size(); i++) {

                    songList.addView(trackRow(list.get(i), false, -1));

                }

            }

        }

        if (queueList != null) {

            queueList.removeAllViews();

            if (library.queue().isEmpty()) {

                queueList.addView(text("Cola vacía", palette.muted, 11));

            } else {

                for (int i = 0; i < library.queue().size(); i++) {

                    queueList.addView(trackRow(library.queue().get(i), true, i));

                }

            }

        }

        if (historyList != null) {

            historyList.removeAllViews();

            List<Track> played = library.history();

            if (played.isEmpty()) {

                historyList.addView(text("Todavía no sonó nada", palette.muted, 11));

            } else {

                for (int i = played.size() - 1; i >= 0; i--) {

                    historyList.addView(trackRow(played.get(i), false, -2));

                }

            }

        }

    }



    /** Fila de canción estilo djay: carátula, título, BPM/duración y ⋮. */

    private View trackRow(final Track t, final boolean inQueue, final int index) {

        LinearLayout r = row();

        r.setMinimumHeight(dp(58));

        r.setPadding(dp(2), dp(6), dp(2), dp(6));

        r.setBackground(rounded(palette.surfaceAlt, 10));

        LinearLayout.LayoutParams rp = matchWidth();

        rp.setMargins(0, 0, 0, dp(6));

        r.setLayoutParams(rp);



        if (inQueue) {

            r.setTag(Integer.valueOf(index));

            r.setOnLongClickListener(new View.OnLongClickListener() {

                public boolean onLongClick(View v) {

                    v.startDrag(null, new View.DragShadowBuilder(v), v.getTag(), 0);

                    return true;

                }

            });

            r.setOnDragListener(new View.OnDragListener() {

                public boolean onDrag(View v, DragEvent event) {

                    if (event.getAction() != DragEvent.ACTION_DROP) return false;

                    Object from = event.getLocalState();

                    Object to = v.getTag();

                    if (!(from instanceof Integer) || !(to instanceof Integer)) return false;

                    library.moveInQueue(((Integer) from).intValue(), ((Integer) to).intValue());

                    library.save(MainActivity.this);

                    action("Cola reordenada");

                    return true;

                }

            });

        }



        TextView cover = text(coverLabel(t.name), palette.accent(inQueue ? "B" : "A"), 13);

        cover.setGravity(Gravity.CENTER);

        cover.setTypeface(null, android.graphics.Typeface.BOLD);

        cover.setBackground(rounded(palette.line, 10));

        cover.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));

        r.addView(cover);

        r.addView(spacerWidth(dp(8)));



        LinearLayout info = new LinearLayout(this);

        info.setOrientation(LinearLayout.VERTICAL);

        info.setLayoutParams(weight());

        TextView title = text(t.name, palette.text, 13);

        title.setTypeface(null, android.graphics.Typeface.BOLD);

        title.setMaxLines(1);

        title.setEllipsize(TextUtils.TruncateAt.END);

        info.addView(title);

        String bpm = t.analysis != null && t.analysis.bpm > 0

                ? String.format("%.0f BPM", t.analysis.bpm) : "BPM --";

        String dur = t.analysis != null && t.analysis.durationSec > 0

                ? clock(t.analysis.durationSec) : "--:--";

        String artist = t.artist == null || t.artist.isEmpty() ? "—" : t.artist;

        // En la lista se lee en Camelot (8A), igual que en el deck; si la pista
        // no tiene tonalidad analizada se deja el texto crudo.
        String camelotKey = Camelot.fromKey(filterKey(t));

        String key = camelotKey.isEmpty()
                ? (t.key == null || t.key.isEmpty() ? "—" : t.key) : camelotKey;

        info.addView(text(artist + "  ·  KEY " + key, palette.muted, 10));

        info.addView(text((inQueue ? (index + 1) + ". " : "")

                + bpm + "  ·  " + dur + (t.favorite ? "  ·  ♥" : ""), palette.muted, 10));

        r.addView(info);



        Button more = action("⋮", new View.OnClickListener() {

            public void onClick(View v) { showTrackMenu(v, t, inQueue, index); }

        });

        more.setMinWidth(dp(30));

        r.addView(more);

        r.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) { loadTrack(deckA, t); }

        });

        return r;

    }



    /** Iniciales para la carátula generada, sin recursos del original. */

    private static String coverLabel(String name) {

        if (name == null || name.trim().isEmpty()) return "♪";

        String clean = name.replaceAll("\\.[^.]+$", "").trim();

        String[] words = clean.split("[\\s_\\-]+");

        StringBuilder sb = new StringBuilder();

        for (String w : words) {

            if (w.isEmpty()) continue;

            sb.append(Character.toUpperCase(w.charAt(0)));

            if (sb.length() == 2) break;

        }

        return sb.length() == 0 ? "♪" : sb.toString();

    }



    /** Acciones por canción fuera de la fila: la lista queda limpia y legible. */

    private void showTrackMenu(final View anchor, final Track t,

                               final boolean inQueue, final int index) {

        PopupMenu popup = new PopupMenu(this, anchor);

        Menu menu = popup.getMenu();

        final MenuItem playA = menu.add("▶ CARGAR EN DECK A");

        final MenuItem playB = menu.add("▶ CARGAR EN DECK B");

        final MenuItem queue = menu.add(inQueue ? "QUITAR DE LA COLA" : "+ AÑADIR A LA COLA");

        final MenuItem fav = menu.add(t.favorite ? "QUITAR FAVORITO" : "♥ FAVORITO");

        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {

            public boolean onMenuItemClick(MenuItem item) {

                if (item == playA) {

                    loadTrack(deckA, t);

                } else if (item == playB) {

                    loadTrack(deckB, t);

                } else if (item == queue) {

                    if (inQueue) library.removeFromQueue(index); else library.enqueue(t);

                    library.save(MainActivity.this);

                    action(inQueue ? "Pista quitada de la cola" : "Añadida a la cola: " + t.name);

                } else if (item == fav) {

                    library.toggleFavorite(t);

                    library.save(MainActivity.this);

                    action(t.favorite ? "Favorita: " + t.name : "Ya no es favorita: " + t.name);

                }

                return true;

            }

        });

        popup.show();

    }



    private void loadTrack(DeckView deck, Track t) {

        if (!library.songs().contains(t)) library.add(t);

        deck.load(t);

        onDeckChanged(deck);

        analyzeTrack(t);

        updateAutomixRanges();

        action("Deck " + deck.id + ": " + t.name);

        library.save(this);

    }



    private void requestLibraryFiles() {

        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);

        i.addCategory(Intent.CATEGORY_OPENABLE);

        i.setType("audio/*");

        // WAV, FLAC, AIFF y OGG aparte: algunos gestores no los meten dentro
        // de "audio/*" y el deck tambien los decodifica.
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "audio/wav",
                "audio/x-wav", "audio/flac", "audio/x-flac", "audio/aiff",
                "audio/x-aiff", "audio/ogg"});

        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION

                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        startActivityForResult(i, REQ_LIBRARY);

    }



    /** Lee la música del teléfono con MediaStore (lo que hace djay al abrir la biblioteca). */
    private void scanPhoneLibrary() {

        if (!PhoneLibrary.hasPermission(this)) {

            status("Permiso necesario para leer la música del móvil");

            requestPermissions(PhoneLibrary.permissions(), PhoneLibrary.REQ_AUDIO);

            return;

        }

        status("Leyendo la biblioteca del móvil…");

        new Thread(new Runnable() {

            public void run() {

                final List<Track> found = PhoneLibrary.scan(MainActivity.this);

                handler.post(new Runnable() {

                    public void run() {

                        int added = library.addAll(found);

                        library.save(MainActivity.this);

                        refreshLibrary();

                        if (found.isEmpty()) {

                            toast("No hay música en el almacenamiento del móvil");

                        } else {

                            toast(added + " nuevas de " + found.size()
                                    + " canciones del móvil");

                        }

                    }

                });

            }

        }).start();

    }


    private void setLibraryFilter(int filter) {

        libraryFilter = filter;

        refreshLibrary();

    }



    /** Pista de referencia de los filtros: la que suena en un deck, A primero. */
    private Track filterReference() {
        Track t = deckA == null ? null : deckA.currentTrack();

        if (t == null && deckB != null) t = deckB.currentTrack();

        return t;

    }

    /**
     * true si el archivo de la pista ya no está. Solo se da por perdida cuando
     * el proveedor responde "no encontrado": un fallo de permiso, un codec
     * raro o un archivo ocupado no deben borrar nada de la biblioteca.
     */
    private boolean fileGone(Track t) {
        if (t == null) return false;
        if (t.uri == null) return true;
        android.content.res.AssetFileDescriptor afd = null;
        try {
            afd = getContentResolver().openAssetFileDescriptor(t.uri, "r");
            return false;
        } catch (java.io.FileNotFoundException e) {
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (afd != null) {
                try {
                    afd.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Quita una pista de la biblioteca si su archivo ya no existe. */
    private void dropIfGone(final Track t) {
        if (t == null || library == null) return;
        new Thread(new Runnable() {
            public void run() {
                if (!fileGone(t)) return;
                handler.post(new Runnable() {
                    public void run() {
                        String label = t.name == null || t.name.trim().isEmpty()
                                ? "una pista" : t.name;
                        if (!library.remove(t)) return;
                        library.save(MainActivity.this);
                        refreshLibrary();
                        toast("Quitada de la biblioteca " + label
                                + ": el archivo ya no está en el móvil");
                    }
                });
            }
        }).start();
    }

    /**
     * Barrido de arranque: las pistas cuyo archivo se borró o se movió dejan de
     * ocupar una fila (y de contar en "N canciones"). Va en segundo plano porque
     * abre cada URI una vez.
     */
    private void pruneMissingTracks() {
        if (library == null) return;
        new Thread(new Runnable() {
            public void run() {
                final List<Track> gone = new ArrayList<>();
                for (Track t : library.songs()) {
                    if (fileGone(t)) gone.add(t);
                }
                if (gone.isEmpty()) return;
                handler.post(new Runnable() {
                    public void run() {
                        int n = 0;
                        for (Track t : gone) {
                            if (library.remove(t)) n++;
                        }
                        if (n <= 0) return;
                        library.save(MainActivity.this);
                        refreshLibrary();
                        toast(n == 1
                                ? "Quitada 1 pista que ya no está en el móvil"
                                : "Quitadas " + n + " pistas que ya no están en el móvil");
                    }
                });
            }
        }).start();
    }

    private void cycleBpmFilter() {
        Track ref = filterReference();

        if (ref == null || ref.analysis == null || ref.analysis.bpm <= 0) {

            action("Carga una pista en un deck para filtrar por BPM");

            return;

        }

        bpmFilterStep = (bpmFilterStep + 1) % LibraryFilter.BPM_STEPS;

        refreshLibrary();

        action("Filtro " + LibraryFilter.bpmLabel(bpmFilterStep));

    }

    private void toggleMatchFilter() {

        Track ref = filterReference();

        if (!matchFilterOn && (ref == null || Camelot.fromKey(filterKey(ref)).isEmpty())) {

            action("Carga una pista con tonalidad para buscar match");

            return;

        }

        matchFilterOn = !matchFilterOn;

        refreshLibrary();

        action(matchFilterOn ? "Match armónico activado" : "Match armónico desactivado");

    }

    private static String filterKey(Track t) {

        if (t == null) return null;

        if (t.analysis != null && t.analysis.key != null) return t.analysis.key;

        return t.key;

    }



    private void toggleLibraryShuffle() {

        boolean value = !library.isShuffle();

        library.setShuffle(value);

        automix.setShuffle(value);

        library.save(this);

        refreshAutomixButtons();

    }



    private void toggleLibraryRepeat() {

        boolean value = !library.isRepeat();

        library.setRepeat(value);

        automix.setRepeat(value);

        library.save(this);

    }



    private void analyzeAll() {

        final List<Track> pending = new ArrayList<>();

        for (Track t : library.songs()) {

            if (t.analysis == null || t.analysis.grid == null) pending.add(t);

        }

        if (pending.isEmpty()) {

            onStatus("Toda la biblioteca ya está analizada.");

            return;

        }

        onStatus("Analizando " + pending.size() + " pistas…");

        if (libraryProgress != null) {

            libraryProgress.setVisibility(View.VISIBLE);

            libraryProgress.setMax(pending.size());

            libraryProgress.setProgress(0);

        }

        executor.execute(new Runnable() {

            public void run() {

                int done = 0;

                for (Track t : pending) {

                    analyze(t);

                    done++;

                    final int progress = done;

                    handler.post(new Runnable() {

                        public void run() {

                            if (libraryProgress != null) libraryProgress.setProgress(progress);

                            onStatus("Analizando " + progress + "/" + pending.size() + " pistas…");

                        }

                    });

                }

                handler.post(new Runnable() {

                    public void run() {

                        updateAutomixRanges();

                        refreshLibrary();

                        if (libraryProgress != null) libraryProgress.setVisibility(View.GONE);

                        action("Biblioteca analizada: " + pending.size() + " pistas");

                    }

                });

            }

        });

    }



    private void analyzeTrack(final Track t) {

        if (t == null || t.uri == null) return;

        // Con la rejilla ya cargada solo falta el mapa de compases, que no
        // bloquea nada: se lanza la pasada profunda y ya esta.
        if (t.analysis != null && t.analysis.grid != null) {

            ensureDeep(t);

            return;

        }

        // Primero la rejilla (rapida): quantize, beat jump y loops quedan
        // usables en cuanto llega, sin esperar a la energia por compas.
        executor.execute(new Runnable() {

            public void run() {

                analyze(t);

                handler.post(new Runnable() {

                    public void run() {

                        if (deckA.currentTrack() == t) deckA.setAnalysis(t.analysis);

                        if (deckB.currentTrack() == t) deckB.setAnalysis(t.analysis);

                        updateAutomixRanges();

                        refreshLibrary();

                        savedBpm = (int) (t.analysis != null ? t.analysis.bpm : 0);

                        if (savedBpm > 0) {

                            settings.edit().putFloat("saved_bpm", savedBpm).apply();

                            action("BPM guardado: " + savedBpm);

                        }

                        // Los compases van despues, sin competir por la CPU con
                        // la decodificacion que acaba de terminar.
                        ensureDeep(t);

                    }

                });

            }

        });

    }



    /**
     * Analisis rapido lanzado desde la biblioteca: sin toasts ni cambios en los
     * decks, solo para que los filtros de BPM/tono tengan datos que comparar.
     */
    private void queueAnalysis(final Track t) {

        if (t == null || t.analysis != null || t.uri == null) return;

        final String key = t.uri.toString();

        if (!quickQueued.add(key)) return;

        quickPending++;

        executor.execute(new Runnable() {

            public void run() {

                analyze(t);

                handler.post(new Runnable() {

                    public void run() {

                        // No se quita de quickQueued: si el archivo no se puede
                        // leer no queremos reintentarlo en bucle con cada refresco.

                        if (quickPending > 0) quickPending--;

                        if (t.analysis != null) library.save(MainActivity.this);

                        refreshLibrary();

                    }

                });

            }

        });

    }



    private void analyze(Track t) {

        // La rejilla es lo que hace falta para los controles musicales: si el
        // BPM vino de la biblioteca (o de una cache vieja sin fase) hay que
        // decodificar una vez para tenerla. Con rejilla no se repite nada.
        if (t == null || t.uri == null) return;

        if (t.analysis != null && t.analysis.grid != null) return;

        try {

            t.analysis = AudioAnalyzer.analyze(this, t.uri);

        } catch (Exception e) {

            final String msg = e.getMessage() == null ? "error" : e.getMessage();

            handler.post(new Runnable() {

                public void run() {

                    Toast.makeText(MainActivity.this, "Análisis: " + msg, Toast.LENGTH_SHORT).show();

                }

            });

        }

    }



    /**
     * Pasada profunda en segundo plano: energia por compas y mapa de
     * secciones. Solo una vez por pista; el resultado se guarda en cache y al
     * reiniciar vuelve desde Library.load sin volver a decodificar.
     */
    private void ensureDeep(final Track t) {
        if (t == null || t.uri == null || deepExecutor.isShutdown()) return;
        if (t.analysis != null && t.analysis.deep) return;
        final String id = t.uri.toString();
        if (!deepQueued.add(id)) return;
        deepExecutor.execute(new Runnable() {
            public void run() {
                AudioAnalyzer.Result deep = null;
                try {
                    deep = AudioAnalyzer.analyzeDeep(MainActivity.this, t.uri);
                } catch (Exception e) {
                    Log.d("NeuroMix", "deep " + id + ": " + e);
                }
                final AudioAnalyzer.Result result = deep;
                handler.post(new Runnable() {
                    public void run() {
                        deepQueued.remove(id);
                        if (result == null) return;
                        t.analysis = result;
                        if (deckA.currentTrack() == t) deckA.setAnalysis(result);
                        if (deckB.currentTrack() == t) deckB.setAnalysis(result);
                        refreshLibrary();
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------

    // Fase 3: FX/Pads, REC y ajustes

    // ------------------------------------------------------------------



    private LinearLayout buildFx() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("FX  ·  PADS", palette.highlight, 15);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        String[] fxNames = {"BASS", "EQ", "REVERB"};

        for (int d = 0; d < 2; d++) {

            final int di = d;

            final String deckId = d == 0 ? "A" : "B";

            card.addView(text("DECK " + deckId, palette.accent(deckId), 12));



            HorizontalScrollView fxScroll = new HorizontalScrollView(this);

            LinearLayout fxRow = row();

            for (int f = 0; f < fxNames.length; f++) {

                final int fi = f;

                final String type = fxNames[f];

                fxButtons[d][f] = action(type, new View.OnClickListener() {

                    public void onClick(View v) {

                        DeckView deck = deck(deckId);

                        boolean on = !deck.isFx(type);

                        deck.setFx(type, on);

                        highlight(fxButtons[di][fi], on);

                        action("FX " + type + " " + (on ? "ON" : "OFF") + " · deck " + deckId);

                    }

                });

                fxRow.addView(fxButtons[d][f]);

            }

            fxScroll.addView(fxRow);

            card.addView(fxScroll);



            HorizontalScrollView padScroll = new HorizontalScrollView(this);

            LinearLayout padRow = row();

            for (int p = 0; p < 4; p++) {

                final int pi = p;

                padButtons[d][p] = action("PAD " + (p + 1), new View.OnClickListener() {

                    public void onClick(View v) { tapPad(di, pi, deckId); }

                });

                padButtons[d][p].setOnLongClickListener(new View.OnLongClickListener() {

                    public boolean onLongClick(View v) {

                        padPos[di][pi] = -1;

                        padButtons[di][pi].setText("PAD " + (pi + 1));

                        action("Pad " + (pi + 1) + " borrado · deck " + deckId);

                        return true;

                    }

                });

                padRow.addView(padButtons[d][p]);

            }

            padScroll.addView(padRow);

            card.addView(padScroll);

        }

        card.addView(paragraph("PAD: primer toque guarda la posición, segundo salta."

                + " Mantén pulsado para borrar.", palette.muted, 10));

        return card;

    }



    private void tapPad(int di, int pi, String deckId) {

        DeckView deck = deck(deckId);

        if (padPos[di][pi] < 0) {

            padPos[di][pi] = deck.positionSec();

            padButtons[di][pi].setText("PAD " + (pi + 1) + " ●");

            action(String.format("Pad %d guardado · %s · %.1f s", pi + 1, deckId, padPos[di][pi]));

        } else {

            deck.seek(padPos[di][pi]);

            action(String.format("Pad %d → %s · %.1f s", pi + 1, deckId, padPos[di][pi]));

        }

    }



    private LinearLayout buildRec() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("REC  ·  REGISTRO DE SESIÓN", palette.highlight, 15);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        recStatus = text("Detenido.", palette.text, 12);

        recStatus.setLayoutParams(matchWidth());

        card.addView(recStatus);

        recPreview = text("—", palette.muted, 10);

        recPreview.setLayoutParams(matchWidth());

        card.addView(recPreview);



        HorizontalScrollView scroll = new HorizontalScrollView(this);

        LinearLayout buttons = row();

        recStartBtn = action("INICIAR REC", new View.OnClickListener() {

            public void onClick(View v) { toggleRec(); }

        });

        buttons.addView(recStartBtn);

        buttons.addView(action("COPIAR LOG", new View.OnClickListener() {

            public void onClick(View v) {

                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);

                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("NeuMix sesión", recLog.toString()));

                action("Registro copiado al portapapeles");

            }

        }));

        buttons.addView(action("LIMPIAR", new View.OnClickListener() {

            public void onClick(View v) { recLog.setLength(0); refreshRecUi(); }

        }));

        scroll.addView(buttons);

        card.addView(scroll);

        card.addView(paragraph("Android 10+: guarda la mezcla en WAV con permiso de captura."

                + " Versiones anteriores: registro de acciones con marca de tiempo.",

                palette.muted, 10));

        refreshRecUi();

        return card;

    }



    private void toggleRec() {

        // El estado de verdad esta en el servicio: si la Activity se recreo
        // (paso por el dialogo de captura, giro, o el sistema la recupero),
        // el campo local se quedo atras y el boton decia INICIAR con el WAV
        // ya grabando. Se sincroniza antes de decidir.
        syncRecState();

        if (recording) {

            stopRec();

            return;

        }

        if (Build.VERSION.SDK_INT >= 29) {

            MediaProjectionManager manager =

                    (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);

            if (manager != null) {

                onStatus("Confirma la captura para guardar la mezcla en WAV.");

                startActivityForResult(manager.createScreenCaptureIntent(), REQ_REC_PROJECTION);

                return;

            }

        }

        startRecSession(false, 0, null);

    }



    private void startRecSession(boolean withMixdown, int resultCode, Intent data) {

        recording = true;

        recStartedAt = System.currentTimeMillis();

        recLog.setLength(0);

        recLog.append("START sesión NeuroMix IA · ")

                .append(withMixdown ? "WAV + registro" : "solo registro").append('\n');

        if (withMixdown && Build.VERSION.SDK_INT >= 29) {

            Intent service = new Intent(this, RecService.class);

            service.setAction(RecService.ACTION_START);

            service.putExtra("resultCode", resultCode);

            service.putExtra("data", data);

            try {

                if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);

                else startService(service);

                mixdownActive = true;

            } catch (Exception e) {

                mixdownActive = false;

                toast("No se pudo iniciar la captura: " + e.getMessage());

            }

        }

        action("REC iniciado" + (mixdownActive ? " · WAV" : " · registro"));

        refreshRecUi();

    }



    private void stopRec() {

        // Aunque mixdownActive se perdiera al recrear la Activity, si el
        // servicio sigue capturando hay que mandarle el STOP igual.
        if (mixdownActive || RecService.running) {

            Intent service = new Intent(this, RecService.class);

            service.setAction(RecService.ACTION_STOP);

            try { startService(service); } catch (Exception ignored) { }

            mixdownActive = false;

        }

        recording = false;

        recLog.append("STOP sesión\n");

        action("REC detenido");

        refreshRecUi();

    }



    /** El servicio es la fuente de verdad del WAV en curso. */
    private void syncRecState() {

        if (RecService.running) {

            if (!recording || !mixdownActive) {

                recording = true;

                mixdownActive = true;

                recStartedAt = RecService.startedAt > 0

                        ? RecService.startedAt : System.currentTimeMillis();

            }

        } else if (mixdownActive) {

            // El servicio cerro el WAV por su cuenta (fin de proyeccion).

            mixdownActive = false;

            recording = false;

        }

    }



    private void refreshRecUi() {

        syncRecState();

        if (recStartBtn == null) return;

        recStartBtn.setText(recording ? "DETENER REC" : "INICIAR REC");

        highlight(recStartBtn, recording);

        if (recStatus == null) return;

        long s = recording ? (System.currentTimeMillis() - recStartedAt) / 1000 : 0;

        String out = RecService.outputPath;

        if (recording && mixdownActive) {

            recStatus.setText(String.format("WAV %02d:%02d · %d eventos%s", s / 60, s % 60,

                    recLog.toString().split("\n").length,

                    out == null ? "" : " · " + out));

        } else if (recording) {

            recStatus.setText(String.format("Registro %02d:%02d · %d eventos",

                    s / 60, s % 60, recLog.toString().split("\n").length));

        } else {

            recStatus.setText(out == null

                    ? "Detenido · " + recLog.length() + " caracteres de registro"

                    : "Detenido · WAV: " + out);

        }

    }



    private LinearLayout buildSettings() {

        LinearLayout card = card(palette.surfaceAlt);

        TextView head = text("AJUSTES", palette.highlight, 15);

        head.setTypeface(null, android.graphics.Typeface.BOLD);

        card.addView(head);



        settingsStatus = text(settingsLine(), palette.text, 12);

        card.addView(settingsStatus);



        // Navegación real observada en djay (sin "Mi djay": es una cuenta).

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);

        LinearLayout tabs = row();

        String[] names = {"General", "Sonido", "Automix", "Biblioteca", "Avanzado", "MIDI"};

        for (int i = 0; i < names.length; i++) {

            final int section = i;

            settingsTabButtons[i] = action(names[i], new View.OnClickListener() {

                public void onClick(View v) { showSettingsSection(section); }

            });

            tabs.addView(settingsTabButtons[i]);

        }

        tabScroll.addView(tabs);

        card.addView(tabScroll);



        settingsSections[0] = buildSettingsGeneral();

        settingsSections[1] = buildSettingsSonido();

        settingsSections[2] = buildSettingsAutomix();

        settingsSections[3] = buildSettingsBiblioteca();

        settingsSections[4] = buildSettingsAvanzado();

        settingsSections[5] = buildSettingsMidi();

        settingsBody = new LinearLayout(this);

        settingsBody.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < settingsSections.length; i++) {

            settingsBody.addView(settingsSections[i], matchWidth());

        }

        card.addView(settingsBody, matchWidth());

        showSettingsSection(settingsSection);

        refreshMidiUi();

        return card;

    }



    private void showSettingsSection(int section) {

        settingsSection = Math.max(0, Math.min(settingsSections.length - 1, section));

        for (int i = 0; i < settingsTabButtons.length; i++) {

            if (settingsTabButtons[i] != null) {

                highlight(settingsTabButtons[i], i == settingsSection);

            }

        }

        for (int i = 0; i < settingsSections.length; i++) {

            if (settingsSections[i] != null) {

                settingsSections[i].setVisibility(

                        i == settingsSection ? View.VISIBLE : View.GONE);

            }

        }

    }



    private LinearLayout settingsSectionView(String title) {

        LinearLayout section = new LinearLayout(this);

        section.setOrientation(LinearLayout.VERTICAL);

        section.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView label = text(title, palette.muted, 11);

        label.setTypeface(null, android.graphics.Typeface.BOLD);

        section.addView(label);

        return section;

    }



    private int defaultIndex(String key) {

        if ("am_duration_mode".equals(key)) return 1; // djay: Manual

        if ("am_tempo".equals(key)) return 3; // djay: Automático

        if ("snd_output_margin".equals(key)) return 2; // djay: Ninguno

        if ("snd_filter".equals(key)) return 2; // djay: Alto

        return 0;

    }



    /** Selector en ciclo con el texto y la preferencia que corresponda. */

    private Button settingsOption(final LinearLayout host, final String label,

                                  final String[] values, final String key) {

        int index = settings.getInt(key, defaultIndex(key)) % values.length;

        if (index < 0) index = 0;

        final Button button = action(label + ": " + values[index],

                new View.OnClickListener() {

            public void onClick(View v) {

                int next = (settings.getInt(key, defaultIndex(key)) + 1) % values.length;

                settings.edit().putInt(key, next).apply();

                ((Button) v).setText(label + ": " + values[next]);

                action(label + ": " + values[next]);

            }

        });

        host.addView(button);

        return button;

    }



    private Button settingsToggle(final LinearLayout host, final String label,

                                  final String key) {

        final boolean initial = settings.getBoolean(key, false);

        final Button button = action(label + ": " + (initial ? "ON" : "OFF"),

                new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean(key, false);

                settings.edit().putBoolean(key, on).apply();

                ((Button) v).setText(label + ": " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                action(label + ": " + (on ? "ON" : "OFF"));

            }

        });

        highlight(button, initial);

        host.addView(button);

        return button;

    }



    private LinearLayout buildSettingsGeneral() {

        LinearLayout s = settingsSectionView("GENERAL");



        // --- Carga de canciones ---

        settingsToggle(s, "Iniciar reproducción", "gen_start_play");

        settingsToggle(s, "Restablecer EQ, FX, tempo", "gen_reset_eq");

        settingsToggle(s, "Restablecer controles de Neural Mix", "gen_reset_neural");

        settingsToggle(s, "Proteger disco activo", "gen_protect_disk");

        settingsOption(s, "Ir a Cue Point",

                new String[]{"Desactivado", "Start CUE", "Cue Point 1",

                        "Primer Cue Point (1-16)"}, "gen_cue");

        settingsOption(s, "Activar loop",

                new String[]{"Desactivado", "Saved Loop 1", "Primer Saved Loop (1-8)",

                        "Primer Cue Loop (1-16)"}, "gen_loop");



        // --- Modo del Sync ---

        settingsOption(s, "Tipo de sincronización",

                new String[]{"Golpes y golpes por minuto", "Solo golpes por minuto"},

                "gen_sync_type");

        settingsOption(s, "Intervalo de sincronización",

                new String[]{"1 tiempo", "4 tiempos"}, "gen_sync_interval");

        settingsToggle(s, "Mantener sync después de pausa, scratch o salto de cue",

                "gen_keep_sync");

        settingsToggle(s, "Mantener sync al cargar la canción", "gen_sync_on_load");

        settingsToggle(s, "Restablecer tempo al desactivar sync", "gen_reset_tempo");



        // --- Control de tempo ---

        settingsOption(s, "Rango",

                new String[]{"4%", "6%", "8%", "10%", "16%", "25%", "50%", "75%"},

                "gen_tempo_range");

        final Button invertSliderBtn = settingsToggle(s, "Invertir slider", "gen_invert_slider");
        invertSliderBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !settings.getBoolean("gen_invert_slider", false);
                settings.edit().putBoolean("gen_invert_slider", on).apply();
                invertTempoSlider = on;
                ((Button) v).setText("Invertir slider: " + (on ? "ON" : "OFF"));
                highlight((Button) v, on);
                applyTempoRange(true);
                action("Invertir slider: " + (on ? "ON" : "OFF"));
            }
        });



        tempoRangeBtn = action("RANGO DE TEMPO: " + tempoRangeLabel(),

                new View.OnClickListener() {

            public void onClick(View v) {

                tempoRangeIndex = (tempoRangeIndex + 1) % TEMPO_RANGES.length;

                applyTempoRange(true);

            }

        });

        s.addView(tempoRangeBtn);



        // --- Reproducir / Pausa ---

        final Button playDelayBtn = settingsOption(s, "Retraso de reproducción",

                new String[]{"0.0 s", "0.2 s", "0.4 s", "0.6 s", "0.8 s", "1.0 s",

                        "1.5 s", "2.0 s"}, "gen_play_delay");

        playDelayBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("gen_play_delay", 0) + 1) % 8;

                String[] vals = {"0.0 s", "0.2 s", "0.4 s", "0.6 s", "0.8 s", "1.0 s", "1.5 s", "2.0 s"};

                long[] ms = {0, 200, 400, 600, 800, 1000, 1500, 2000};

                settings.edit().putInt("gen_play_delay", idx).apply();

                deckA.setPlayDelay(ms[idx]); deckB.setPlayDelay(ms[idx]);

                ((Button) v).setText("Retraso de reproducción: " + vals[idx]);

                action("Retraso de reproducción: " + vals[idx]);

            }

        });

        final Button pauseDelayBtn = settingsOption(s, "Retraso de pausa",

                new String[]{"0.0 s", "0.2 s", "0.4 s", "0.6 s", "0.8 s", "1.0 s",

                        "1.5 s", "2.0 s"}, "gen_pause_delay");

        pauseDelayBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("gen_pause_delay", 3) + 1) % 8;

                String[] vals = {"0.0 s", "0.2 s", "0.4 s", "0.6 s", "0.8 s", "1.0 s", "1.5 s", "2.0 s"};

                long[] ms = {0, 200, 400, 600, 800, 1000, 1500, 2000};

                settings.edit().putInt("gen_pause_delay", idx).apply();

                deckA.setPauseDelay(ms[idx]); deckB.setPauseDelay(ms[idx]);

                ((Button) v).setText("Retraso de pausa: " + vals[idx]);

                action("Retraso de pausa: " + vals[idx]);

            }

        });



        // --- Crossfader FX ---

        settingsToggle(s, "Reproducción automática al mover el crossfader",

                "gen_xfade_autoplay");

        settingsOption(s, "Modo de sincronización",

                new String[]{"Desactivado", "Sync", "Sync + Mezcla de tempo"},

                "gen_xfade_sync");



        return s;

    }



    private LinearLayout buildSettingsSonido() {

        LinearLayout s = settingsSectionView("SONIDO");



        // Salida activa y dispositivos USB: lo que djay muestra en Sonido.

        audioRouteStatus = text("SALIDA: leyendo…", palette.text, 12);

        s.addView(audioRouteStatus);

        s.addView(paragraph("Los cambios de salida (auriculares, Bluetooth, USB) "
                + "se detectan solos y se avisan en pantalla.", palette.muted, 10));

        s.addView(action("ACTUALIZAR SALIDA", new View.OnClickListener() {

            public void onClick(View v) {

                if (audioRoute != null) audioRoute.refresh(false, false);

                refreshAudioRouteUi();

            }

        }));



        final Button xfadeCurveBtn = settingsOption(s, "Crossfader curva",

                new String[]{"Estándar", "Lineal", "Energía constante", "Inmerso", "Corte"},

                "snd_xfade_curve");

        xfadeCurveBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("snd_xfade_curve", 0) + 1) % 5;

                String[] vals = {"Estándar", "Lineal", "Energía constante", "Inmerso", "Corte"};

                settings.edit().putInt("snd_xfade_curve", idx).apply();

                ((Button) v).setText("Crossfader curva: " + vals[idx]);

                // Aplicar la curva del crossfader.

                crossCurve = idx % 3; // 0=Estándar, 1=Lineal, 2=Corte

                if (idx == 2) crossCurve = 0; // Energía constante

                else if (idx == 3) crossCurve = 2; // Inmerso → Corte

                else if (idx == 4) crossCurve = 2; // Corte

                curveBtn.setText("CROSSFADER CURVA: " + curveName());

                settingsStatus.setText(settingsLine());

                settings.edit().putInt("cross_curve", crossCurve).apply();

                applyCross();

                action("Crossfader curva: " + vals[idx]);

            }

        });

        final Button lineFaderBtn = settingsOption(s, "Linefader curva",
                new String[]{"Estándar", "Lineal", "Cut"}, "snd_line_curve");
        lineFaderBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int idx = (settings.getInt("snd_line_curve", 0) + 1) % 3;
                String[] vals = {"Estándar", "Lineal", "Cut"};
                settings.edit().putInt("snd_line_curve", idx).apply();
                lineFaderCurve = idx;
                ((Button) v).setText("Linefader curva: " + vals[idx]);
                applyAudioSettings(true);
                action("Linefader curva: " + vals[idx]);
            }
        });

        final Button eqTypeBtn = settingsOption(s, "Tipo de ecualizador",

                new String[]{"Clásico", "Isolator"}, "snd_eq");

        eqTypeBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("snd_eq", 0) + 1) % 2;

                String[] vals = {"Clásico", "Isolator"};

                settings.edit().putInt("snd_eq", idx).apply();

                ((Button) v).setText("Tipo de ecualizador: " + vals[idx]);

                applyAudioSettings(true);

                action("Tipo de ecualizador: " + vals[idx]);

            }

        });

        final Button filterResBtn = settingsOption(s, "Resonancia del filtro",

                new String[]{"Bajo", "Medio", "Alto"}, "snd_filter");

        filterResBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("snd_filter", 2) + 1) % 3;

                String[] vals = {"Bajo", "Medio", "Alto"};

                settings.edit().putInt("snd_filter", idx).apply();

                ((Button) v).setText("Resonancia del filtro: " + vals[idx]);

                applyAudioSettings(true);

                action("Resonancia del filtro: " + vals[idx]);

            }

        });

        final Button keyLockBtn = action("Key lock: ON", new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !settings.getBoolean("snd_keylock", true);
                settings.edit().putBoolean("snd_keylock", on).apply();
                ((Button) v).setText("Key lock: " + (on ? "ON" : "OFF"));
                highlight((Button) v, on);
                deckA.setKeyLock(on);
                deckB.setKeyLock(on);
                action("Key lock: " + (on ? "ON" : "OFF"));
            }
        });
        highlight(keyLockBtn, settings.getBoolean("snd_keylock", true));
        s.addView(keyLockBtn);

        final Button fxRouteBtn = settingsOption(s, "Ruta FX",
                new String[]{"Pre-fader", "Post-fader"}, "snd_fx_route");
        fxRouteBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int idx = (settings.getInt("snd_fx_route", 1) + 1) % 2;
                String[] vals = {"Pre-fader", "Post-fader"};
                settings.edit().putInt("snd_fx_route", idx).apply();
                fxRoutePost = (idx == 1);
                ((Button) v).setText("Ruta FX: " + vals[idx]);
                applyAudioSettings(true);
                action("Ruta FX: " + vals[idx]);
            }
        });



        final Button autoGainBtn = settingsToggle(s, "Gain Automático", "snd_autogain");

        // Igual que el limitador: el motor arranca con gain automatico ON.
        boolean autoGainInitial = settings.getBoolean("snd_autogain", true);
        autoGainBtn.setText("Gain Autom\u00e1tico: " + (autoGainInitial ? "ON" : "OFF"));
        highlight(autoGainBtn, autoGainInitial);

        autoGainBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("snd_autogain", true);

                settings.edit().putBoolean("snd_autogain", on).apply();

                ((Button) v).setText("Gain Automático: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                applyAudioSettings(true);

                action("Gain Automático: " + (on ? "ON" : "OFF"));

            }

        });

        final Button unlinkGainBtn = settingsToggle(s, "Desvincular ganancia del controlador y de pantalla",
                "snd_unlink_gain");
        unlinkGainBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !settings.getBoolean("snd_unlink_gain", false);
                settings.edit().putBoolean("snd_unlink_gain", on).apply();
                unlinkGain = on;
                ((Button) v).setText("Desvincular ganancia del controlador y de pantalla: " + (on ? "ON" : "OFF"));
                highlight((Button) v, on);
                action("Desvincular ganancia: " + (on ? "ON" : "OFF"));
            }
        });

        final Button monoBtn = settingsToggle(s, "Salida mono", "snd_mono");

        monoBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("snd_mono", false);

                settings.edit().putBoolean("snd_mono", on).apply();

                ((Button) v).setText("Salida mono: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                applyAudioSettings(true);

                action("Salida mono: " + (on ? "ON" : "OFF"));

            }

        });

        final Button limiterBtn = settingsToggle(s, "Limitador de Audio", "snd_limiter");
        // El motor arranca con limitador ON; la etiqueta debe decir lo mismo que
        // el estado real o el primer toque lo apagaba sin querer.
        boolean limiterInitial = settings.getBoolean("snd_limiter", true);
        limiterBtn.setText("Limitador de Audio: " + (limiterInitial ? "ON" : "OFF"));
        highlight(limiterBtn, limiterInitial);

        limiterBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("snd_limiter", true);

                settings.edit().putBoolean("snd_limiter", on).apply();

                ((Button) v).setText("Limitador de Audio: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                applyAudioSettings(true);

                action("Limitador de Audio: " + (on ? "ON" : "OFF"));

            }

        });

        final Button engineBtn = settingsToggle(s, "Motor de mezcla propio", "snd_engine");

        boolean engineOn = settings.getBoolean("snd_engine", true);

        engineBtn.setText("Motor de mezcla propio: " + (engineOn ? "ON" : "OFF"));

        highlight(engineBtn, engineOn);

        engineBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("snd_engine", true);

                settings.edit().putBoolean("snd_engine", on).apply();

                ((Button) v).setText("Motor de mezcla propio: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                applyAudioSettings(true);

                action("Motor de mezcla propio: " + (on ? "ON" : "OFF"));

            }

        });



        final Button marginBtn = settingsOption(s, "Margen de salida",

                new String[]{"6 dB", "3 dB", "Ninguno", "-6 dB", "-9 dB", "-12 dB",

                        "-24 dB"}, "snd_output_margin");

        marginBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("snd_output_margin", 2) + 1) % 7;

                String[] vals = {"6 dB", "3 dB", "Ninguno", "-6 dB", "-9 dB", "-12 dB", "-24 dB"};

                settings.edit().putInt("snd_output_margin", idx).apply();

                ((Button) v).setText("Margen de salida: " + vals[idx]);

                applyAudioSettings(true);

                action("Margen de salida: " + vals[idx]);

            }

        });



        masterVolumeLabel = text("Volumen Principal: " + masterVolume + "%", palette.text, 12);

        s.addView(masterVolumeLabel);

        masterVolumeBar = new SeekBar(this);

        masterVolumeBar.setMax(100);

        masterVolumeBar.setProgress(masterVolume);

        masterVolumeBar.setOnSeekBarChangeListener(new SimpleSeek() {

            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {

                masterVolume = progress;

                if (masterVolumeLabel != null) {

                    masterVolumeLabel.setText("Volumen Principal: " + progress + "%");

                }

                applyAudioSettings(false);

                settings.edit().putInt("master_volume", progress).apply();

            }

        });

        s.addView(masterVolumeBar, matchWidth());



        preCueBtn = action("PRE-CUEING: " + (preCue ? "ON" : "OFF"),

                new View.OnClickListener() {

            public void onClick(View v) {

                preCue = !preCue;

                applyAudioSettings(true);

            }

        });

        s.addView(preCueBtn);

        splitBtn = action("SALIDA SPLIT: " + (splitOutput ? "ON" : "OFF"),

                new View.OnClickListener() {

            public void onClick(View v) {

                splitOutput = !splitOutput;

                applyAudioSettings(true);

            }

        });

        s.addView(splitBtn);

        s.addView(paragraph("Android tiene una sola salida: pre-cueing y split ajustan"

                + " la ganancia de monitors.", palette.muted, 10));

        return s;

    }



    private LinearLayout buildSettingsAutomix() {

        LinearLayout s = settingsSectionView("AUTOMIX");



        final Button amTransitionBtn = settingsOption(s, "Transición",

                new String[]{"Automático", "Fundido", "Filter", "EQ", "Echo", "Dissolve",

                        "Tremolo", "Lunar Echo", "Riser", "Sweep", "Hydrant",

                        "Neural Mix (Fade)", "Neural Mix (Echo Out)",

                        "Neural Mix (Sustain Harmonic)"}, "am_transition");

        amTransitionBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("am_transition", 0) + 1) % 14;

                String[] vals = {"Automático", "Fundido", "Filter", "EQ", "Echo", "Dissolve",

                        "Tremolo", "Lunar Echo", "Riser", "Sweep", "Hydrant",

                        "Neural Mix (Fade)", "Neural Mix (Echo Out)",

                        "Neural Mix (Sustain Harmonic)"};

                settings.edit().putInt("am_transition", idx).apply();

                ((Button) v).setText("Transición: " + vals[idx]);

                // Aplicar el estilo al automix.

                if (idx == 0) automix.cycleStyle(); // Automático → Fundido

                else automix.setStyle(idx - 1); // 1-13 → 0-12

                styleBtn.setText("ESTILO: " + automix.styleName());

                action("Transición: " + vals[idx]);

            }

        });



        final Button amDurationBtn = settingsOption(s, "Duración",

                new String[]{"Automático", "Manual"}, "am_duration_mode");

        amDurationBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("am_duration_mode", 1) + 1) % 2;

                String[] vals = {"Automático", "Manual"};

                settings.edit().putInt("am_duration_mode", idx).apply();

                ((Button) v).setText("Duración: " + vals[idx]);

                automix.cycleDuration();

                durationBtn.setText("DURACIÓN: " + automix.durationLabel());

                updateAutomixRanges();

                action("Duración: " + vals[idx]);

            }

        });

        settingsOption(s, "Duración (barras)",

                new String[]{"2 barras", "4 barras", "8 barras"}, "am_duration_bars");

        final Button amTempoBtn = settingsOption(s, "Ajustar tempo",

                new String[]{"Desactivado", "Sync", "Sync + Mezcla de tempo", "Automático"},

                "am_tempo");

        amTempoBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                int idx = (settings.getInt("am_tempo", 3) + 1) % 4;

                String[] vals = {"Desactivado", "Sync", "Sync + Mezcla de tempo", "Automático"};

                settings.edit().putInt("am_tempo", idx).apply();

                ((Button) v).setText("Ajustar tempo: " + vals[idx]);

                // Aplicar el modo de tempo al automix.

                int tempoMode = idx;

                if (tempoMode == 3) tempoMode = 1; // Automático → Sync

                automix.setTempoMode(tempoMode);

                tempoModeBtn.setText("TEMPO: " + automix.tempoModeName());

                action("Ajustar tempo: " + vals[idx]);

            }

        });



        final Button amShuffleBtn = settingsToggle(s, "Usar orden aleatorio", "am_shuffle");

        amShuffleBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("am_shuffle", false);

                settings.edit().putBoolean("am_shuffle", on).apply();

                library.setShuffle(on);

                automix.setShuffle(on);

                library.save(MainActivity.this);

                ((Button) v).setText("Usar orden aleatorio: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                action("Usar orden aleatorio: " + (on ? "ON" : "OFF"));

            }

        });

        final Button amRepeatBtn = settingsToggle(s, "Repetir", "am_repeat");

        amRepeatBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("am_repeat", true);

                settings.edit().putBoolean("am_repeat", on).apply();

                library.setRepeat(on);

                automix.setRepeat(on);

                library.save(MainActivity.this);

                ((Button) v).setText("Repetir: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                action("Repetir: " + (on ? "ON" : "OFF"));

            }

        });





        // Área de reproducción

        settingsOption(s, "Punto de inicio",

                new String[]{"Automático", "Manual"}, "am_start_mode");

        settingsOption(s, "Punto de inicio (segundos)",

                new String[]{"0 s", "4 s", "8 s", "16 s", "32 s"}, "am_start_sec");

        settingsOption(s, "Punto final",

                new String[]{"Automático", "Manual"}, "am_end_mode");

        settingsOption(s, "Punto final (segundos)",

                new String[]{"0 s", "4 s", "8 s", "16 s", "32 s"}, "am_end_sec");

        settingsToggle(s, "Usar punto de inicio y punto final si están disponibles",

                "am_use_marks");

        final Button amMaxTimeBtn = settingsToggle(s, "Tiempo máximo de reproducción", "am_max_time");

        amMaxTimeBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("am_max_time", false);

                settings.edit().putBoolean("am_max_time", on).apply();

                ((Button) v).setText("Tiempo máximo de reproducción: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                if (on) automix.cycleMaxSong();

                maxSongBtn.setText("MAX CANCIÓN: " + automix.maxSongLabel());

                action("Tiempo máximo de reproducción: " + (on ? "ON" : "OFF"));

            }

        });



        // Reproducción

        final Button amShuffle = action("USAR ORDEN ALEATORIO: "

                + (automix.isShuffle() ? "ON" : "OFF"), new View.OnClickListener() {

            public void onClick(View v) {

                automix.setShuffle(!automix.isShuffle());

                boolean on = automix.isShuffle();

                ((Button) v).setText("USAR ORDEN ALEATORIO: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                library.setShuffle(on);

                library.save(MainActivity.this);

            }

        });

        highlight(amShuffle, automix.isShuffle());

        s.addView(amShuffle);



        final Button amRepeat = action("REPETIR: " + (automix.isRepeat() ? "ON" : "OFF"),

                new View.OnClickListener() {

            public void onClick(View v) {

                automix.setRepeat(!automix.isRepeat());

                boolean on = automix.isRepeat();

                ((Button) v).setText("REPETIR: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                library.setRepeat(on);

                library.save(MainActivity.this);

            }

        });

        highlight(amRepeat, automix.isRepeat());

        s.addView(amRepeat);



        s.addView(action("CONTROLES DE TRANSICIÓN", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_AUTOMIX); }

        }));

        return s;

    }



    private LinearLayout buildSettingsBiblioteca() {

        LinearLayout s = settingsSectionView("BIBLIOTECA");



        settingsOption(s, "Rango",

                new String[]{"Ninguno", "48–95", "58–115", "68–135", "78–155",

                        "88–175", "98–195", "108–215", "118–235", "128–255"},

                "lib_bpm_range");

        settingsOption(s, "Detección de cambio de tempo",

                new String[]{"Automático", "Desactivado (solo lineal)"},

                "lib_tempo_detect");

        settingsOption(s, "Match",

                new String[]{"Exacto", "Difuso"}, "lib_key_match");

        settingsOption(s, "Formato",

                new String[]{"Clave musical (C maj)", "Clave musical (C maj / A min)",

                        "Clave numérica (1A / 1B)", "Open Key (1d / 1m)"},

                "lib_key_format");

        settingsOption(s, "Ordenar por",

                new String[]{"Distancia tonal (Cromáticamente)",

                        "Similitud (Círculo de quintas)"}, "lib_sort_mode");

        settingsOption(s, "Mostrar teclas en diferentes colores",

                new String[]{"Desactivado", "Colorear todas las claves",

                        "Colorear claves coincidentes",

                        "Colorear claves coincidentes/adyacentes"}, "lib_key_colors");

        settingsToggle(s, "Eliminar canciones de la Queue cuando se reproduzcan",

                "lib_queue_remove");



        s.addView(action("ANALIZAR TODO", new View.OnClickListener() {

            public void onClick(View v) { analyzeAll(); }

        }));

        s.addView(action("LIMPIAR HISTORIAL", new View.OnClickListener() {

            public void onClick(View v) {

                library.clearHistory();

                library.save(MainActivity.this);

            }

        }));

        return s;

    }



    private LinearLayout buildSettingsAvanzado() {

        LinearLayout s = settingsSectionView("AVANZADO");



        settingsToggle(s, "Auto-play al activar el cue point", "adv_cue_autoplay");

        settingsToggle(s, "Guardar bucle activo al establecer cue point",

                "adv_loop_save");

        settingsToggle(s, "Fijar el Start CUE al comienzo del bucle", "adv_loop_start");

        settingsToggle(s, "Desactivar el bucle al saltar fuera del bucle",

                "adv_loop_exit");

        settingsToggle(s, "Siempre cuantiza los bucles al beat", "adv_loop_quantize");



        settingsOption(s, "Formato",

                new String[]{"AAC (1.0 MB/min)", "WAV (11.5 MB/min)"}, "adv_rec_format");



        settingsToggle(s, "Pre-Cueing: Selección automática", "adv_precue_auto");



        s.addView(action("ABRIR DECKS COMPLETOS", new View.OnClickListener() {

            public void onClick(View v) { showMode(MODE_CLASSIC); }

        }));

        final Button exportLogsBtn = action("EXPORTAR LOGS (diagnóstico)", new View.OnClickListener() {
            public void onClick(View v) {
                new Thread(new Runnable() {
                    public void run() {
                        try {
                            java.io.File dir = getExternalFilesDir(null);
                            if (dir == null) dir = getCacheDir();
                            java.io.File f = new java.io.File(dir, "neuromix_logcat.txt");
                            StringBuilder sb = new StringBuilder();
                            try {
                                Process p = Runtime.getRuntime().exec("logcat -d -s NeuroMix");
                                java.io.BufferedReader r = new java.io.BufferedReader(
                                        new java.io.InputStreamReader(p.getInputStream()));
                                String line;
                                while ((line = r.readLine()) != null) sb.append(line).append("\n");
                                r.close();
                                p.waitFor();
                            } catch (Exception inside) {
                                sb.append("(logcat no disponible: ").append(inside).append(")\n");
                            }
                            // El registro propio sobrevive a que el logcat se vacíe.
                            java.io.File log = SessionLog.file();
                            if (log != null && log.isFile()) {
                                sb.append("\n===== session.log =====\n");
                                java.io.FileInputStream in = new java.io.FileInputStream(log);
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = in.read(buf)) > 0) sb.append(new String(buf, 0, n, "UTF-8"));
                                in.close();
                            }
                            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
                            fos.write(sb.toString().getBytes("UTF-8"));
                            fos.close();
                            final String path = f.getAbsolutePath();
                            handler.post(new Runnable() {
                                public void run() {
                                    status("Logs exportados: " + path);
                                    action("Logs exportados: " + path);
                                }
                            });
                        } catch (Exception e) {
                            Log.e("NeuroMix", "export logs failed", e);
                        }
                    }
                }).start();
            }
        });
        s.addView(exportLogsBtn);
        s.addView(paragraph("Exporta el logcat filtrado por NeuroMix a un archivo. Compartelo para analizar crashes.", palette.muted, 10));

        return s;

    }



    private LinearLayout buildSettingsMidi() {

        LinearLayout s = settingsSectionView("DISPOSITIVOS MIDI");



        settingsToggle(s, "Modo Cut del Crossfader", "midi_cut");

        final Button invertCrossBtn = settingsToggle(s, "Invertir Crossfader", "midi_invert");

        invertCrossBtn.setOnClickListener(new View.OnClickListener() {

            public void onClick(View v) {

                boolean on = !settings.getBoolean("midi_invert", false);

                settings.edit().putBoolean("midi_invert", on).apply();

                ((Button) v).setText("Invertir Crossfader: " + (on ? "ON" : "OFF"));

                highlight((Button) v, on);

                // Aplicar la inversión al crossfader.

                if (crossfader != null) {

                    int progress = crossfader.getProgress();

                    crossfader.setProgress(on ? 100 - progress : progress);

                }

                action("Invertir Crossfader: " + (on ? "ON" : "OFF"));

            }

        });



        midiStatus = text(midi == null ? "MIDI: inicializando…" : "MIDI: sin conexión",

                palette.text, 12);

        s.addView(midiStatus);

        midiBtn = action("MIDI CONECTAR", new View.OnClickListener() {

            public void onClick(View v) {

                if (midi.isConnected()) midi.disconnect();

                else midi.connect();

                refreshMidiUi();

            }

        });

        s.addView(midiBtn);

        midiBleBtn = action("BLE BUSCAR", new View.OnClickListener() {

            public void onClick(View v) {

                if (midiBle == null) return;

                if (midiBle.isConnected()) midiBle.disconnect();
                else midiBle.scan(MainActivity.this);

                refreshMidiUi();

            }

        });

        s.addView(midiBleBtn);

        midiBleConnectBtn = action("BLE CONECTAR", new View.OnClickListener() {

            public void onClick(View v) {

                if (midiBle == null) return;

                midiBle.connectFirst();

                refreshMidiUi();

            }

        });

        midiBleConnectBtn.setEnabled(false);

        s.addView(midiBleConnectBtn);

        s.addView(action("MIDI MAPA", new View.OnClickListener() {

            public void onClick(View v) {

                midiStatus.setText("Notas 36–43: pads A/B · 44/45: PLAY · 46: SYNC · "

                        + "47: DROP · 48: AUTOMIX · 49/50: CUE · CC1: cross · "

                        + "CC7/8: volumen · CC74/75: tempo · CC80: beats");

                action("Mapa MIDI mostrado");

            }

        }));

        s.addView(paragraph("Control MIDI genérico (USB/Bluetooth). Sin dispositivo, "

                + "la app sigue funcionando con la pantalla táctil.", palette.muted, 10));

        s.addView(paragraph("BLE busca el servicio MIDI estándar (03B80E5A). "
                + "Android 10 o superior ya conecta BLE MIDI por el sistema: "
                + "prueba primero MIDI CONECTAR.", palette.muted, 10));

        return s;

    }

    private String curveName() {

        if (crossCurve == 1) return "LINEAL";

        if (crossCurve == 2) return "CORTE";

        return "ENERGÍA CONSTANTE";

    }



    private String tempoRangeLabel() {

        return tempoMin + "–" + tempoMax + "%";

    }



    private String settingsLine() {

        return "Curva: " + curveName() + "  ·  Tempo: " + tempoRangeLabel();

    }



    /** Aplica Volumen Principal / Pre-Cueing / Salida Split a los dos decks. */

    private void applyAudioSettings(boolean notify) {

        if (deckA == null || deckB == null) return;

        // El master siempre cuenta; pre-cue baja el monitor y split reparte ganancia.

        int gainA = masterVolume;

        int gainB = masterVolume;

        if (preCue) {

            gainA = Math.round(masterVolume * 0.85f);

            gainB = Math.round(masterVolume * 0.85f);

        }

        if (splitOutput) {

            gainA = Math.round(gainA * 0.92f);

            gainB = Math.round(gainB * 0.92f);

        }

        deckA.setMasterGain(gainA);

        deckB.setMasterGain(gainB);

        // Gain Automático: leer de settings y aplicar.

        boolean autoGainOn = settings.getBoolean("snd_autogain", true);

        deckA.setAutoGainEnabled(autoGainOn);

        deckB.setAutoGainEnabled(autoGainOn);

        // Limitador de Audio: leer de settings y aplicar.

        boolean limiterOn = settings.getBoolean("snd_limiter", true);

        deckA.setLimiterEnabled(limiterOn);

        deckB.setLimiterEnabled(limiterOn);

        // Motor propio vs reproductor de Android.

        boolean engineOn = settings.getBoolean("snd_engine", true);

        deckA.setOwnEngine(engineOn);

        deckB.setOwnEngine(engineOn);

        // Salida mono: leer de settings y aplicar.

        boolean monoOn = settings.getBoolean("snd_mono", false);

        deckA.setMonoOutput(monoOn);

        deckB.setMonoOutput(monoOn);

        // Margen de salida, EQ y resonancia se guardan como indice (int), no como texto.
        int marginIdx = settings.getInt("snd_output_margin", 2);
        deckA.setOutputMarginIndex(marginIdx);
        deckB.setOutputMarginIndex(marginIdx);

        int eqIdx = settings.getInt("snd_eq", 0);
        deckA.setEqTypeIndex(eqIdx);
        deckB.setEqTypeIndex(eqIdx);

        boolean keyLockOn = settings.getBoolean("snd_keylock", true);
        deckA.setKeyLock(keyLockOn);
        deckB.setKeyLock(keyLockOn);

        int resonance = settings.getInt("snd_filter", 2);
        deckA.setFilterResonance(resonance);
        deckB.setFilterResonance(resonance);

        if (preCueBtn != null) {

            preCueBtn.setText("PRE-CUEING: " + (preCue ? "ON" : "OFF"));

            highlight(preCueBtn, preCue);

        }

        if (splitBtn != null) {

            splitBtn.setText("SALIDA SPLIT: " + (splitOutput ? "ON" : "OFF"));

            highlight(splitBtn, splitOutput);

        }

        settings.edit().putBoolean("pre_cue", preCue)

                .putBoolean("split_output", splitOutput).apply();

        if (notify) {

            action("Audio · volumen " + masterVolume + "% · pre-cue "

                    + (preCue ? "ON" : "OFF") + " · split "

                    + (splitOutput ? "ON" : "OFF"));

        }

    }



    private void applyTempoRange(boolean notify) {

        int[] range = TEMPO_RANGES[tempoRangeIndex];

        tempoMin = range[0];

        tempoMax = range[1];

        deckA.setTempoRange(tempoMin, tempoMax);

        deckB.setTempoRange(tempoMin, tempoMax);

        automix.setTempoRange(tempoMin, tempoMax);

        if (tempoRangeBtn != null) tempoRangeBtn.setText("TEMPO: " + tempoRangeLabel());

        if (settingsStatus != null) settingsStatus.setText(settingsLine());

        settings.edit().putInt("tempo_range", tempoRangeIndex).apply();

        if (notify) action("Rango de tempo: " + tempoRangeLabel());

    }



    /** Pinta la salida de audio y los dispositivos USB en el panel de Sonido. */
    private void refreshAudioRouteUi() {

        if (audioRouteStatus == null) return;

        String route = audioRoute == null ? "—" : audioRoute.detail();

        String usb = usbAudio == null ? "—" : usbAudio.summary();

        audioRouteStatus.setText("SALIDA: " + route + "\nUSB: " + usb);

    }


    private void refreshMidiUi() {

        if (midi == null) return;

        if (midiBtn != null) {

            midiBtn.setText(midi.isConnected() ? "MIDI DESCONECTAR" : "MIDI CONECTAR");

            highlight(midiBtn, midi.isConnected());

        }

        if (midiBleBtn != null && midiBle != null) {

            if (midiBle.isConnected()) midiBleBtn.setText("BLE DESCONECTAR");

            else midiBleBtn.setText(midiBle.isScanning() ? "BLE BUSCANDO…" : "BLE BUSCAR");

            highlight(midiBleBtn, midiBle.isConnected());

        }

        if (midiBleConnectBtn != null && midiBle != null) {

            boolean ready = !midiBle.devices().isEmpty();

            midiBleConnectBtn.setEnabled(ready);

            midiBleConnectBtn.setText(ready
                    ? "BLE CONECTAR (" + midiBle.devices().get(0) + ")"
                    : "BLE CONECTAR");

        }

        if (midiStatus != null && midiBle != null && midiBle.state().length() > 0) {

            midiStatus.setText((midi.isConnected() ? "MIDI USB: conectado · " : "MIDI USB: —  ·  ")
                    + "BLE: " + midiBle.state());

        }

    }



    private void refreshAutomixButtons() {

        if (startStopBtn == null || automix == null) return;

        startStopBtn.setText(automix.isActive() ? "DETENER" : "INICIAR");

        highlight(startStopBtn, automix.isActive());

        highlight(syncBtn, automix.isAutoSync());

        highlight(shuffleBtn, automix.isShuffle());

        if (mixerBars != null) {

            int beats = beatCount != null ? beatCount.getProgress() + 4 : 8;

            mixerBars.setText(beats / 4 + (beats / 4 == 1 ? " barra" : " barras"));

        }

    }



    private void highlight(Button button, boolean on) {

        if (button == null) return;

        button.setBackground(rounded(on ? palette.highlight : palette.line, 8));

        button.setTextColor(on ? palette.onAccent : palette.text);

    }



    /** Scroll horizontal pequeño para los botones de configuración. */

    private final class HorizontalScrollSettings {

        private final HorizontalScrollView scroll = new HorizontalScrollView(MainActivity.this);

        private final LinearLayout row = row();



        HorizontalScrollSettings() {

            scroll.addView(row);

        }



        void add(View v) {

            row.addView(v);

        }



        View view() {

            return scroll;

        }

    }



    // ------------------------------------------------------------------

    // Lógica IA (usa los motores existentes, sin reescribirlos)

    // ------------------------------------------------------------------



    private void analyzeBoth() {

        onStatus("Analizando audio…");

        executor.execute(new Runnable() {

            public void run() {

                analyze(deckA);

                analyze(deckB);

                for (Track t : library.songs()) analyze(t);

                handler.post(new Runnable() {

                    public void run() {

                        updateAutomixRanges();

                        onStatus(decksReady()

                                ? "Listo. Pulsa INICIAR para una transición."

                                : "Carga y analiza las dos pistas.");

                        action("Análisis completado");

                    }

                });

            }

        });

    }



    private void analyze(final DeckView d) {

        if (d.uri == null) return;

        // Con rejilla solo falta el mapa de compases; sin ella el deck se
        // queda sin quantize, asi que se decodifica ahora mismo.
        if (d.analysis != null && d.analysis.grid != null) {

            ensureDeep(d.currentTrack());

            return;

        }

        try {

            final AudioAnalyzer.Result result = AudioAnalyzer.analyze(this, d.uri);

            handler.post(new Runnable() {

                public void run() { d.setAnalysis(result); }

            });

        } catch (Exception e) {

            final String msg = e.getMessage() == null ? "error" : e.getMessage();

            handler.post(new Runnable() {

                public void run() { Toast.makeText(MainActivity.this, "Análisis: " + msg, Toast.LENGTH_SHORT).show(); }

            });

        }

        // El mapa de compases sigue en la cola profunda.
        ensureDeep(d.currentTrack());

    }



    private void syncBpm() {

        if (!decksReady()) {

            onStatus("Primero analiza las dos pistas.");

            return;

        }

        double target = deckA.currentBpm();

        double base = deckB.analysis.bpm;

        if (target <= 0 || base <= 0) {

            onStatus("No se detectó BPM fiable.");

            return;

        }

        int pct = clamp((int) Math.round(target / base * 100));

        deckB.setTempoPercent(pct);

        onStatus(String.format("BPM sincronizado: B %.1f → %.1f", base, target));

    }



    private void applyCross() {

        float t = crossfader.getProgress() / 100f;

        deckA.applyGain(t);

        deckB.applyGain(t);

    }



    private int clamp(int pct) {

        return Math.max(tempoMin, Math.min(tempoMax, pct));

    }



    /** Pausa los decks y el Automix cuando lo pide el sistema (foco, auriculares, notificación). */
    private void pauseEverything() {

        if (automix != null && automix.isActive()) automix.stop();

        if (deckA != null && deckA.isPlaying()) deckA.pause();

        if (deckB != null && deckB.isPlaying()) deckB.pause();

        status("Pausado por el sistema");

    }


    /** Reanuda desde la notificación o los botones del mando. */
    private void resumeFromSystem() {

        DeckView d = currentDeck();

        if (d != null && d.durationSec() > 0 && !d.isPlaying()) {

            d.play();

            status("Reanudado desde el sistema");

            return;

        }

        if (deckA != null && deckA.durationSec() > 0 && !deckA.isPlaying()) {

            deckA.play();

        } else if (deckB != null && deckB.durationSec() > 0 && !deckB.isPlaying()) {

            deckB.play();

        }

    }


    private final Runnable ticker = new Runnable() {

        public void run() {

            deckA.refresh();

            deckB.refresh();

            automix.tick();

            refreshNowPlaying();

            refreshMiniPlayer();

            if (audioSession != null) {

                DeckView now = currentDeck();

                if (now != null) audioSession.setNowPlaying(now.name);

                audioSession.sync(deckA.isPlaying() || deckB.isPlaying());

            }

            // El servicio puede arrancar un instante despues de dibujar el
            // panel: sin este sondeo el boton se quedaba en INICIAR REC con la
            // grabacion ya en marcha.
            syncRecState();

            if (recording) refreshRecUi();

            handler.postDelayed(this, 120); // 8.3 fps para reducir CPU

        }

    };



    // ------------------------------------------------------------------

    // DeckView.Host

    // ------------------------------------------------------------------



    public Activity activity() { return this; }

    public Handler handler() { return handler; }

    public Palette palette() { return palette; }

    public float crossPos() { return crossfader == null ? 0.5f : crossfader.getProgress() / 100f; }

    public int crossCurve() { return crossCurve; }



    public void toast(String msg) {

        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();

    }



    public void status(String msg) { onStatus(msg); }



    public void requestTrack(int requestCode) {

        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);

        i.addCategory(Intent.CATEGORY_OPENABLE);

        i.setType("audio/*");

        // WAV, FLAC, AIFF y OGG aparte: algunos gestores no los meten dentro
        // de "audio/*" y el deck tambien los decodifica.
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "audio/wav",
                "audio/x-wav", "audio/flac", "audio/x-flac", "audio/aiff",
                "audio/x-aiff", "audio/ogg"});

        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION

                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        startActivityForResult(i, requestCode);

    }



    public void onDeckChanged(DeckView deck) {

        Log.d("NeuroMix", "onDeckChanged " + deck.id);

        if (crossfader != null) applyCross();

    }



    /** SYNC por deck: iguala el BPM efectivo del otro plato. */

    public void onSyncDeck(DeckView deck) {

        DeckView other = "B".equals(deck.id) ? deckA : deckB;

        double target = other.currentBpm() > 0 ? other.currentBpm() : other.baseBpm();

        double base = deck.baseBpm();

        if (target <= 0 || base <= 0) {

            toast("Analiza las dos pistas para hacer SYNC");

            return;

        }

        int pct = (int) Math.round(target / base * 100.0);

        deck.setTempoPercent(pct);

        // Sync real: alinear beats además de BPM. El deck que suena como
        // referencia es el OTRO; el que acaba de pulsar SYNC es el que se ajusta.
        automix.syncBeats(other.id, deck.id);

        status(String.format("SYNC deck %s: %.1f → %.1f BPM (%+d%%)",

                deck.id, deck.currentBpm(), target, pct - 100));

    }



    /** SET por deck: marca el punto de inicio donde esté ahora el playhead. */

    public void onSetCue(DeckView deck) {

        double pos = deck.quantizedSec(deck.audibleSec());

        deck.setCueSec(pos);

        status("Punto CUE deck " + deck.id + " en " + clock(pos)
                + (deck.quantizeEnabled() ? " · cuantizado" : ""));

    }



    /**

     * Fin de pista (onCompletion). Con Automix activo, el controlador recupera

     * el ciclo: pasa la pista al historial, carga la siguiente y arranca el

     * deck; sin Automix solo se actualiza el estado.

     */

    public void onTrackEnded(DeckView deck) {

        Log.d("NeuroMix", "onTrackEnded deck=" + deck.id + " automix=" + (automix != null && automix.isActive()));

        if (automix != null && automix.isActive()) {

            automix.onTrackEnded(deck.id);

            refreshAutomixButtons();

            refreshLibrary();

        } else {

            status("Terminó " + deck.name + ".");

            refreshLibrary();

        }

    }



    /** Un deck no pudo abrir la pista ni con MediaPlayer ni con el motor propio. */
    public void onTrackMissing(DeckView deck, Track track) {
        dropIfGone(track);
    }

    private void onStatus(String msg) {
        if (aiStatus != null) aiStatus.setText(msg);

        if (autoStatus != null) autoStatus.setText(brief(msg));

    }



    /** Estados breves: el texto técnico completo queda en REC y en los toasts. */

    private static String brief(String msg) {

        if (msg == null) return "—";

        return msg.length() > 72 ? msg.substring(0, 69) + "…" : msg;

    }



    public void action(String msg) {

        if (lastAction != null) lastAction.setText(brief(msg));

        if (autoStatus != null) autoStatus.setText(brief(msg));

        if (recording) {

            long s = (System.currentTimeMillis() - recStartedAt) / 1000;

            recLog.append(String.format("[%02d:%02d] %s\n", s / 60, s % 60, msg));

            if (recPreview != null) {

                String[] lines = recLog.toString().split("\n");

                StringBuilder tail = new StringBuilder();

                for (int i = Math.max(0, lines.length - 6); i < lines.length; i++) {

                    tail.append(lines[i]).append('\n');

                }

                recPreview.setText(tail.toString());

            }

            refreshRecUi();

        }

    }



    /** Dibuja en la onda los rangos start / end / transición del Automix. */

    private void updateAutomixRanges() {

        double offset = automix.getStartBeforeEnd();

        double beatsSec = automix.getBeats() * 60.0 / Math.max(60, firstBpm());

        applyRange(deckA, offset, beatsSec);

        applyRange(deckB, offset, beatsSec);

    }



    private void applyRange(DeckView deck, double offset, double beatsSec) {

        if (deck == null || deck.analysis == null) return;

        double dur = deck.analysis.durationSec;

        if (dur <= 0) return;

        float start = 0.02f;

        float end = (float) Math.max(0.05, Math.min(0.98, (dur - offset) / dur));

        float trans = (float) Math.max(0.01, Math.min(0.4, beatsSec / dur));

        deck.setAutomixRange(start, end, trans);

    }



    private double firstBpm() {

        if (deckA != null && deckA.analysis != null && deckA.analysis.bpm > 0) {

            return deckA.analysis.bpm;

        }

        if (deckB != null && deckB.analysis != null && deckB.analysis.bpm > 0) {

            return deckB.analysis.bpm;

        }

        return 120;

    }



    // ------------------------------------------------------------------

    // AutomixController.Host

    // ------------------------------------------------------------------



    public boolean decksReady() {

        return deckA != null && deckB != null

                && deckA.analysis != null && deckB.analysis != null;

    }



    public boolean isPlaying(String id) { return deck(id).isPlaying(); }

    public double positionSec(String id) { return deck(id).positionSec(); }

    public double audibleSec(String id) { return deck(id).audibleSec(); }

    public double durationSec(String id) { return deck(id).durationSec(); }

    public double baseBpm(String id) { return deck(id).baseBpm(); }

    public double currentBpm(String id) { return deck(id).currentBpm(); }

    public double[] beats(String id) { return deck(id).beats(); }

    public double beatPhase(String id) { return deck(id).beatPhase(); }

    public double energy(String id) { return deck(id).energy(); }

    public int tempoPercent(String id) { return deck(id).tempoPercent(); }

    public int crossProgress() { return crossfader.getProgress(); }



    public void setCross(int value) {

        crossfader.setProgress(Math.max(0, Math.min(100, value)));

        applyCross();

    }



    public void setTempo(String id, int pct) { deck(id).setTempoPercent(pct); }

    public void setAutoGain(String id, float gain) { deck(id).setAutoGain(gain); }

    public void setEqBand(String id, int band, int gain) { deck(id).setEqBand(band, gain); }

    public void setFilter(String id, boolean on, int strength) { deck(id).setFilter(on, strength); }

    public void setReverb(String id, boolean on) { deck(id).setReverb(on); }

    public void seek(String id, double sec) { deck(id).seek(sec); }

    public void play(String id) { deck(id).play(); }

    public void pause(String id) { deck(id).pause(); }



    DeckView deck(String id) {

        return "A".equals(id) ? deckA : deckB;

    }



    /** Asegura que los dos decks tengan pista, tomándolas de la cola si hace falta. */

    public boolean ensureDecks() {

        if (deckA.uri == null && deckB.uri == null && library.songs().size() < 2) {

            onStatus("Agrega al menos 2 pistas a la biblioteca.");

            return false;

        }

        if (deckA.uri == null && deckB.uri == null) {

            Track a = library.next();

            Track b = library.next(a, null);

            if (a != null) deckA.load(a);

            if (b != null) deckB.load(b);

        } else {

            if (deckA.uri == null && deckB.uri != null) {

                Track t = library.next(null, deckB.currentTrack());

                if (t != null) deckA.load(t);

            }

            if (deckB.uri == null && deckA.uri != null) {

                Track t = library.next(deckA.currentTrack(), null);

                if (t != null) deckB.load(t);

            }

        }

        if (deckA.uri != null || deckB.uri != null) analyzeBoth();

        refreshLibrary();

        return deckA.uri != null && deckB.uri != null;

    }



    /** Carga en el deck indicado la siguiente pista de la cola (Up Next). */

    public boolean prepareIncoming(String id) {
        DeckView d = deck(id);

        Track otherTrack = deck("A".equals(id) ? "B" : "A").currentTrack();

        Track t = library.next(d.currentTrack(), otherTrack);

        if (t == null) return d.uri != null;

        d.load(t);

        onDeckChanged(d);

        analyzeTrack(t);

        updateAutomixRanges();

        refreshLibrary();

        return true;

    }



    /**
     * El otro deck ya tiene una pista distinta y su PCM está listo: la
     * transición puede ir a lo que hay cargado, como en djay, sin pasar por
     * cargar otra pista a última hora (eso obliga a relevar del reproductor).
     */
    public boolean incomingReady(String id) {
        DeckView d = deck(id);
        if (d == null || d.uri == null || !d.pcmReady()) return false;
        Track mine = d.currentTrack();
        if (mine == null) return false;
        Track other = deck("A".equals(id) ? "B" : "A").currentTrack();
        return other == null || !mine.equals(other);
    }



    /**
     * Deja decodificada la próxima pista de la cola sin tocar ningún deck. Se
     * llama bastante antes del final: cuando llegue el turno, el motor arranca
     * al instante y la transición no releva nada del reproductor.
     */
    public void warmNext(String id) {
        DeckView d = deck(id);
        if (d == null) return;
        Track other = deck("A".equals(id) ? "B" : "A").currentTrack();
        Track next = library.peek(d.currentTrack(), other);
        if (next == null || next.uri == null) return;
        final android.net.Uri u = next.uri;
        final android.content.Context ctx = this;
        new Thread(new Runnable() {
            public void run() {
                PcmDecoder.warm(ctx, u);
            }
        }, "nmx-warm").start();
    }



    public void markPlayed(String id) {

        library.markPlayed(deck(id).currentTrack());

        library.save(this);

    }



    public String trackLabel(String id) {

        Track t = deck(id).currentTrack();

        return t != null ? t.label() : deck(id).name;

    }



    public void jumpToDrops() {

        if (!decksReady()) {

            onStatus("Primero analiza las dos pistas.");

            return;

        }

        deckA.seek(deckA.analysis.dropSec);

        deckB.seek(deckB.analysis.dropSec);

        onStatus(String.format("Drop detectado · A %.1fs / B %.1fs",

                deckA.analysis.dropSec, deckB.analysis.dropSec));

    }



    // ------------------------------------------------------------------

    // MidiControl.Host (mapa propio, sin dispositivos específicos)

    // ------------------------------------------------------------------



    public void onMidiNote(int note, int velocity) {

        String label;

        if (note >= 36 && note <= 43) {

            int idx = note - 36;

            int deckIndex = idx / 4;

            int padIndex = idx % 4;

            String deckId = deckIndex == 0 ? "A" : "B";

            tapPad(deckIndex, padIndex, deckId);

            label = "pad " + (padIndex + 1) + " deck " + deckId;

        } else if (note == 44 || note == 45) {

            DeckView d = note == 44 ? deckA : deckB;

            if (d.isPlaying()) d.pause(); else d.play();

            label = "PLAY/PAUSA " + d.id;

        } else if (note == 46) {

            syncBpm();

            label = "SYNC BPM";

        } else if (note == 47) {

            jumpToDrops();

            label = "DROP";

        } else if (note == 48) {

            if (startStopBtn != null) startStopBtn.performClick();

            label = "AUTOMIX INICIAR/DETENER";

        } else if (note == 49 || note == 50) {

            DeckView d = note == 49 ? deckA : deckB;

            d.seek(0);

            label = "CUE " + d.id;

        } else {

            label = "nota " + note + " (sin acción)";

        }

        if (midiStatus != null) midiStatus.setText("MIDI · " + label + " · vel " + velocity);

        action("MIDI " + label);

    }



    public void onMidiControl(int cc, int value) {

        int v = Math.max(0, Math.min(127, value));

        String label;

        if (cc == 1) {

            crossfader.setProgress(v * 100 / 127);

            applyCross();

            label = "cross " + v;

        } else if (cc == 7 || cc == 8) {

            DeckView d = cc == 7 ? deckA : deckB;

            d.setUserVolume(v * 100 / 127);

            label = "volumen " + d.id + " " + v;

        } else if (cc == 74 || cc == 75) {

            DeckView d = cc == 74 ? deckB : deckA;

            int pct = tempoMin + v * (tempoMax - tempoMin) / 127;

            d.setTempoPercent(pct);

            label = "tempo " + d.id + " " + pct + "%";

        } else if (cc == 80) {

            int beatsValue = 4 + v * 28 / 127;

            automix.setBeats(beatsValue);

            if (autoBeats != null) autoBeats.setProgress(beatsValue - 4);

            label = "beats " + beatsValue;

        } else {

            label = "CC" + cc + " " + v + " (sin acción)";

        }

        if (midiStatus != null) midiStatus.setText("MIDI · " + label);

    }



    public void onMidiState(String message) {

        if (midiStatus != null) midiStatus.setText("MIDI · " + message);

        refreshMidiUi();

    }



    // ------------------------------------------------------------------

    // Ciclo de vida

    // ------------------------------------------------------------------



    @Override

    protected void onActivityResult(int requestCode, int resultCode, Intent data) {

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_REC_PROJECTION) {

            if (resultCode == RESULT_OK && data != null) {

                startRecSession(true, resultCode, data);

            } else {

                startRecSession(false, 0, null);

                toast("Sin captura: se guarda solo el registro de sesión.");

            }

            return;

        }

        if (resultCode != RESULT_OK || data == null) return;



        if (requestCode == REQ_LIBRARY) {

            List<Uri> uris = new ArrayList<>();

            ClipData clip = data.getClipData();

            if (clip != null) {

                for (int i = 0; i < clip.getItemCount(); i++) {

                    Uri u = clip.getItemAt(i).getUri();

                    if (u != null) uris.add(u);

                }

            } else if (data.getData() != null) {

                uris.add(data.getData());

            }

            List<Track> tracks = new ArrayList<>();

            for (Uri u : uris) {

                try {

                    getContentResolver().takePersistableUriPermission(

                            u, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);

                } catch (Exception ignored) {

                }

                tracks.add(Track.from(this, u));

            }

            int added = library.addAll(tracks);

            library.save(this);

            analyzeAll();

            action("Biblioteca: +" + added + " pistas");

            return;

        }



        if (data.getData() == null) return;

        Uri uri = data.getData();

        try {

            getContentResolver().takePersistableUriPermission(

                    uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);

        } catch (Exception ignored) {

        }

        Track t = Track.from(this, uri);

        if (requestCode == REQ_A) loadTrack(deckA, t);

        else if (requestCode == REQ_B) loadTrack(deckB, t);

    }



    @Override

    public void onRequestPermissionsResult(int requestCode, String[] permissions,

                                           int[] grantResults) {

        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == 4242 && grantResults.length > 0

                && grantResults[0] == PackageManager.PERMISSION_GRANTED && midi != null) {

            midi.connect();

        }

        if (requestCode == MidiBle.REQ_BLE && midiBle != null) {

            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                midiBle.scan(this);

            } else {

                toast("Sin permiso Bluetooth no se puede buscar la controladora");

            }

            refreshMidiUi();

        }

        if (requestCode == PhoneLibrary.REQ_AUDIO) {

            if (grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                scanPhoneLibrary();

            } else {

                toast("Sin permiso de audio no se puede leer el móvil");

            }

        }

    }



    @Override

    protected void onPause() {

        if (library != null) library.save(this);

        super.onPause();

    }



    @Override

    protected void onDestroy() {

        if (audioSession != null) {

            AudioRelay.session = null;

            audioSession.release();

        }

        if (library != null) library.save(this);

        handler.removeCallbacks(ticker);

        if (automix != null) automix.stop();

        if (mixdownActive) {

            Intent service = new Intent(this, RecService.class);

            service.setAction(RecService.ACTION_STOP);

            try { startService(service); } catch (Exception ignored) { }

            mixdownActive = false;

        }

        if (midi != null) midi.disconnect();

        if (midiBle != null) midiBle.disconnect();

        if (audioRoute != null) audioRoute.stop();

        if (usbAudio != null) usbAudio.stop();

        if (deckA != null) deckA.release();

        if (deckB != null) deckB.release();

        if (mixEngine != null) mixEngine.release();

        executor.shutdownNow();

        deepExecutor.shutdownNow();

        super.onDestroy();

    }



    // ------------------------------------------------------------------

    // Helpers de UI

    // ------------------------------------------------------------------



    private LinearLayout card(int color) {

        LinearLayout l = new LinearLayout(this);

        l.setOrientation(LinearLayout.VERTICAL);

        l.setBackground(rounded(color, 14));

        l.setPadding(dp(12), dp(12), dp(12), dp(12));

        return l;

    }



    /** Superficies redondeadas y consistentes, sin bordes duros de prototipo. */

    private GradientDrawable rounded(int color, float radiusDp) {

        GradientDrawable g = new GradientDrawable();

        g.setColor(color);

        g.setCornerRadius(dp((int) radiusDp));

        return g;

    }



    private LinearLayout row() {

        LinearLayout l = new LinearLayout(this);

        l.setOrientation(LinearLayout.HORIZONTAL);

        l.setGravity(Gravity.CENTER_VERTICAL);

        return l;

    }



    /** Separador vertical con altura FIJA (mismo problema que spacerWidth). */

    private static final class SpaceV extends View {

        private final int heightPx;



        SpaceV(Context ctx, int heightPx) {

            super(ctx);

            this.heightPx = heightPx;

        }



        @Override protected void onMeasure(int widthSpec, int heightSpec) {

            // El ancho lo marca el padre (MATCH_PARENT); la altura nunca se estira.

            int w = MeasureSpec.getSize(widthSpec);

            if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) w = 1;

            setMeasuredDimension(w, heightPx);

        }

    }



    private View spacer(int px) {

        return new SpaceV(this, px);

    }



    /**

     * Separador con medida FIJA. Un View normal dentro de un LinearLayout

     * horizontal heredaba MATCH_PARENT de alto y se estiraba a toda la

     * pantalla: el mini-player media 2712 px y el contenido (peso 1) 0 px.

     * Forzando onMeasure ya no dependemos de los LayoutParams del padre.

     */

    private static final class Space extends View {

        private final int widthPx;



        Space(Context ctx, int widthPx) {

            super(ctx);

            this.widthPx = widthPx;

        }



        @Override protected void onMeasure(int widthSpec, int heightSpec) {

            setMeasuredDimension(widthPx, 1);

        }

    }



    private View spacerWidth(int px) {

        return new Space(this, px);

    }



    private TextView text(String value, int color, float size) {

        TextView tv = new TextView(this);

        tv.setText(value);

        tv.setTextColor(color);

        tv.setTextSize(size);

        return tv;

    }



    /** Párrafo que siempre cabe en su tarjeta: se ajusta, nunca se recorta. */

    private TextView paragraph(String value, int color, float size) {

        TextView tv = text(value, color, size);

        tv.setLayoutParams(matchWidth());

        tv.setSingleLine(false);

        tv.setEllipsize(null);

        tv.setPadding(0, dp(2), 0, dp(2));

        return tv;

    }



    private Button action(String label, View.OnClickListener listener) {

        Button b = new Button(this);

        b.setText(label);

        b.setTextSize(10f);

        b.setTextColor(palette.text);

        b.setBackground(rounded(palette.line, 8));

        b.setMinimumHeight(dp(34));

        b.setMinimumWidth(dp(46));

        b.setPadding(dp(10), dp(6), dp(10), dp(6));

        b.setOnClickListener(listener);

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(

                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        p.setMargins(dp(2), dp(2), dp(6), dp(2));

        b.setLayoutParams(p);

        return b;

    }



    /** Pestaña de consola (1 / Mix / 2) con estado activo visible. */

    private Button tab(String label, boolean active, View.OnClickListener listener) {

        Button b = new Button(this);

        b.setText(label);

        b.setAllCaps(false);

        b.setTextSize(16f);

        b.setTypeface(null, android.graphics.Typeface.BOLD);

        b.setStateListAnimator(null);

        b.setBackgroundColor(android.graphics.Color.TRANSPARENT);

        b.setTextColor(active ? palette.highlight : palette.text);

        b.setOnClickListener(listener);

        b.setLayoutParams(weight());

        return b;

    }



    private LinearLayout.LayoutParams matchWidth() {

        return new LinearLayout.LayoutParams(

                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

    }



    private LinearLayout.LayoutParams weight() {

        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

    }



    /** Ancho a medias para los dos decks de la consola lado a lado. */

    private LinearLayout.LayoutParams halfWidth(int leftMargin, int rightMargin) {

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,

                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        p.setMargins(leftMargin, 0, rightMargin, 0);

        return p;

    }



    private int dp(int value) {

        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);

    }



    private static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {

        public void onProgressChanged(SeekBar s, int p, boolean fromUser) { }

        public void onStartTrackingTouch(SeekBar s) { }

        public void onStopTrackingTouch(SeekBar s) { }

    }

}

