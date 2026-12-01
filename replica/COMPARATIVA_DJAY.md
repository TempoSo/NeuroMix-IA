# djay vs NeuroMix — comparativa técnica completa

> Documento de trabajo. Se actualiza cada vez que cambia el motor o se cablea un ajuste.
> Última revisión: djay 5.6.8 (build 66492) vs NeuroMix `rediseno-consola`.

## 0. Cómo se hizo (y qué límite tiene)

| Fuente | Qué se sacó |
|---|---|
| APK `djay.ver.5.6.8.build.66492.apk` (207 MB) | Lista de librerías, `.so`, `assets`, permisos, manifiesto |
| `lib/arm64-v8a/libdjayApp_arm64-v8a.so` (82,8 MB) | Simbolos C++/Obj-C++ del motor, efectos, transiciones, clases de análisis |
| `classes*.dex` (25,7 MB) | Capa Android (AudioManager, AudioFocus, MIDI, captura) |
| `assets/` (822 archivos) | Modelos de ML: beat tracker, detector de cortes, separador de stems |
| Manual oficial `help.algoriddim.com/user-manual/djay-android` | Semántica exacta de cada ajuste |
| Código NeuroMix | Inventario real de lo implementado |

**Límite clean-room:** del APK de djay solo se leen **nombres de símbolos y de recursos** para
entender la arquitectura. No se copia código, ni assets, ni modelos, ni se descompila lógica
propietaria. Todo lo de NeuroMix está escrito desde cero. Mixxx (GPL v2) se usa solo como
referencia de algoritmos de beatgrid/EQ.

---

## 1. Arquitectura: son dos mundos distintos

### djay 5.6.8

```
QML (Qt 6) AOT  →  ViewMode_simple / classic / pro / automix / fourdeck
        ↓ (puente Qt↔Obj-C++)
libdjayApp_arm64-v8a.so (82,8 MB)
  ├── ASCAudioSequencer        motor único, renderizado por bloques
  │     ├── ASCAudioPlayer     una instancia por deck, posición en beats
  │     ├── ASCAudioSequencerClock  reloj de beats global (BPM, compás, latencia)
  │     ├── ASCTimeStretchProcessorElastique  ← élastique Pro (zplane)
  │     ├── ASCResamplerProcessor  pitch/tempo independientes
  │     └── ASCMetronomePlayer
  ├── Sugar Bytes Turnado      toda la cadena de FX
  ├── ARKeyDetector            tonalidad
  ├── ARSegmentBoundaryDetectionProcessor  cortes/drops
  └── ARUnmixer2               Neural Mix (stems)
        ↓
oboe (AAudio / OpenSL ES)  →  salida
```

Detalles verificados en los símbolos:

- `ASCAudioSequencer::initWithTracksAndGroups` + `ASCAudioSequencerClock::setBpm` →
  **todo el audio cuelga de un reloj de beats**, no de un player independiente. Eso es lo que
  permite sync sample-accurate, loops sin hueco y cuantización real.
- `ASCAudioPlayer::setPositionInBeats` → la posición se mide **en beats**, no en segundos.
- `ASCAudioSequencerClock::updateAsyncLatency`, `setAsyncRenderingBufferingSize` →
  compensan latencia de salida para que el beat caiga donde debe.
- `ASCTimeStretchProcessorElastique::setTimeStretchFactor(double, double)` →
  factor de estiramiento independiente del pitch (key lock de verdad).
- `ASCAndroidAudioFileDecoder` con `AMediaExtractor` + `AMediaCodec` → decodificación nativa
  por MediaCodec, no MediaPlayer.
- `oboe` (781 símbolos) → salida de baja latencia por AAudio con fallback a OpenSL ES.
- `SBDjayLib`, `SBEffect`, `SBFilterBank`, `SBReverbHQ`, `SBVocodil`, `SBWOWFilter`,
  `SBTapeStopper`, `SBStutter`, `SBTriggerLooper`, `SBSliceArranger` →
  motor de FX **licenciado de Sugar Bytes** (ruta `sugarbytes.git/Turnado/djay/jni/` en los
  símbolos de compilación). Unidades disponibles: filtros multimodo, filter bank, chorus,
  flanger, phaser, delays (pattern/reverse/pitch), reverbs (Reverb3, HQ), looper, slicer,
  stutter, tape stopper, vocoder, amp/metal amp, lofi, ring mod, tonalizer.
- Modelos de ML en `assets/`:
  - `ARDeepBeatTrackerModel1011_9_quantized.tflite.crypt` (158 KB) → BPM + beatgrid por red neuronal
  - `ARSegmentBoundaryDetectorModel_quantized.tflite.zip` (1,4 MB) → cortes de sección / drops
  - `ARUnmixer2SuperLight_quantized.crypt` (2,3 MB) → separación de stems (Neural Mix)

### NeuroMix hoy

```
Android Views (Java puro, todo programático)
  MainActivity (2730 líneas) → 7 modos: decks, mixer, IA, automix, up next, librería, FX…
  DeckView (755)   → MediaPlayer + PlaybackParams + BassBoost/Equalizer/PresetReverb
  AutomixController (564) → transiciones por Runnable + ticker
  AudioAnalyzer (494)     → MediaExtractor + envolvente + autocorrelación + croma
  Library (312) → lista, cola, historial, caché bpm/key en SharedPreferences
  RecService (258) → AudioRecord + WAV propio
  MidiControl (194) → MidiManager, nota/CC
```

| Aspecto | djay | NeuroMix |
|---|---|---|
| UI | Qt6 + QML compilado AOT | Android Views programáticas |
| Motor | secuenciador propio con reloj de beats | un `MediaPlayer` por deck |
| Posición | beats (`double`) + reloj global | segundos (`int` ms) |
| Time-stretch | élastique Pro (zplane) | `PlaybackParams.setSpeed` (resample) |
| Key lock | real, independiente del tempo | **no**: al cambiar tempo cambia el pitch |
| Latencia | AAudio con compensación explícita | `MediaPlayer` (300–800 ms típico) |
| Sync | beat-accurate con intervalo configurable | alinea posición + ajusta % tempo |
| Loops | sin hueco, cuantizados por reloj | por `seek` + ticker |
| FX | Sugar Bytes Turnado (30+ unidades) | 3 toggles: BassBoost / Equalizer / PresetReverb |
| Stems | modelo neuronal propio | no existe (sustituido por simulación de UI) |
| Análisis BPM | red neuronal (DeepBeatTracker) | autocorrelación sobre envolvente |
| Detección de cortes | modelo TFLite | umbral de energía |
| Tonalidad | `ARKeyDetector` | correlación de croma con perfiles |
| Salida | oboe | `MediaPlayer` del sistema |

### Qué implica en la práctica

1. **El sync de NeuroMix no puede ser perfecto**: `MediaPlayer` no expone la posición de
   renderizado, así que el alineado se hace por `seek` y siempre queda un margen audible.
   djay lo hace dentro de su propio reloj, muestra a muestra.
2. **No hay key lock**: subir 6 % el tempo sube el pitch. djay lo mantiene. Esto es lo más
   visible en una sesión larga.
3. **Los FX son de sistema, no de cadena propia**: `BassBoost`/`Equalizer`/`PresetReverb` son
   efectos de Android atados al `audioSessionId` de cada `MediaPlayer`. No se pueden poner en
   serie, ni modular, ni automatizar por beat, y el orden no se controla.
4. **El análisis es heurístico**: acierta en música de pulso claro (house, techno, pop 4/4) y
   falla en breaks, jazz, material con swing fuerte o intros largas. El modelo de djay no falla
   ahí.
5. **Automix es una secuencia de estados**, no un motor: funciona, pero cada transición es un
   `Runnable` que interpola valores; no hay crossfader FX ni filtros barridos sample-accurate.

---

## 2. Lo que **no** se puede igualar clean-room (y cómo se rodea)

| Función de djay | Por qué no | Qué hace NeuroMix |
|---|---|---|
| Neural Mix (stems) | modelo neuronal propietario cifrado (patente) | interfaz equivalente con EQ de 3 bandas; documentado como simulación |
| élastique Pro V3 | licencia comercial de zplane | `PlaybackParams` (resample); sin key lock |
| Sugar Bytes Turnado | licencia comercial | efectos de sistema de Android |
| DeepBeatTracker | modelo TFLite propietario | autocorrelación + filtro paso alto |
| Detector de cortes | modelo TFLite propietario | umbral de energía sobre envolvente |
| Pre-cueing real | requiere 2 salidas simultáneas (Android no da) | descartado explícitamente |
| Latencia ultrabaja | requiere acceso a AAudio exclusivo | descartado explícitamente |

Ninguna de estas se va a "copiar". Se sustituyen por implementaciones propias y se dice
claramente en la UI y en `pending-features.md` qué es real y qué es aproximación.

---

## 3. Función por función

Leyenda: ✅ real y equivalente · 🟡 parcial o aproximado · ❌ no existe.

### 3.1 Decks y transporte

| Función | djay | NeuroMix | |
|---|---|---|---|
| Cargar pista | MediaCodec a buffer propio | `MediaPlayer` | 🟡 |
| Play / pausa | transporte del reloj | `MediaPlayer.start/pause` | ✅ |
| Cue points | hasta **16** por deck, con nombre y color | **1** (`cueSec`) | 🟡 |
| Auto-play al cue | sí | sí (setting) | ✅ |
| Loop | auto, manual, grid, pad, bounce, guardados (1–8) | **no existe** | ❌ |
| Beat jump | 1/2 … 32 beats | no | ❌ |
| Slip mode | sí | no | ❌ |
| Pitch bend / jog | sí, con inercia | plato solo visual | ❌ |
| Scratch / vinilo | sí | no | ❌ |
| Key lock | élastique, real | no | ❌ |
| Cambio de tonalidad | ± semitonos, con match por quinta | no | ❌ |
| Tempo fader | ±8 % a ±75 %, configurable | sí, rango configurable | ✅ |
| Sync | beat sync sample-accurate + intervalo | alinea posición y ajusta % | 🟡 |
| Editar BPM / beatgrid | sí, manual y por tapping | no | ❌ |
| Waveform | multi-modo, color por espectro, beatgrid encima | onda por energía + rejilla | 🟡 |
| Medidor de fase | sí | no | ❌ |

### 3.2 Mixer

| Función | djay | NeuroMix | |
|---|---|---|---|
| Crossfader | 5 curvas (Default/Linear/Constant Power/Dipped/Cut) | 3 curvas | 🟡 |
| Line faders | curva configurable | curva configurable | ✅ |
| EQ | 3 bandas Classic (−24…+6 dB, 3300/1000/264 Hz) o Isolator (kill en 275 Hz / 275–5000 Hz / 5000+ Hz) | `android.media.audiofx.Equalizer` (5 bandas fijas del dispositivo) | 🟡 |
| Filtro | multimodo con resonancia Baja/Media/Alta | intensidad de `BassBoost` | 🟡 |
| Gain / trim por canal | sí, con Auto Gain | volumen + auto gain | ✅ |
| VU meters | sí, por canal y master | no | ❌ |
| Headroom de salida | 0 / −6 / −9 / −12 / −24 dB | factor lineal aplicado al volumen | 🟡 |
| Salida mono | sí | no aplicable con `MediaPlayer` | ❌ |

Nota técnica: `MediaPlayer.setVolume` recorta a 1.0, así que un margen **positivo**
(+6 / +3 dB) no puede subir de 1.0 y en la práctica no hace nada. Los negativos sí funcionan.

### 3.3 FX

| Función | djay | NeuroMix | |
|---|---|---|---|
| Motor de FX | Sugar Bytes Turnado (filtros, filter bank, chorus, flanger, phaser, delays, reverbs, looper, slicer, stutter, tape stopper, vocoder, amp, lofi, ring mod, tonalizer) | 3 toggles de sistema | ❌ |
| Cadena de FX | varios FX en serie por deck | no hay cadena | ❌ |
| FX pre / post fader | conmutable | ajuste guardado | 🟡 |
| Instant FX / FX macro | sí, con beat | no | ❌ |
| Pads | hot cue, loop, slicer, sampler, beat jump | 4 marcadores de posición por deck | 🟡 |

### 3.4 Automix

| Función | djay | NeuroMix | |
|---|---|---|---|
| Transiciones | 13 clases (Automatic, Backspin, Distance Blend, Echo, EQ, Filter, Hands Up, Neural Mix, Reverb Blend, Reverse, Riser, Slow Down, Turnaround) | 10 estilos | 🟡 |
| Duración | por compases o automática | barras o segundos | ✅ |
| Ajuste de tempo | Off / Sync / Sync + tempo blend / Automatic | OFF / SYNC / SYNC+FUSIÓN / AUTO | ✅ |
| Orden aleatorio / repetir | sí | sí | ✅ |
| Tiempo máximo por pista | sí | sí | ✅ |
| Punto de inicio / fin | sí, por compases o segundos | sí | ✅ |
| Transición con stems | Neural Mix | no | ❌ |

### 3.5 Biblioteca

| Función | djay | NeuroMix | |
|---|---|---|---|
| Fuente | MediaStore, carpetas, streaming, catálogo | carpeta vía SAF | 🟡 |
| Buscador | sí | **no** | ❌ |
| Filtros por BPM / tonalidad | sí | no | ❌ |
| Carátulas | sí, reales | iniciales generadas | 🟡 |
| Listas de reproducción | sí, editables | cola + historial | 🟡 |
| Ordenar | varios criterios, con similitud y distancia armónica | ajustes guardados, sin efecto | 🟡 |
| Borrar pista | sí | no | ❌ |
| Análisis BPM / key | red neuronal + `ARKeyDetector` | heurístico propio, cacheado | 🟡 |
| Detección de cortes / drops | modelo TFLite | umbral de energía | 🟡 |

### 3.6 MIDI, grabación, sistema

| Función | djay | NeuroMix | |
|---|---|---|---|
| MIDI | learn, perfiles, cientos de controladores, MIDI OUT, clock | mapa fijo de notas y CC | 🟡 |
| Grabación | mix interno, varios formatos | WAV por `AudioPlaybackCapture` (API ≥ 29) | 🟡 |
| Audio focus / interrupciones | gestionado | **no** | ❌ |
| Wake lock | sí | no | ❌ |
| Tema claro / oscuro | sí, + temas de deck | fijo oscuro | ❌ |
| Idiomas | multi-idioma | solo español | ❌ |
| Accesibilidad | etiquetado completo | 2 `contentDescription` en toda la app | ❌ |

---

## 4. Ajuste por ajuste: qué hace djay y qué hace el nuestro

Los nombres en **negrita** son la clave de `SharedPreferences` en NeuroMix.

### 4.1 General → Carga de canciones

| Ajuste | djay | NeuroMix |
|---|---|---|
| Iniciar reproducción al cargar | la pista arranca sola al soltarla en el deck | `gen_start_play`: **guardado, sin efecto** |
| Restablecer EQ, FX, tempo | deja el canal limpio en cada carga | `gen_reset_eq`: guardado, sin efecto |
| Restablecer controles de Neural Mix | vuelve los stems a 0 dB | `gen_reset_neural`: guardado, sin efecto (no hay stems) |
| Proteger disco activo | evita cargar por error encima del deck sonando | `gen_protect_disk`: guardado, sin efecto |
| Ir a Cue Point al cargar | posiciona en el cue guardado | `gen_cue`: guardado, sin efecto |
| Activar loop al cargar | reactiva el loop guardado | `gen_loop`: guardado, sin efecto |

### 4.2 General → Modo del sync

| Ajuste | djay | NeuroMix |
|---|---|---|
| Tipo de sincronización | *BEAT + BPM* alinea beats; *BPM only* solo iguala el tempo | `gen_sync_type`: guardado, sin efecto. El sync siempre alinea posición y tempo a la vez |
| Intervalo de sincronización | *1 beat* o *1 bar*: cada cuánto re-engancha | `gen_sync_interval`: guardado, sin efecto |
| Mantener sync tras pausa, scratch o salto de cue | el deck sigue clavado después de tocar | `gen_keep_sync`: guardado, sin efecto |
| Mantener sync al cargar canción | hereda el sync del deck | `gen_sync_on_load`: guardado, sin efecto |
| Restablecer tempo al desactivar sync | vuelve el tempo a 0 % | `gen_reset_tempo`: guardado, sin efecto |

### 4.3 General → Control de tempo

| Ajuste | djay | NeuroMix |
|---|---|---|
| Rango | ±8 / ±10 / ±16 / ±25 / ±50 / ±75 % | **`tempo_range`**: cableado de verdad (`setTempoRange`) |
| Invertir slider de tempo | sube al bajar el fader | **`gen_invert_slider`**: cableado (se aplica al mover el fader), sin flechas ± |
| Retraso de reproducción | 0–400 ms antes de que suene el play | **`gen_play_delay`**: cableado en `DeckView.togglePlay()` con `Handler.postDelayed` |
| Retraso de pausa | 0–400 ms antes de que pare | **`gen_pause_delay`**: cableado igual |

### 4.4 General → Crossfader FX

| Ajuste | djay | NeuroMix |
|---|---|---|
| Reproducción automática al mover el crossfader | el deck que entra arranca solo | `gen_xfade_autoplay`: guardado, sin efecto |
| Modo de sincronización | Off / Sync / Sync + Blend (mezcla tempo y fase) | `gen_xfade_sync`: guardado, sin efecto |
| Tipo de Crossfader FX | Echo, Filter, Tremolo, Sweep, Riser, Neural Mix + Tempo Blend y "Mix now" | **no existe** |

### 4.5 Sonido → Mixer

| Ajuste | djay | NeuroMix |
|---|---|---|
| Crossfader curva | Default, Linear, Constant Power (dipping), Dipped, Cut | **`snd_xfade_curve`**: el botón cicla las 5 opciones, pero el motor usa `cross_curve` con **3** curvas. Las opciones 3 y 4 caen en "energía constante" |
| Linefader curva | Default, Linear, Dipped, Cut | **`snd_line_curve`**: cableado (3 curvas) |
| Tipo de ecualizador | *Classic* (−24…+6 dB, 3300/1000/264 Hz) o *Isolator* (kill total). También layouts Neural Mix | **`snd_eq`**: cableado. *Isolator* desactiva el preset del `Equalizer`; **no hay kill real ni frecuencias djay**, son las 5 bandas del teléfono |
| Resonancia del filtro | Baja, Media, Alta | **`snd_filter`**: cableado, escala la fuerza del `BassBoost` (×0,5 / ×1 / ×1,2) |
| Ruta FX | pre-fader (el FX se oye aunque bajes el canal) o post-fader | **`snd_fx_route`**: se guarda y se aplica al estado, pero los FX de Android no tienen concepto de pre/post real |

### 4.6 Sonido → Volumen y salida de audio

| Ajuste | djay | NeuroMix |
|---|---|---|
| Gain automático | iguala el volumen percibido entre pistas | **`snd_autogain`**: cableado, aplica la ganancia calculada del análisis |
| Desvincular ganancia de controlador y pantalla | permite mover el fader físico sin saltar el de pantalla (soft takeover + ghost fader) | **`snd_unlink_gain`**: cableado parcialmente (solo afecta al flag de UI) |
| Salida mono | suma L+R | **`snd_mono`**: `setMonoOutput()` guarda el flag pero `MediaPlayer` no permite downmix. **Sin efecto real** |
| Limitador de audio | limitador real en el bus master | **`snd_limiter`**: cableado, pero es un clamp a 0.9, no un limitador con lookahead |
| Margen de salida | 0 / −6 / −9 / −12 / −24 dB (y +3 / +6) | **`snd_output_margin`**: cableado como factor lineal. Los valores positivos no pueden pasar de 1.0 |

### 4.7 Automix

| Ajuste | djay | NeuroMix |
|---|---|---|
| Transición | Automatic, Fade, Filter, EQ, Echo, Dissolve, Neural Mix (+ Backspin, Riser, Slow Down, Turnaround, Hands Up, Reverb Blend, Distance Blend) | **`am_transition`**: cableado a 10 estilos. El desplegable ofrece 14; los índices 10–13 colapsan a *ALEATORIO* |
| Duración | barras (auto según BPM) o segundos | **`am_duration_mode`** + **`am_duration_bars`**: el modo está cableado; las **barras** solo cambian desde el panel Automix, el setting no las aplica |
| Ajustar tempo | Off / Sync / Sync + tempo blend / Automatic | **`am_tempo`**: cableado a los 4 modos del controlador |
| Usar orden aleatorio | sí | **`am_shuffle`**: cableado |
| Repetir | sí | **`am_repeat`**: cableado |
| Tiempo máximo de reproducción | corta la pista a X minutos | **`am_max_time`**: cableado (dispara la transición antes) |
| Punto de inicio / fin | por compases o segundos | `am_start_*` / `am_end_*`: el controlador respeta `startPoint()`, pero los campos de segundos/barras del panel son los que mandan |

### 4.8 Biblioteca

| Ajuste | djay | NeuroMix |
|---|---|---|
| Rango de BPM | limita el análisis o el filtro a un rango | `lib_bpm_range`: guardado, sin efecto |
| Detección de cambio de tempo | avisa si la pista cambia de BPM | `lib_tempo_change`: guardado, sin efecto |
| Match de tonalidad | Exact o Fuzzy (rueda de quintas) | `lib_key_match`: guardado, sin efecto |
| Formato de tonalidad | Camelot, clásico, Open Key… | `lib_key_format`: guardado, sin efecto |
| Ordenar por | BPM, tonalidad, similitud, distancia… | `lib_sort`: guardado, sin efecto |
| Teclas en colores | colorea por compatibilidad armónica | `lib_key_colors`: guardado, sin efecto |
| Eliminar de la cola al reproducir | la pista sale de Up Next al sonar | `lib_queue_remove`: cableado |

### 4.9 Avanzado

| Ajuste | djay | NeuroMix |
|---|---|---|
| Auto-play al activar cue point | salta y suena | `adv_cue_autoplay`: guardado, sin efecto |
| Guardar bucle activo al poner cue | el cue guarda también el loop | `adv_loop_save`: guardado, **no hay loops** |
| Fijar el Start CUE al comienzo del bucle | sí | `adv_loop_start`: guardado, sin loops |
| Desactivar el bucle al saltar fuera | sí | `adv_loop_exit`: guardado, sin loops |
| Cuantizar bucles al beat | sí | `adv_loop_quantize`: guardado, sin loops |
| Formato de grabación | WAV, AIFF, MP3… | `adv_rec_format`: guardado. **Siempre WAV** 44,1 kHz / 16 bit / estéreo |
| Pre-Cueing: selección automática | elige la salida de auriculares sola | `adv_precue_auto`: guardado. No hay bus de cue (Android no da 2 salidas) |

### 4.10 Dispositivos MIDI

| Ajuste | djay | NeuroMix |
|---|---|---|
| Modo Cut del crossfader | el crossfader del controlador corta en seco | `midi_cut`: guardado, sin efecto sobre el mapa fijo |
| Invertir crossfader | invierte A/B | **`midi_invert`**: cableado (sí invierte) |
| Bluetooth MIDI | emparejamiento desde la app | no; depende del sistema |

---

## 5. Roadmap: qué haría falta para igualar y para superar

### P0 — se puede hacer ya, impacto alto

| # | Qué | Por qué | Esfuerzo |
|---|---|---|---|
| 1 | ~~Key lock~~ | **hecho**: `PlaybackParams.setSpeed()` + `setPitch(1.0)` da tono constante sin motor propio. Botón KEY por deck + ajuste persistente | — |
| 2 | Loops reales | `seekTo` + ticker de fin ya existe para Automix; falta UI de loop in/out, cuantización a beat y los saved loops | medio |
| 3 | Hot cues múltiples (4 por deck) | hoy hay 1 cue + 4 pads de posición sin persistir; unirlos en un solo modelo persistente | medio |
| 4 | Audio focus + wake lock | sin esto, una llamada o el bloqueo de pantalla matan la sesión. Es el fallo más "de app real" que queda | bajo |
| 5 | VU meters | `Visualizer` por `audioSessionId` ya está disponible, porque los FX ya usan la sesión | bajo |
| 6 | Buscador de biblioteca | `EditText` que filtra `Library.songs`; hoy no hay ni uno | bajo |
| 7 | Ajustes triviales que sí se pueden cumplir | *Iniciar reproducción*, *Restablecer EQ/tempo*, *Mantener sync tras pausa*, *Tipo de sync* | bajo |
| 8 | Crossfader de 5 curvas | dos curvas más en `applyGain` | bajo |
| 9 | Formato de grabación | WAV ya funciona; añadir MP3/OGG es cambiar el encoder de `RecService` | medio |

### P1 — paridad seria

| # | Qué | Nota |
|---|---|---|
| 10 | Beat jump y quantize | reutiliza `beats[]` del analizador |
| 11 | Beatgrid editable | mover la rejilla a mano y guardar el offset por pista |
| 12 | Ordenar y filtrar por BPM / tonalidad | los datos **ya existen** en `AudioAnalyzer`; solo falta la UI |
| 13 | Match armónico (rueda de quintas) | tabla de 24 tonalidades y distancia; fácil con la key ya detectada |
| 14 | Detección de cambio de tempo | comparar BPM por tramos dentro del análisis |
| 15 | Cadena de FX propia | `AudioEffect` en serie no da; haría falta procesar PCM. Es el paso previo al motor propio |
| 16 | Grabación sin `MediaProjection` | capturar el mix dentro de la app en vez de la pantalla |

### P2 — motor nuevo (el salto de verdad)

| # | Qué | Qué desbloquea |
|---|---|---|
| 17 | Motor propio: `MediaExtractor` + `MediaCodec` → `AudioTrack` | posición en samples, loops sin hueco, cue preciso, VU real, mono real, limitador real, cadena de FX |
| 18 | Time-stretch propio (WSOLA o SoundTouch, GPL) | key lock de calidad, no solo "pitch fijo" |
| 19 | Reloj de beats global | sync y cuantización sample-accurate, como `ASCAudioSequencerClock` |
| 20 | MIDI learn | hoy el mapa es fijo |
| 21 | Temas claro/oscuro y multi-idioma | `Palette` ya está centralizada, es barato |

### Lo que nunca habrá (y está bien)

Neural Mix, élastique Pro, Sugar Bytes Turnado, DeepBeatTracker y el detector de cortes
son tecnología licenciada o patentada. No se copian. Se sustituyen por lo de arriba y se
dice abiertamente en la app y en `pending-features.md`.

---

## 6. Dónde NeuroMix puede superar a djay

No compite en motor: pierde. Compite en todo lo demás.

| Ventaja | Detalle |
|---|---|
| Sin cuenta ni nube | todo local; la biblioteca no sale del teléfono |
| Sin paywall en lo básico | djay limita grabación, Neural Mix y FX tras suscripción; aquí no hay nada que desbloquear |
| Automix configurable desde el panel | djay esconde casi todo en Ajustes; aquí transición, duración y tempo están a un toque |
| Diagnóstico a la vista | exportar logs desde Ajustes; ninguna app de DJ de consumo lo hace |
| Peso y arranque | 0,18 MB contra 207 MB |
| Honestidad de estado | `pending-features.md` dice qué es real y qué no; djay no distingue "Neural Mix" de "EQ de 3 bandas" |

El ángulo comercial no es "mejor que djay", es **"lo que necesitas para pinchar en casa,
sin cuenta, sin suscripción y sin 200 MB"**.

---

## 7. Resumen de lo verificado en este análisis

- djay 5.6.8 = **Qt 6 + QML compilado** sobre un motor C++ propio (`libdjayApp`, 82,8 MB)
  que no usa `MediaPlayer`: decodifica con MediaCodec y renderiza con oboe.
- Su sync, loops y cueing cuelgan de un **reloj de beats global**, no de players sueltos.
  Eso explica por qué su sync es exacto y el nuestro no puede serlo.
- Time-stretch = **élastique de zplane**; FX = **Sugar Bytes Turnado**;
  stems = **modelo neuronal cifrado**; BPM y cortes = **modelos TFLite**.
- NeuroMix replica la **superficie** (pantallas, ajustes, Automix, biblioteca) con
  `MediaPlayer` + DSP propio, y desde hoy con **key lock real**.
- Los huecos grandes y honestos: loops, hot cues múltiples, VU, audio focus, búsqueda
  y motor propio. Están en el roadmap de arriba, no escondidos.



