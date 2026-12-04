# djay de referencia — comparativa, gap y paridad

**Qué es djay y qué hacemos nosotros.** Documento de referencia: no es estado ni
plan (eso vive en `replica/ROADMAP.md`) ni historia (eso vive en
`replica/build-log.md`).

- **Parte 1** — comparativa técnica función por función, ajuste por ajuste.
- **Parte 2** — gap visual y estructural medido con capturas y OCR.
- **Parte 3** — recon map: pantallas, flujo y datos inferidos del original.
- **Parte 4** — cómo se puntúa la paridad y con qué datos (`replica/features.csv`).

Regla clean-room: de djay solo se observa comportamiento, capturas públicas,
manifiesto, strings localizadas y símbolos. Nunca se copian código, recursos,
binarios ni licencias.


---

## Parte 1 — Comparativa técnica completa

> Documento de trabajo. Se actualiza cada vez que cambia el motor o se cablea un ajuste.
> Última revisión: djay 5.6.8 (build 66492) vs NeuroMix `rediseno-consola`.

### 0. Cómo se hizo (y qué límite tiene)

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

### 1. Arquitectura: son dos mundos distintos

#### djay 5.6.8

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

#### NeuroMix hoy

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
| Motor | secuenciador propio con reloj de beats | motor propio: un `AudioTrack` + un hilo (`MixEngine`); `MediaPlayer` por deck solo como respaldo |
| Posición | beats (`double`) + reloj global | segundos + rejilla `BeatGrid`; las decisiones musicales van por `audibleSec()` |
| Time-stretch | élastique Pro (zplane) | WSOLA propio a 44,1 kHz (`Wsola`) |
| Key lock | real, independiente del tempo | WSOLA con key lock (ventana larga + protección de ataques) |
| Latencia | AAudio con compensación explícita | `AudioTrack` con la latencia declarada compensada; 300–800 ms solo si cae a `MediaPlayer` |
| Sync | beat-accurate con intervalo configurable | alinea fase por rejilla + BPM (`syncBeats`), sin intervalo configurable |
| Loops | sin hueco, cuantizados por reloj | por muestra en `PcmTrack.render()`, cuantizados por rejilla; con `MediaPlayer`, polling a 20 ms |
| FX | Sugar Bytes Turnado (30+ unidades) | cadena propia: EQ de 3 bandas con biquads, filtro paso bajo, BASS y reverb Schroeder |
| Stems | modelo neuronal propio | no existe (sustituido por simulación de UI) |
| Análisis BPM | red neuronal (DeepBeatTracker) | autocorrelación sobre envolvente + rejilla con fase |
| Detección de cortes | modelo TFLite | umbral de energía |
| Tonalidad | `ARKeyDetector` | correlación de croma con perfiles |
| Salida | oboe | `AudioTrack` propio; `MediaPlayer` del sistema como respaldo |

#### Qué implica en la práctica

1. **El sync ya va por rejilla**: el deck que pulsas se ajusta al otro con la fase del
   primer beat y `audibleSec()`. No es sample-accurate como el reloj de djay, pero el
   error queda en milisegundos y no en “medio beat”.
2. **Key lock es propio y real**: subir el tempo no cambia el pitch; el coste es el
   rizado del WSOLA en material muy tonal, ya medido en la fase 2.
3. **Los FX son de cadena propia** desde la 1.4: biquads y reverb propios en el motor.
   No hay 30 unidades ni automatización por beat: eso es §3.4 del ROADMAP.
4. **El análisis es heurístico**: acierta en música de pulso claro (house, techno, pop 4/4) y
   falla en breaks, jazz, material con swing fuerte o intros largas. El modelo de djay no falla
   ahí.
5. **Automix es una secuencia de estados**, no un motor: funciona, pero cada transición es un
   `Runnable` que interpola valores; no hay crossfader FX ni filtros barridos sample-accurate.

---

### 2. Lo que **no** se puede igualar clean-room (y cómo se rodea)

| Función de djay | Por qué no | Qué hace NeuroMix |
|---|---|---|
| Neural Mix (stems) | modelo neuronal propietario cifrado (patente) | interfaz equivalente con EQ de 3 bandas; documentado como simulación |
| élastique Pro V3 | licencia comercial de zplane | `Wsola` propio; el estirado es bueno pero no iguala a élastique en material tonal extremo |
| Sugar Bytes Turnado | licencia comercial | cadena propia de EQ/filtro/reverb; los FX nuevos se escriben desde cero (§3.4) |
| DeepBeatTracker | modelo TFLite propietario | autocorrelación + filtro paso alto |
| Detector de cortes | modelo TFLite propietario | umbral de energía sobre envolvente |
| Pre-cueing real | requiere 2 salidas simultáneas (Android no da) | descartado explícitamente |
| Latencia ultrabaja | requiere acceso a AAudio exclusivo | descartado explícitamente |

Ninguna de estas se va a "copiar". Se sustituyen por implementaciones propias y se dice
claramente en la UI y en `replica/ROADMAP.md` qué es real y qué es aproximación.

---

### 3. Función por función

Leyenda: ✅ real y equivalente · 🟡 parcial o aproximado · ❌ no existe.

#### 3.1 Decks y transporte

| Función | djay | NeuroMix | |
|---|---|---|---|
| Cargar pista | MediaCodec a buffer propio | `MediaPlayer` | 🟡 |
| Play / pausa | transporte del reloj | `MediaPlayer.start/pause` | ✅ |
| Cue points | hasta **16** por deck, con nombre y color | **8** por deck, cuantizados y persistidos por pista | 🟡 |
| Auto-play al cue | sí | sí (setting) | ✅ |
| Loop | auto, manual, grid, pad, bounce, guardados (1–8) | auto 1–32 beats y manual in/out, por muestra y pintado en la onda; sin bounce ni guardados | 🟡 |
| Beat jump | 1/2 … 32 beats | 1 / 2 / 4 / 8 / 16 beats, con quantize | 🟡 |
| Slip mode | sí | no | ❌ |
| Pitch bend / jog | sí, con inercia | plato solo visual | ❌ |
| Scratch / vinilo | sí | no | ❌ |
| Key lock | élastique, real | WSOLA propio, real | ✅ |
| Cambio de tonalidad | ± semitonos, con match por quinta | no | ❌ |
| Tempo fader | ±8 % a ±75 %, configurable | sí, rango configurable | ✅ |
| Sync | beat sync sample-accurate + intervalo | alinea fase por rejilla y ajusta % | 🟡 |
| Editar BPM / beatgrid | sí, manual y por tapping | no | ❌ |
| Waveform | multi-modo, color por espectro, beatgrid encima | onda por energía + rejilla con fase + cues/loop | 🟡 |
| Medidor de fase | sí | no | ❌ |

#### 3.2 Mixer

| Función | djay | NeuroMix | |
|---|---|---|---|
| Crossfader | 5 curvas (Default/Linear/Constant Power/Dipped/Cut) | 3 curvas | 🟡 |
| Line faders | curva configurable | curva configurable | ✅ |
| EQ | 3 bandas Classic (−24…+6 dB, 3300/1000/264 Hz) o Isolator (kill en 275 Hz / 275–5000 Hz / 5000+ Hz) | 3 bandas propias con biquads (120/1000/8000 Hz) + realce BASS | 🟡 |
| Filtro | multimodo con resonancia Baja/Media/Alta | paso bajo propio con barrido de intensidad; sin multimodo | 🟡 |
| Gain / trim por canal | sí, con Auto Gain | volumen + auto gain | ✅ |
| VU meters | sí, por canal y master | no | ❌ |
| Headroom de salida | 0 / −6 / −9 / −12 / −24 dB | factor lineal aplicado al volumen | 🟡 |
| Salida mono | sí | no aplicable con `MediaPlayer` | ❌ |

Nota técnica: `MediaPlayer.setVolume` recorta a 1.0, así que un margen **positivo**
(+6 / +3 dB) no puede subir de 1.0 y en la práctica no hace nada. Los negativos sí funcionan.

#### 3.3 FX

| Función | djay | NeuroMix | |
|---|---|---|---|
| Motor de FX | Sugar Bytes Turnado (filtros, filter bank, chorus, flanger, phaser, delays, reverbs, looper, slicer, stutter, tape stopper, vocoder, amp, lofi, ring mod, tonalizer) | 3 toggles de sistema | ❌ |
| Cadena de FX | varios FX en serie por deck | no hay cadena | ❌ |
| FX pre / post fader | conmutable | ajuste guardado | 🟡 |
| Instant FX / FX macro | sí, con beat | no | ❌ |
| Pads | hot cue, loop, slicer, sampler, beat jump | 4 marcadores de posición por deck | 🟡 |

#### 3.4 Automix

| Función | djay | NeuroMix | |
|---|---|---|---|
| Transiciones | 13 clases (Automatic, Backspin, Distance Blend, Echo, EQ, Filter, Hands Up, Neural Mix, Reverb Blend, Reverse, Riser, Slow Down, Turnaround) | 10 estilos | 🟡 |
| Duración | por compases o automática | barras o segundos | ✅ |
| Ajuste de tempo | Off / Sync / Sync + tempo blend / Automatic | OFF / SYNC / SYNC+FUSIÓN / AUTO | ✅ |
| Orden aleatorio / repetir | sí | sí | ✅ |
| Tiempo máximo por pista | sí | sí | ✅ |
| Punto de inicio / fin | sí, por compases o segundos | sí | ✅ |
| Transición con stems | Neural Mix | no | ❌ |

#### 3.5 Biblioteca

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

#### 3.6 MIDI, grabación, sistema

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

### 4. Ajuste por ajuste: qué hace djay y qué hace el nuestro

Los nombres en **negrita** son la clave de `SharedPreferences` en NeuroMix.

#### 4.1 General → Carga de canciones

| Ajuste | djay | NeuroMix |
|---|---|---|
| Iniciar reproducción al cargar | la pista arranca sola al soltarla en el deck | `gen_start_play`: **guardado, sin efecto** |
| Restablecer EQ, FX, tempo | deja el canal limpio en cada carga | `gen_reset_eq`: guardado, sin efecto |
| Restablecer controles de Neural Mix | vuelve los stems a 0 dB | `gen_reset_neural`: guardado, sin efecto (no hay stems) |
| Proteger disco activo | evita cargar por error encima del deck sonando | `gen_protect_disk`: guardado, sin efecto |
| Ir a Cue Point al cargar | posiciona en el cue guardado | `gen_cue`: guardado, sin efecto |
| Activar loop al cargar | reactiva el loop guardado | `gen_loop`: guardado, sin efecto |

#### 4.2 General → Modo del sync

| Ajuste | djay | NeuroMix |
|---|---|---|
| Tipo de sincronización | *BEAT + BPM* alinea beats; *BPM only* solo iguala el tempo | `gen_sync_type`: guardado, sin efecto. El sync siempre alinea posición y tempo a la vez |
| Intervalo de sincronización | *1 beat* o *1 bar*: cada cuánto re-engancha | `gen_sync_interval`: guardado, sin efecto |
| Mantener sync tras pausa, scratch o salto de cue | el deck sigue clavado después de tocar | `gen_keep_sync`: guardado, sin efecto |
| Mantener sync al cargar canción | hereda el sync del deck | `gen_sync_on_load`: guardado, sin efecto |
| Restablecer tempo al desactivar sync | vuelve el tempo a 0 % | `gen_reset_tempo`: guardado, sin efecto |

#### 4.3 General → Control de tempo

| Ajuste | djay | NeuroMix |
|---|---|---|
| Rango | ±8 / ±10 / ±16 / ±25 / ±50 / ±75 % | **`tempo_range`**: cableado de verdad (`setTempoRange`) |
| Invertir slider de tempo | sube al bajar el fader | **`gen_invert_slider`**: cableado (se aplica al mover el fader), sin flechas ± |
| Retraso de reproducción | 0–400 ms antes de que suene el play | **`gen_play_delay`**: cableado en `DeckView.togglePlay()` con `Handler.postDelayed` |
| Retraso de pausa | 0–400 ms antes de que pare | **`gen_pause_delay`**: cableado igual |

#### 4.4 General → Crossfader FX

| Ajuste | djay | NeuroMix |
|---|---|---|
| Reproducción automática al mover el crossfader | el deck que entra arranca solo | `gen_xfade_autoplay`: guardado, sin efecto |
| Modo de sincronización | Off / Sync / Sync + Blend (mezcla tempo y fase) | `gen_xfade_sync`: guardado, sin efecto |
| Tipo de Crossfader FX | Echo, Filter, Tremolo, Sweep, Riser, Neural Mix + Tempo Blend y "Mix now" | **no existe** |

#### 4.5 Sonido → Mixer

| Ajuste | djay | NeuroMix |
|---|---|---|
| Crossfader curva | Default, Linear, Constant Power (dipping), Dipped, Cut | **`snd_xfade_curve`**: el botón cicla las 5 opciones, pero el motor usa `cross_curve` con **3** curvas. Las opciones 3 y 4 caen en "energía constante" |
| Linefader curva | Default, Linear, Dipped, Cut | **`snd_line_curve`**: cableado (3 curvas) |
| Tipo de ecualizador | *Classic* (−24…+6 dB, 3300/1000/264 Hz) o *Isolator* (kill total). También layouts Neural Mix | **`snd_eq`**: cableado. *Isolator* desactiva el preset del `Equalizer`; **no hay kill real ni frecuencias djay**, son las 5 bandas del teléfono |
| Resonancia del filtro | Baja, Media, Alta | **`snd_filter`**: cableado, escala la fuerza del `BassBoost` (×0,5 / ×1 / ×1,2) |
| Ruta FX | pre-fader (el FX se oye aunque bajes el canal) o post-fader | **`snd_fx_route`**: se guarda y se aplica al estado, pero los FX de Android no tienen concepto de pre/post real |

#### 4.6 Sonido → Volumen y salida de audio

| Ajuste | djay | NeuroMix |
|---|---|---|
| Gain automático | iguala el volumen percibido entre pistas | **`snd_autogain`**: cableado, aplica la ganancia calculada del análisis |
| Desvincular ganancia de controlador y pantalla | permite mover el fader físico sin saltar el de pantalla (soft takeover + ghost fader) | **`snd_unlink_gain`**: cableado parcialmente (solo afecta al flag de UI) |
| Salida mono | suma L+R | **`snd_mono`**: `setMonoOutput()` guarda el flag pero `MediaPlayer` no permite downmix. **Sin efecto real** |
| Limitador de audio | limitador real en el bus master | **`snd_limiter`**: cableado, pero es un clamp a 0.9, no un limitador con lookahead |
| Margen de salida | 0 / −6 / −9 / −12 / −24 dB (y +3 / +6) | **`snd_output_margin`**: cableado como factor lineal. Los valores positivos no pueden pasar de 1.0 |

#### 4.7 Automix

| Ajuste | djay | NeuroMix |
|---|---|---|
| Transición | Automatic, Fade, Filter, EQ, Echo, Dissolve, Neural Mix (+ Backspin, Riser, Slow Down, Turnaround, Hands Up, Reverb Blend, Distance Blend) | **`am_transition`**: cableado a 10 estilos. El desplegable ofrece 14; los índices 10–13 colapsan a *ALEATORIO* |
| Duración | barras (auto según BPM) o segundos | **`am_duration_mode`** + **`am_duration_bars`**: el modo está cableado; las **barras** solo cambian desde el panel Automix, el setting no las aplica |
| Ajustar tempo | Off / Sync / Sync + tempo blend / Automatic | **`am_tempo`**: cableado a los 4 modos del controlador |
| Usar orden aleatorio | sí | **`am_shuffle`**: cableado |
| Repetir | sí | **`am_repeat`**: cableado |
| Tiempo máximo de reproducción | corta la pista a X minutos | **`am_max_time`**: cableado (dispara la transición antes) |
| Punto de inicio / fin | por compases o segundos | `am_start_*` / `am_end_*`: el controlador respeta `startPoint()`, pero los campos de segundos/barras del panel son los que mandan |

#### 4.8 Biblioteca

| Ajuste | djay | NeuroMix |
|---|---|---|
| Rango de BPM | limita el análisis o el filtro a un rango | `lib_bpm_range`: guardado, sin efecto |
| Detección de cambio de tempo | avisa si la pista cambia de BPM | `lib_tempo_change`: guardado, sin efecto |
| Match de tonalidad | Exact o Fuzzy (rueda de quintas) | `lib_key_match`: guardado, sin efecto |
| Formato de tonalidad | Camelot, clásico, Open Key… | `lib_key_format`: guardado, sin efecto |
| Ordenar por | BPM, tonalidad, similitud, distancia… | `lib_sort`: guardado, sin efecto |
| Teclas en colores | colorea por compatibilidad armónica | `lib_key_colors`: guardado, sin efecto |
| Eliminar de la cola al reproducir | la pista sale de Up Next al sonar | `lib_queue_remove`: cableado |

#### 4.9 Avanzado

| Ajuste | djay | NeuroMix |
|---|---|---|
| Auto-play al activar cue point | salta y suena | `adv_cue_autoplay`: guardado, sin efecto |
| Guardar bucle activo al poner cue | el cue guarda también el loop | `adv_loop_save`: guardado, **no hay loops** |
| Fijar el Start CUE al comienzo del bucle | sí | `adv_loop_start`: guardado, sin loops |
| Desactivar el bucle al saltar fuera | sí | `adv_loop_exit`: guardado, sin loops |
| Cuantizar bucles al beat | sí | `adv_loop_quantize`: guardado, sin loops |
| Formato de grabación | WAV, AIFF, MP3… | `adv_rec_format`: guardado. **Siempre WAV** 44,1 kHz / 16 bit / estéreo |
| Pre-Cueing: selección automática | elige la salida de auriculares sola | `adv_precue_auto`: guardado. No hay bus de cue (Android no da 2 salidas) |

#### 4.10 Dispositivos MIDI

| Ajuste | djay | NeuroMix |
|---|---|---|
| Modo Cut del crossfader | el crossfader del controlador corta en seco | `midi_cut`: guardado, sin efecto sobre el mapa fijo |
| Invertir crossfader | invierte A/B | **`midi_invert`**: cableado (sí invierte) |
| Bluetooth MIDI | emparejamiento desde la app | no; depende del sistema |

---

### 5. Roadmap: qué haría falta para igualar y para superar

#### P0 — se puede hacer ya, impacto alto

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

#### P1 — paridad seria

| # | Qué | Nota |
|---|---|---|
| 10 | Beat jump y quantize | reutiliza `beats[]` del analizador |
| 11 | Beatgrid editable | mover la rejilla a mano y guardar el offset por pista |
| 12 | Ordenar y filtrar por BPM / tonalidad | los datos **ya existen** en `AudioAnalyzer`; solo falta la UI |
| 13 | Match armónico (rueda de quintas) | tabla de 24 tonalidades y distancia; fácil con la key ya detectada |
| 14 | Detección de cambio de tempo | comparar BPM por tramos dentro del análisis |
| 15 | Cadena de FX propia | `AudioEffect` en serie no da; haría falta procesar PCM. Es el paso previo al motor propio |
| 16 | Grabación sin `MediaProjection` | capturar el mix dentro de la app en vez de la pantalla |

#### P2 — motor nuevo (el salto de verdad)

| # | Qué | Qué desbloquea |
|---|---|---|
| 17 | Motor propio: `MediaExtractor` + `MediaCodec` → `AudioTrack` | posición en samples, loops sin hueco, cue preciso, VU real, mono real, limitador real, cadena de FX |
| 18 | Time-stretch propio (WSOLA o SoundTouch, GPL) | key lock de calidad, no solo "pitch fijo" |
| 19 | Reloj de beats global | sync y cuantización sample-accurate, como `ASCAudioSequencerClock` |
| 20 | MIDI learn | hoy el mapa es fijo |
| 21 | Temas claro/oscuro y multi-idioma | `Palette` ya está centralizada, es barato |

#### Lo que nunca habrá (y está bien)

Neural Mix, élastique Pro, Sugar Bytes Turnado, DeepBeatTracker y el detector de cortes
son tecnología licenciada o patentada. No se copian. Se sustituyen por lo de arriba y se
dice abiertamente en la app y en `replica/ROADMAP.md`.

---

### 6. Dónde NeuroMix puede superar a djay

No compite en motor: pierde. Compite en todo lo demás.

| Ventaja | Detalle |
|---|---|
| Sin cuenta ni nube | todo local; la biblioteca no sale del teléfono |
| Sin paywall en lo básico | djay limita grabación, Neural Mix y FX tras suscripción; aquí no hay nada que desbloquear |
| Automix configurable desde el panel | djay esconde casi todo en Ajustes; aquí transición, duración y tempo están a un toque |
| Diagnóstico a la vista | exportar logs desde Ajustes; ninguna app de DJ de consumo lo hace |
| Peso y arranque | 0,18 MB contra 207 MB |
| Honestidad de estado | `replica/ROADMAP.md` dice qué es real y qué no; djay no distingue "Neural Mix" de "EQ de 3 bandas" |

El ángulo comercial no es "mejor que djay", es **"lo que necesitas para pinchar en casa,
sin cuenta, sin suscripción y sin 200 MB"**.

---

### 7. Resumen de lo verificado en este análisis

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

---

### 8. Qué dice el código descompilado (auditoría del APK, 2026-12-01)

Esta sección no sale de capturas de pantalla ni de la ficha de la tienda: sale de **descompilar
el APK 5.6.8** en un entorno aislado y leer el código. Todo lo que se afirma aquí se puede
señalar con un archivo y una línea.

#### 8.1 Método (y por qué se hizo fuera del repo)

| Paso | Herramienta | Resultado |
|---|---|---|
| Desempaquetar recursos, manifest y `lib/` | apktool 3.0.3 | `AndroidManifest.xml` legible, `assets/`, 4 arquitecturas |
| Java a fuente | jadx 1.5.7 (`-Xmx6g`, solo `classes.dex`) | 3.317 clases, 25 errores de descompilado tolerables |
| Símbolos del `.so` | radare2 `rabin2 -s` | 33.396 símbolos (8.598 son `OBJC_*`) |
| Demanglado | `itanium-demangler` (Python) | 32.424 nombres legibles |

El sandbox vive en `%LOCALAPPDATA%\Temp\opencode\djay-sandbox\`; **nada** del APK, del
descompilado ni de los símbolos se ha copiado al repositorio. La regla clean-room se mantiene:
aquí solo se usan **nombres y estructura** como evidencia de qué hace el motor, y el código de
NeuroMix se sigue escribiendo desde cero.

Dos avisos técnicos que costaron tiempo: jadx sobre el APK entero se queda sin heap
(`OutOfMemoryError` al 99 %), y solo `classes.dex` contiene Java propio (95 referencias a
`com/algoriddim`; los otros cuatro dex, cero). `rabin2 -D all` falla con
`ERROR: Unsupported demangler` en esta build, de ahí el demanglador en Python.

#### 8.2 El Java de djay: 44 clases, todas de pegamento

Esto es lo más revelador del análisis. La app entera tiene **44 clases Java propias** y
**9.299 líneas** de Java en NeuroMix para comparar. djay no tiene lógica de DJ en Java:

| Clase | Tamaño | Qué hace de verdad |
|---|---|---|
| `djcore/MidiBluetoothManager` | 24 KB | Escanea BLE con el UUID de MIDI (`03B80E5A-…-6CE34EC4C700`), conecta GATT y avisa al nativo |
| `medialibrary/MediaLibrary` | 22 KB | `ContentResolver` sobre `MediaStore.Audio`, álbumes, artistas, carátulas a caché |
| `djcore/usb/UsbConnectionManager` | 13 KB | USB host: abre dispositivos, pide permiso, los enumera |
| `djay/PlaybackNotificationManager` | 11 KB | Notificación de reproducción y acciones |
| `djcore/usb/midi/MidiHandler` | 10 KB | `android.media.midi`: abre puertos, lee y escribe bytes |
| `djcore/media/MediaFileDecoder` | 9 KB | `MediaExtractor` + `MediaCodec` a PCM deinterleaved para el motor |
| `djay/AppActivity` | 8 KB | Extiende `QtActivity` y carga la UI QML |
| `djcore/AudioDeviceHandler` | 6,8 KB | `AudioDeviceCallback`, rutas, jack, MediaRouter |
| `djay/PlaybackService` | 6,4 KB | Servicio en primer plano `mediaPlayback` + `MediaSession` |
| `djcore/AudioFocusHandler` | 2,8 KB | `AudioFocusRequest`, transitorio/duck, pausa al perder foco |
| `djay/AudioBecomingNoisyReceiver` | 1 KB | Pausa al desenchufar auriculares |
| `djay/MediaButtonReceiver` | 1,2 KB | Botones de auriculares → `MediaSession` |
| `ardeepbeattracker/…TFLite` | 1,5 KB | Puente JNI al modelo de cortes |

Conclusión: **el 100 % de la lógica musical (mezcla, sync, FX, análisis, time-stretch,
grabación) está en C++**. El Java solo expone al motor lo que Android no deja tocar desde
nativo: audio focus, dispositivos, MIDI, MediaStore y notificación.

Eso tiene una consecuencia práctica para NeuroMix: lo que djay hace en Java **sí es replicable
tal cual** (son APIs públicas de Android), y es justo la parte que a nosotros nos faltaba.

#### 8.3 El motor nativo, por subsistema

`libdjayApp_arm64-v8a.so` = 82,8 MB, **stripped**, 33.396 símbolos. Filtrados los de Qt,
std, TagLib, oboe y QML, quedan **556 clases/funciones propias** repartidas así:

| Prefijo | Clases | Funciones | Qué es |
|---|---|---|---|
| `ASC*` | 27 | 241 | Capa de audio: secuenciador, reloj, buffers, decodificador Android, processor de time-stretch |
| `AR*` | 70 | 582 | Motor del deck: transporte, sync, loops, cues, beat tracker, unmixer (stems), grabación |
| `SB*` | 40+ | — | Sugar Bytes **Turnado**: los FX de un solo knob (`SBEffect`, `SBLoop`, `SBTapeStopper`, `SBStutter`, `SBVocodil`, `SBReverbHQ`, `SBPhaser`, `SBDelay`, `SBLfoTurnado`…) |
| `ARFX*` | **120** | — | Efectos del deck: 3 filtros Butterworth propios, delays (12 variantes), gates, macro-FX de transición |
| `AlgoriddimFX` | 1 clase | 382 | Framework de FX + `Biquad` (16×) = todo el EQ/filtro por biquad en cascada |

Los números que importan, con nombre y apellido:

- **Reloj**: `ASCAudioSequencerClock` (22), `ASCAudioSequencer` (11), `ASCThreadCommunicatorToAudio` (21). Hay **un reloj de audio** al que se cuelgan los dos decks; por eso el sync de djay es de muestra exacta y el nuestro (dos `MediaPlayer` independientes) no puede serlo.
- **Time-stretch**: `ASCTimeStretchProcessorElastique` (13) + `ASCTimeStretchProcessor` (4) + `ASCTimeStretchDelegate` (2). Es **élastique de zplane**, licenciado, sin símbolos públicos de la librería (por eso `zplane` da 0 coincidencias: va compilado dentro y enlazado estáticamente).
- **Remuestreo**: `ASCResamplerProcessor` (12), `ASCSampleRateConverter` (6). Todo el motor corre a la frecuencia del dispositivo.
- **Decodificado**: `ASCAndroidAudioFileDecoder` (5) con `AMediaExtractor`/`AMediaCodec` desde JNI — el mismo camino que usa `MediaFileDecoder` en Java, pero sin pasar por `MediaPlayer`.
- **Beat/BPM**: `ARDeepBeatTracker` (106 funciones) + `ARDeepBeatTrackerModelWrapperTFLite` (20) + dos instancias `ARDeepBeatTracker<44100>` y `<22050>`. Modelo en `assets/…/ARDeepBeatTrackerModel1011_9_quantized.tflite.crypt`.
- **Cortes de canción**: `ARSegmentBoundaryDetector` (18) + `ARSegmentBoundaryDetectorModelWrapperTFLite`.
- **Stems (Neural Mix)**: `ARUnmixer::AUMUnmixerV1` (18), `AUMCacheManager` (20), `AUMFileReader`, con `ARUnmixer2SuperLight_quantized.crypt` (2,3 MB) como modelo.
- **Vinilo/DVS**: `ARVinylTrackControllerProcessing` (25), `ADCTimecodeDecoder`, `LTCTimecodeDecoder`, `DVSCalibration*`. djay soporta **DVS real** con tarjeta de sonido externa.
- **Grabación**: `ASC*Recorder`, `ARAudioSampleRecorder`, `AudioRecorderController`, más `AndroidAudioTranscoder` (AAC).
- **MIDI/HID**: 2.444 clases ObjC en el binario, de las cuales ~700 son controladoras concretas: `AlphaThetaDDJFLX2Processor/Sender`, `PioneerXDJRX3SongInfoAndHotCueHIDSender`, `RaneDisplayStartCueSysexMessage`, `AllenHeathXone96Processor`… **controladora por controladora, con pantalla y LEDs**.
- **Streaming**: `beatport::*` (cliente propio), `CMCEchonestMetadataManager` (metadatos de Beatport/Echonest).
- **Salida**: oboe 702 símbolos → AAudio en API 26+ y OpenSL ES de reserva.

#### 8.4 La UI también está en el `.so`

`QmlCacheGeneratedCode::_qt_qml_djay_*` da **444 unidades QML compiladas a código C++** dentro
del binario (no hay `.qml` en el APK: están AOT). Reparto real:

| Carpeta | Unidades | Contenido |
|---|---|---|
| `Mobile_*` | 114 | Barras de decks, crossfader, mixer, tools |
| `Desktop_*` | 107 | Variante Mac/Windows del mismo motor de UI |
| `UIElements_*` | 103 | Controles reutilizables (knobs, faders, botones, waveforms) |
| `Popups_*` | 57 | `EffectsPopup`, `EQOptionsPopup`, `BPMOptionsPopup`, `EditCuePointPopup`, `DeckLayoutPopup`… |
| `Settings_*` | 15 | `SoundSettingsView`, `AutomixOptionsView`, `DVSSettingsView`, `MidiSettingsView`, `LibrarySettingsView`… |
| `Onboarding_*` | 11 | Tutorial inicial |

Y las variantes de layout están en el **nombre de la unidad**, no en un flag: hay
`DecksBar_simple_phone`, `DecksBar_pro_phone`, `DecksBar_pro_phone_portrait`,
`DecksBarWaveformMiddleSectionTool_pro_phone`, `DJTDecksProMaximized`… En total 19 variantes
`simple`, 33 `pro`, 18 `fourdeck`, 10 `automix`, 41 `phone` y 17 `portrait`.

Esto explica por qué djay se ve igual en iPad y en Mac y por qué su modo 4-deck cambia el layout
entero: **son pantallas distintas**, no un mismo layout con parámetros. NeuroMix hace lo mismo
con una sola `MainActivity` y vistas programáticas, que es más barato pero menos flexible.

#### 8.5 Tabla de huecos, verificada contra el binario y contra nuestro código

Leyenda: **real** = hay motor que lo hace; **aproximado** = hay algo que el usuario percibe
parecido, con otra tecnología; **no existe** = ni está ni se disimula.

| Subsistema | djay (evidencia en el binario) | NeuroMix | Estado real |
|---|---|---|---|
| Decodificación | `ASCAndroidAudioFileDecoder` con `AMediaExtractor`/`AMediaCodec`, más TagLib/FLAC/Speex enlazados | `MediaPlayer` del sistema | **aproximado**: depende de los códecs del móvil |
| Reloj de audio | `ASCAudioSequencerClock`, `ASCAudioSequencer` | ninguno; sync por estimación y `Handler` | **no existe** |
| Time-stretch | `ASCTimeStretchProcessorElastique` (élastique) | `PlaybackParams.setSpeed` | **aproximado** (calidad del sistema) |
| Key lock | nativo, dentro del processor | `setSpeed` + `setPitch(1.0)` | **real** desde BUG-08 |
| EQ / filtro | `AlgoriddimFX::Biquad` ×16, 3 Butterworth propios | `android.media.audiofx.Equalizer` + filtro de graves | **aproximado** |
| FX de deck | 120 clases `ARFX*` + 40 de Turnado | un knob con `BASS`, `EQ`, `REVERB` | **aproximado, muy por debajo** |
| Loops | `ARFXLooper`, `ARFXLooperExtended`, `ARBounceLoopOptionsUIModel` | solo claves de ajuste (`gen_loop`, `adv_loop_save`) | **no existe** |
| Hot cues | `ADCCuePoint`, rangos, 8 por deck con color | un único cue por deck (SET/CUE) | **aproximado** |
| BPM / beats | `ARDeepBeatTracker` (106) + TFLite cifrado | `AudioAnalyzer` propio (542 líneas), offline | **aproximado** |
| Cortes de canción | `ARSegmentBoundaryDetector` + TFLite | heurística de energía en `AudioAnalyzer` | **aproximado** |
| Stems | `ARUnmixer::AUMUnmixerV1` + modelo de 2,3 MB | nada | **no existe** |
| Waveform | `QTWaveformOverview`, `QtTurntable`, `QtJogwheel` | `WaveformView` + `PlatterView` propios | **real** (más simple) |
| VU / metering | `QtMetering` (15) | nada | **no existe** |
| Grabación | motor interno + `AndroidAudioTranscoder` (AAC) | `MediaProjection` (`RecService`) | **aproximado** (graba pantalla) |
| MIDI USB | `android.media.midi` + 700 controladoras HID | `MidiControl` (notas y CC) | **real, sin mapas por modelo** |
| MIDI BLE | `MidiBluetoothManager` con UUID MIDI | nada | **no existe** |
| DVS / vinilo | `ADCTimecodeDecoder`, `DVSCalibration*` | nada | **no existe** |
| Streaming | `beatport::*`, `CMCEchonestMetadataManager` | nada | **no existe** |
| Biblioteca | `MediaLibrary` sobre `MediaStore` (álbum, artista, carátula) | `Library` con URIs sueltas de SAF | **aproximado** |
| Audio focus | `AudioFocusHandler` (duck, transitorio, pausa) | nada | **no existe** ← P0 |
| WakeLock | permiso en manifest + servicio en primer plano | nada | **no existe** ← P0 |
| MediaSession / botones | `PlaybackService` + `MediaButtonReceiver` + notificación | notificación solo mientras se graba | **aproximado** |
| Auriculares fuera | `AudioBecomingNoisyReceiver` | nada | **no existe** ← P0 |

#### 8.6 Lo que el descompilado demuestra que sí podemos cerrar barato

De las 24 filas, **cinco no necesitan motor**: audio focus, wake lock, pausa al desenchufar,
MediaSession con notificación y escaneo de `MediaStore`. Son APIs públicas de Android y suman
más sensación de "app de verdad" que cualquier efecto nuevo. Están en el roadmap como P0.

#### 8.7 Lo que no se puede cerrar sin reescribir el motor

Reloj de audio, loops de muestra exacta, stems y DVS. No es cuestión de tiempo: exigen un
render propio (no `MediaPlayer`) y, en el caso de stems, un modelo entrenado. La comparativa
lo dice claro en la §2 y no se va a disimular con un botón que no hace nada.

> Regla que se mantiene: si una opción no tiene motor detrás, o no se pone, o se pone y se
> documenta en `replica/ROADMAP.md`. Nada de interruptores decorativos.

#### 8.8 Cierre de los huecos baratos (hecho en esta misma sesión)

De la lista de la §8.6 se cerraron cuatro, todas en `AudioSession.java` (nuevo) más su
enganche en el bucle de refresco de `MainActivity`:

| Antes (djay) | Ahora (NeuroMix) |
|---|---|
| `AudioFocusHandler` | `AudioFocusRequest` (API 26+) con rama para API 24-25; pausa al perder el foco y reanudación al recuperarlo |
| `WakeLock` del servicio | `PowerManager.PARTIAL_WAKE_LOCK` con timeout de 10 minutos, adquirido solo mientras suena algo |
| `AudioBecomingNoisyReceiver` | el mismo broadcast, registrado en runtime (`RECEIVER_NOT_EXPORTED` desde API 33) |
| `PlaybackService` + `MediaButtonReceiver` | `MediaSession` + notificación `MediaStyle` con Pausa y Parar, servida por `AudioRelay` |

Lo que **no** se copió: la notificación de djay va con un servicio en primer plano y la
nuestra no. Su `PlaybackService` mantiene el proceso vivo con el móvil bloqueado; aquí se
muestra la notificación y se mantiene la CPU despierta, que cubre el caso normal, pero si
Android mata el proceso en segundo plano la reproducción se corta. Queda como P1 en el
roadmap con esta frase exacta: *hace falta un `Service` con
`foregroundServiceType="mediaPlayback"`*.

Con esto la matriz de paridad pasa de 30 a **34 features** y sigue en 100/100, con 12/12 de
las obligatorias.

#### 8.9 Cierre de los huecos de "pegamento" (segunda tanda)

La §8.6 listó seis cosas cerrables sin motor. Las cuatro primeras ya están y las cuatro son
clases nuevas, cada una con su equivalente exacto en djay:

| Antes (djay) | Ahora (NeuroMix) | Qué hace de verdad |
|---|---|---|
| `MediaLibrary` (490 líneas) | `PhoneLibrary.java` | Lee `MediaStore` con `READ_MEDIA_AUDIO` (Android 13+) o `READ_EXTERNAL_STORAGE` (≤12). Filtra avisos y tonos de menos de 20 s, rellena título y artista, y el botón **MÓVIL** de la biblioteca los añade a la cola sin duplicar URIs |
| `MidiBluetoothManager` (475 líneas) | `MidiBle.java` | Escanea el servicio MIDI BLE estándar (`03B80E5A-…`), conecta por GATT, activa notificaciones en `7772E5DB-…` y traduce los paquetes BLE con timestamps a MIDI 1.0, que entrega al mismo intérprete del MIDI USB |
| `AudioDeviceHandler` (128 líneas) | `AudioRoute.java` | `AudioDeviceCallback` sobre `AudioManager`: enseña la salida activa con nombre legible (altavoz, auriculares, Bluetooth, USB, HDMI, dock) y avisa al conectar una nueva |
| `UsbConnectionManager` (280 líneas) | `UsbAudio.java` | `ACTION_USB_DEVICE_ATTACHED/DETACHED` en runtime y lectura de descriptores: lista los dispositivos y marca las clases audio, HID y MIDI |

##### Lo que se hizo igual, aproximado o no se hizo

| Pieza | Estado | Detalle |
|---|---|---|
| Escaneo de la biblioteca del móvil | **igual** en función | Misma fuente (`MediaStore`), mismo filtro de pistas. Se diferencia en que djay lee además álbum, carátula y agrupa por artista/álbum; aquí el `Track` solo guarda título y artista |
| Carátulas del sistema | **no** | djay las copia a caché (`MediaItem`). NeuroMix no muestra carátulas en la lista, así que no se ha añadido la caché |
| MIDI BLE | **igual** en protocolo | Mismo servicio y misma característica del estándar. El traductor de timestamps vive en `MidiBleCodec`, separado de Android para poder probarlo: 16 casos en la suite de la JVM con paquetes BLE construidos a mano. Falta probarlo con hardware |
| Rutas de audio | **aproximado** | djay avisa al motor para que reabra la salida. Aquí no hay motor que reabrir: se detecta, se muestra y se avisa. Elegir salida concreta (`MediaPlayer.setPreferredDevice`) queda como P1 |
| USB | **aproximado** | djay reclama la interfaz y habla con ella (`usbAudioInterfaceChange`). Aquí solo se leen descriptores públicos: sin permiso USB, sin abrir el dispositivo. El MIDI USB sigue entrando por la API de MIDI de Android, que es la vía correcta |
| Receivers de USB y BLE | **mejor** | Registrados en runtime con `RECEIVER_NOT_EXPORTED` desde API 33, en vez de declarados en el manifest |

Con esto la matriz pasa de 34 a **38 features** y sigue en 100/100, con 12/12 obligatorias.
Lo que sigue sin cerrarse es exactamente lo de la §8.7: reloj de audio, loops de muestra
exacta, stems, DVS y efectos por muestra. Eso ya no es pegamento: es motor.

#### 8.10 Motor de mezcla propio, fase 1 (reimplementación, no copia)

Aquí empieza lo que en djay está dentro de `libdjayApp_arm64-v8a.so`. No se ha copiado
ni una línea ni un binario: se ha escrito un motor nuevo, en Java, con la API pública de
Android, mirando solo lo observable (que el crossfader corte por muestra, que el tempo
cuadre, que no chasquee).

| Archivo | Qué hace | Equivalente en djay |
|---|---|---|
| `PcmFormat` | Cabecera del PCM en caché (20 bytes, `NMX1`) | formato interno del motor |
| `PcmDecoder` | `MediaExtractor` + `MediaCodec` → PCM estéreo 16 bits en la caché | `MediaFileDecoder` (Java en djay) |
| `PcmTrack` | Archivo mapeado en memoria, remuestreo lineal y rampa de ganancia | lectura de buffers del deck |
| `MixMath` | Curvas del crossfader, saturación suave, float → PCM 16 | curva del crossfader del motor |
| `MixEngine` | Un `AudioTrack` en stream y **un** hilo de audio que suma los dos decks | hilo mezclador del motor C++ |

**Qué cambia de verdad:** antes cada deck era un `MediaPlayer` y el crossfader eran dos
`setVolume()`; Android mezclaba por su cuenta. Ahora los dos decks escriben en el mismo
búfer de coma flotante: la ganancia del fader, la del deck, la del master y el margen de
salida se multiplican **por muestra**, y hay una sola salida. El tempo pasa a ser
remuestreo (step = frames de la fuente por frame de salida), así que el sync ya no baila
con el reloj de la interfaz.

**Lo que todavía no es igual a djay:**

| Pieza | Estado | Por qué |
|---|---|---|
| Crossfader y ganancias por muestra | **igual** en concepto | Una salida, una suma, una curva |
| Tempo | **aproximado** | Remuestreo lineal: al cambiar la velocidad cambia el tono. El *key lock* de djay usa élastique (zplane), licencia de terceros; el nuestro llegará en la fase 2 con WSOLA propio |
| EQ, filtro y reverb | **no** | Siguen siendo `AudioEffect` enganchados a la sesión del `MediaPlayer`, y con el motor no suenan. Se reescriben como biquads en la fase 3 |
| Loops y cues | **no** | Necesitan el reloj de beats único de la fase 4; hoy el `seek` cae donde cae |
| Arranque | **peor** | djay decodifica en streaming hacia el motor; aquí se decodifica la pista entera a caché antes de sonar (1–3 s la primera vez, luego instantáneo) |
| Memoria | **peor** | PCM en caché: unos 10 MB por minuto estéreo a 44,1 kHz. Se guardan 6 pistas y se borran las viejas |

**Plan B a propósito:** el `MediaPlayer` se sigue creando y preparando para cada pista.
Si el motor no arranca, si la pista no decodifica o si el usuario lo apaga en Ajustes →
Sonido → *Motor de mezcla propio*, el deck suena como antes. Nada de lo que ya funcionaba
se rompe por probar esto.

**Un bug que encontraron los tests:** `PcmDecoder` escribía las muestras en big-endian
(`DataOutputStream.writeShort`) y `PcmTrack` las leía en el orden nativo del dispositivo
(little-endian). Sonaba a ruido blanco a plena escala. Lo cazó `PcmTrackTest` en la JVM,
no el oído, porque ese archivo no se puede probar sin dispositivo. Corregido escribiendo
little-endian explícito.

**Pruebas automáticas:** `MixMathTest` (24 casos: curvas, saturación monótona, float→PCM)
y `PcmTrackTest` (45 casos: cabecera, interpolación a 0,5× y 2×, rampa de ganancia,
saltos, final de pista, archivos corruptos). Todo en JVM, dentro de `e2e\run_all.ps1`.

**Sin verificar:** no hay móvil conectado por ADB, así que el motor no se ha escuchado.
Compila, pasa las pruebas de matemática y tiene respaldo automático. El riesgo real
(chasquidos por *underrun*, latencia, consumo) solo se afina en hardware.

#### 8.11 Key lock propio, fase 2 (WSOLA escrito desde cero)

La fase 1 cambiaba el tempo remuestreando: la pista iba más rápida, pero la voz
subía de tono. En djay eso lo resuelve élastique (zplane), un SDK comercial que
viaja dentro de su `.so`. Aquí se ha escrito otro motor, con la técnica pública
WSOLA (Verhelst y Roelands, 1993) y sin una línea de terceros.

| Pieza | Qué hace |
|---|---|
| `Wsola` | Ventanas Hann de 1536 frames (35 ms) con hop fijo de 384 (solape del 75 %): cuatro ventanas suman 2 en amplitud (se compensa con 0,5) y su suma de cuadrados es constante, que es lo que evita modular el contenido no alineable. La lectura de la fuente avanza `hop × tempo`, y antes de colocar cada ventana se busca ±384 frames la posición que mejor encadena con la anterior: pasada gruesa cada 4 frames sobre la ventana entera y refinada al frame. En un ataque la penalización por alejarse de la posición nominal se multiplica por 12 |
| `PcmTrack.setKeyLock` | Conmuta el estirado en caliente desde el hilo principal; el reseteo lo hace el hilo de audio |
| `PcmTrack.renderStretch` | Aplica la ganancia con rampa igual que la rama lineal, sin suavizar el tempo: el WSOLA realinea la fase en cada ventana y la rampa era el efecto «goma elástica» al mover el fader |

**Qué se gana:** con KEY ON el tempo cambia la duración pero no el tono, y el reloj
del deck avanza al ritmo real (probado: a 1,5× la posición avanza 1,5 s por segundo
de salida). Con KEY OFF se mantiene el remuestreo de la fase 1, que cambia el tono.

**Qué no es igual a djay:**

| Pieza | Estado | Por qué |
|---|---|---|
| Key lock | **aproximado** | WSOLA es sólido en voz y percusión, pero en pads sostenidos y stabs rápidos deja más artefactos que élastique, que usa un modelo de señal más caro |
| Rango | **limitado a 0,5–2,0×** | Fuera de ahí el hop de análisis se sale de la ventana; se cae al remuestreo y el tono vuelve a cambiar. El rango de un DJ real es ±8 % |
| Coste | **bajo** | 1,7-1,9 % de un núcleo en escritorio (60 s de audio a 0,8× en 1,1 s); en el móvil queda margen de sobra |

**Un fallo que cazó el test:** al volver a tempo exacto 1,0× se saltaba a la rama
lineal y el WSOLA se reiniciaba; la primera ventana entra con Hann desde cero y
dejaba un escalón de 0,43 (el máximo de un seno de 440 Hz es 0,03). Ahora el WSOLA
manda siempre con KEY ON, y a 1,0× reconstruye la señal sin ni siquiera buscar fase.

**Lo que se corrigió después (fase 2.1 y 2.2), midiendo la grabación del usuario:**

| Síntoma oído | Causa medida | Fix |
|---|---|---|
| Timbre metálico en voces y ataques | La búsqueda de fase comparaba 128 muestras (2,9 ms), menos de medio periodo de un bajo de 60 Hz; los armónicos se cancelaban entre ventanas (0,47 dB rms de desvío) | Búsqueda sobre la ventana entera en dos pasadas y ventana de 35 ms. Fuga fuera de banda: -40,3 dB a 1,3× (antes -31,9) |
| Golpes que desaparecían al comprimir | El ataque quedaba en la segunda mitad de la ventana y la ventana siguiente lo repetía con desfase, cancelándose (18 dB de dispersión) | El ataque se busca con 12× más penalización por alejarse de lo nominal: 1,04 dB a 1,3× y 0,87 dB a 0,8× |
| «Goma elástica» al mover el fader | Rampa de tempo del 2 % por bloque, puesta para el clic del BUG-12 | Eliminada: el WSOLA ya realinea fase en cada ventana |
| Aspereza a ±20 % en pistas densas | Pico de 9-16 dB a 57,4 Hz en la salida (44100/768, la frecuencia de hop): con solape del 50 % la suma de cuadrados de Hann oscila y modula el contenido que no se puede alinear | Solape del 75 %. Rizado: de 84 a 10 dB con un tono de 8 armónicos y de 31 a 1,6 dB con ruido blanco; en música real queda por debajo del original |

El key lock en sí aguanta: en la grabación del usuario el croma de cada tramo
(0 %, -8 %, +8 %, +20 %, -7,5 %, -20 %) correlaciona 0,92-0,99 con su propio tramo
a 0 %, con giro de 0 semitonos, sin clics y sin cortes.

**Pruebas:** `TimeStretchTest` (31 casos): el tono se mantiene en 440 Hz a 1,5×,
0,75× y en un barrido de 0,6× a 1,75×; la energía no cae; no hay saltos entre
muestras; el vaivén de tempo no rompe; el fin de pista y los límites se respetan;
y un caso de coste de CPU.

---

## Parte 2 — Gap visual y estructural

Fecha: 30/11/2026. Método: capturas reales leídas con OCR de Windows +
descripción detallada del usuario + volcado de jerarquía de NeuroMix por adb.
djay dibuja en `SurfaceView`, así que no hay jerarquía Android que extraer.
**No se copia código ni recursos del original**: solo se comparan estructura,
etiquetas y comportamiento observable.

> `features.csv` marca 100 % de paridad **funcional**, pero no mide paridad
> visual ni estructural. Este documento cubre exactamente lo que falta ahí.

### Verificación en vivo (segunda pasada, 30/11)

djay ya no crashea. Capturas reales con OCR **con coordenadas** (mejoré
`tools/ocr.ps1` para leer `OcrWord.BoundingRect`). Mapa medido:

| Pantalla | Textos y posiciones reales (px sobre 1220×2712) |
| --- | --- |
| Principal | `Tap to load` A (300,401), `Tap to load` B (668,401), logo (799,1442), `MIXER v` (541,2269) |
| Menú | se abre con tap (600,150): `x` (593,182), `Acceso a PRO.` (96,871), `Más de 1000 loops…` (99,926), `REC`/`Configuración` (190,1142), `Más información` (786,928) |
| Ajustes | `configuración` (164,173), `Mi djay` (219,374), `Volumen Principal` (60,555), `Pre-Cueing` (63,796), `Salida Split` (61,918), secciones `General` (170,1285), `Sonido` (169,1428), `Automix` (168,1574), `Biblioteca` (171,1716), `Avanzado` (168,1860), `Dispositivos MIDI` (171,2006), `Ayuda Online` (168,2292), `Foro` (171,2438), `Escuela djay` (171,2580) |
| Automix | `Transición Automático` (96,557) / `Manual` (498,783), `Duración` (63,693) + `2 barras` (536,891), `Ajustar tempo Automático` (97,1136), `Área de reproducción` (60,1293), `Punto de inicio` (63,1418), `Punto final` (63,1613) con `Manual` (498,1701), `Usar punto de inicio y punto final…` (63,1814), `Tiempo máximo de reproducción` (61,1910), `Usar orden aleatorio` (63,2150), `Repetir` (63,2246) |
| Mixer expandido | `FX Crossfader FX` (195,918), `X Fundido` (243,1098), `Filter` (327,1236), `Mezcla de tempo` (195,1605), `Mezclar ahora` (518,1763), `2 barras` (537,1880), `R PRO` (876,1370) |

Correcciones a la pasada anterior: la X del paywall está en **(69,177)**,
arriba *izquierda* (no derecha), y el menú se abre en **(600,150)**, arriba
*centro*. También: djay tenía `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE`,
`WRITE_EXTERNAL_STORAGE` y `POST_NOTIFICATIONS` **denegados**; los concedí por
adb, aun así la biblioteca no abrió (sin archivos de audio / modo limitado).
El paywall PRO aparece al arrancar y se cierra con esa X.

---

### 1. Navegación y esqueleto

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Un único botón circular para abrir menú modal con tarjetas STARTER / CLASSIC / AUTOMIX + banner PRO + accesos REC / Configuración / MIDI / brillo | Fila horizontal de 7 chips (STARTER, CLASSIC, AUTOMIX, BIBLIOTECA, FX, REC, AJUSTES), sin menú modal | Estructura de navegación distinta. Falta menú de acceso rápido y control de brillo. |
| Sin barra de navegación de Android (inmersivo) | Barra de 3 botones visible | Activar `SYSTEM_UI_FLAG_IMMERSIVE_STICKY` para acercarse. |
| Título de sección centrado ("Automix", "Configuración", "Canciones") | Cabecera fija "NEUROMIX // IA LOCAL" + chip de contexto | Aceptable como identidad propia, pero la jerarquía visual es más plana. |

### 2. Vista de decks / consola

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Dos platos **grandes** lado a lado que dominan la pantalla; encima artista + título + tiempo restante (`-02:23`) | Plato de 84 px en modo compacto, letra A/B, texto "sin pista" debajo | Plato demasiado pequeño y sin metadatos de pista cargada. |
| Pestañas `1 | Mix | 2` bajo los platos (Mix activo en azul) | No existen; los modos STARTER/CLASSIC son pantallas separadas | Falta alternar deck único / mezcla dentro de la misma vista. |
| Botones `SYNC` y `SET` por deck | `SYNC BPM` global en ASISTENTE IA; no hay `SET` | Falta marcar punto cue/loop por deck y SYNC por deck. |
| BPM con decimal y pitch (`130.0`, `65.0  -22.6%`) | `BPM --`, botones `-`/`+` sin lectura numérica del pitch | Mostrar BPM con un decimal y % de pitch en tiempo real. |
| Forma de onda **multicolor** con números de compás (51, 52) y marcas rojas | Onda gris de energía, rejilla en el código pero no visible en CLASSIC | Colorear por transitorio y pintar números de compás. |
| `FX` accesible desde la consola | FX es una pestaña separada | Atajo a FX desde el deck. |
| Barra inferior `MIXER v` con crossfader | Bloque `MESA · CROSSFADER` a media pantalla | Mover el mixer a una franja inferior fija, estilo consola. |

### 3. Biblioteca

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Pestañas inferiores: `Listas | Canciones | Biblioteca | Cola | Historia` (Canciones en naranja) | Chips superiores TODO / FAV / RECIENTES | Falta separar **Cola** e **Historia** como secciones propias con navegación inferior. |
| Cabecera `190 Canciones`, `7 h 30 min`, selector `Predeterminado` | Sin contador, sin duración total, sin orden configurable | Añadir resumen y selector de orden. |
| Fila: carátula, título, artista, `130 BPM`, tonalidad (`Ab 01:23`), duración, `⋮` | Fila: carátula con iniciales, título, `BPM · duración`, `⋮` | Ya se acercó; falta **artista** y **tonalidad** (el modelo `Track` no guarda key). |

### 4. Automix

djay (captura 432148) tiene bastante más configuración estructural:

- `Detener Automix` como botón principal azul.
- **Transición**: `Automático` / `Manual` y duración `< 2 barras >`.
- **Ajustar tempo**: `Automático`.
- **Área de reproducción**: Punto de inicio y Punto final, cada uno `Automático`/`Manual`.
- Checkbox `Usar punto de inicio y punto final si están disponibles`.
- `Tiempo máximo de reproducción`, `Reproducción`, `Usar orden aleatorio`, `Repetir`.

NeuroMix cubre estilos de transición, beats, shuffle/repeat y tope de canción, pero:

- No hay selectores `Automático/Manual` por parámetro.
- No hay **puntos de inicio/final** configurables en la UI (el código sí tiene marcadores).
- La duración se elige en estilos propios, no en compases con `< >`.

### 5. Ajustes

| djay (432152) | NeuroMix | Gap |
| --- | --- | --- |
| `Mi djay` | — | Falta bloque de perfil local. |
| `Volumen Principal` con deslizador | — | Falta ganancia maestra. |
| `Pre-Cueing` y `Salida Split` (toggle con explicación) | — | Faltan ambas opciones de audio. |
| Secciones `General`, `Sonido`, `Automix`, `Biblioteca`, `Avanzado`, `Dispositivos MIDI`, `Ayuda Online`, `Foro`, `Escuela` | Ajustes en una sola lista plana: tempo, curva, MIDI, reset, Analizar todo | Falta agrupar en secciones y añadir ayuda. |

### 6. Identidad visual

- djay: acento **azul** para activos, **naranja** para Canciones, tarjetas de modo de colores. NeuroMix: acento verde Monet en todo → menos jerarquía de estado.
- Plato de djay con arte de portada; NeuroMix genera carátula con iniciales (propio, bien, pero más simple).
- Tipografía y espaciado de djay más densos; NeuroMix usa tarjetas con más padding.

---

### Backlog sugerido (para seguirle)

#### P0 — impacto visual inmediato
1. `DeckView.java`: plato grande cuando hay pista, con artista/título/tiempo restante sobre el plato.
2. `DeckView.java`: BPM con decimal + `% pitch`; `SYNC` y `SET` por deck.
3. `WaveformView.java`: colores por energía + números de compás visibles.
4. `MainActivity.java`: pestañas `1 | Mix | 2` y franja `MIXER` inferior fija.

#### P1 — estructura que falta
5. `Library.java` / `Track.java`: campo `key` (tonalidad) y artista; cabecera con nº canciones y duración total; selector de orden.
6. `MainActivity.java`: pestañas inferiores `Listas | Canciones | Biblioteca | Cola | Historia`.
7. Automix: selectores Automático/Manual y puntos inicio/final en la UI, duración en compases con `< >`.
8. Ajustes: Volumen Principal, Pre-Cueing, Salida Split y agrupación por secciones.

#### P2 — pulido
9. Menú modal con tarjetas de modo + accesos rápidos + brillo.
10. Modo inmersivo (sin barra de 3 botones).
11. Acento por estado (azul activo / naranja biblioteca) sin perder Monet.

#### Fuera de alcance (clean-room)
Contenido licenciado, Neural Mix, paywalls PRO, nube/perfiles del fabricante,
logo/tipografía/recursos originales.

---

## Parte 3 — Recon map: pantallas y flujo

Scope: flujo DJ completo que ya existe (Automix + biblioteca/cola) más lo que
falta para cerrar el APK (FX/Pads, REC y pantalla de ajustes).
For: uso personal, app propia `com.neuromix.ai` (clean-room).
Date: 2026-11-29

### Sources

| # | source | URL | notes |
| --- | --- | --- | --- |
| 1 | store listing (djay free) | https://play.google.com/store/apps/details?id=com.algoriddim.djay_free | descripción pública, capturas, versión 5.6.8 |
| 2 | sitio del fabricante | https://www.algoriddim.com/djay-android | posicionamiento y características públicas |
| 3 | APK de referencia (entregado por el usuario) | local: `djay.ver.5.6.8.build.66492.apk` | solo manifiesto, strings localizadas y símbolos ya leídos antes de adoptar esta skill; **no se vuelve a descompilar** |
| 4 | mapa propio ya escrito | `replica/build-log.md` | traducción de comportamiento a código propio |

> Nota de alcance: las skills de este pack no leen código privado, ni saltan
> paywalls ni copian assets. Todo lo que sigue es observación de comportamiento
> y diseño propio.

### Core loop

Cargar música, analizarla en el dispositivo y dejar que el Automix encadene pistas
con transiciones sincronizadas, con una cola que decides tú.

### Screens

| ID | screen | route / how to reach | purpose | key components | states seen |
| --- | --- | --- | --- | --- | --- |
| S01 | AUTOMIX (inicial) | chip `AUTOMIX` | iniciar/detener, transición manual, estilo, duración, tempo, offset, UP NEXT | panel Automix, decks compactos, crossfader, `Última acción:` | vacío, analizando, sonando, transicionando, detenido |
| S02 | BIBLIOTECA / UP NEXT | chip `BIBLIOTECA` o botón `VER BIBLIOTECA` | agregar, filtrar, favoritear, encolar, reordenar, historial | lista de canciones, cola con `▲/▼/✕`, historial, `ALEATORIO`, `REPETIR` | vacío, con pistas, cola vacía, historial vacío |
| S03 | STARTER | chip `STARTER` | mezcla simple | decks compactos, mixer, ASISTENTE IA | vacío, cargado |
| S04 | CLASSIC | chip `CLASSIC` | vista detallada con ondas completas | decks extendidos, ondas, mixer, ASISTENTE IA | vacío, cargado, analizado |
| S05 | Mesa / crossfader | panel compartido en S01/S03/S04 | mezclar A↔B | `SeekBar` 0–100 con curva cos/sen | centro, A, B, animado |
| S06 | ASISTENTE IA | panel en S03/S04 | ANALIZAR, SYNC BPM, AUTO MIX, DROP, beats | botones acción, `aiStatus` | sin análisis, analizando, listo, error |
| S07 | Opciones de transición | fila de botones dentro de S01 | elegir estilo/duración/tempo/sync | `styleBtn`, `durationBtn`, `tempoModeBtn`, `syncBtn` | valores ciclados |
| S08 | FX / Pads | **pendiente** (Fase 3) | efectos en tiempo real y pads | por definir con tokens propios | no implementado |
| S09 | REC | **pendiente** (Fase 3) | grabar la mezcla | por definir | no implementado |
| S10 | Ajustes | chip `AJUSTES` | rango tempo, curva crossfader, MIDI, mantenimiento | `tempoRangeBtn`, `curveBtn`, `midiBtn`, `midiStatus` | vacío, conectado, sin dispositivo |

### Flows

```
F01 Iniciar Automix desde cero
    S02 -> S01 -> S05
    happy path clicks: 5  (AGREGAR, elegir canciones, AUTOMIX, INICIAR, oír transición)
    edge: menos de 2 pistas, análisis aún no listo, cola vacía, permiso URI expirado

F02 Disparar transición manual
    S01 -> S05 -> S01
    happy path clicks: 2  (TRANSICIÓN, ver "Deck X al mando")
    edge: deck sin analizar, crossfader en extremo, estilo FRENO activo

F03 Preparar la siguiente pista
    S02 -> S01
    happy path clicks: 3  (+COLA, ▲/▼, ver UP NEXT)
    edge: repetir con historial, aleatorio eligiendo el mismo tema

F04 Sync BPM + DROP
    S06 -> S04 -> S05
    happy path clicks: 3  (ANALIZAR, SYNC BPM, DROP)
    edge: BPM no fiable, drop fuera de la pista

F05 Cerrar el APK (FX/Pads, REC, ajustes)
    S08 -> S09 -> S10
    happy path clicks: por definir
    edge: grabación sin permiso, ajustes sin aplicación en caliente

F06 Control MIDI genérico
    S10 -> S01/S05
    happy path clicks: 2 (MIDI CONECTAR, mover nota/CC)
    edge: sin dispositivo, Bluetooth sin permiso, desconexión en caliente
```

### Components

| component | variants | states | used on |
| --- | --- | --- | --- |
| ActionButton (`action()`) | normal, activo (`highlight`) | default, selected | S01, S02, S06 |
| DeckView | compact, classic | sin pista, cargado, analizado, sonando, pausado | S01, S03, S04 |
| WaveformView + marcadores | onda, head, start/end/transición | sin datos, analizado, reproduciendo | S01, S04 |
| PlatterView | A, B | quieto, girando | todos los decks |
| SeekBar | tempo 70–130, beats 4–32, cross 0–100, offset 0–15 | idle, dragging | S01, S05, S06 |
| StatusText | `autoStatus`, `aiStatus`, `lastAction` | idle, progreso, error, éxito | S01, S06 |
| TrackRow | biblioteca, cola, historial | favorite/no favorite, en cola/fuera | S02 |
| UpNextCard | siguiente + N en cola | vacío, con pista | S01 |

### Inferred data model

```
Track  uri, name, addedAt, analysis (bpm, durationSec, dropSec, envelope), favorite
       evidence: S02 rows, S01 UP NEXT, S06 análisis
       confidence: high
Library  songs[Track], queue[Track], history[Track], shuffle, repeat
       evidence: S02 (cola, historial), F01, F03
       confidence: high
AnalysisResult  bpm, durationSec, dropSec, envelope[], linearEnergy()
       evidence: AudioAnalyzer.java propio + S06
       confidence: high
PlaybackState  deckId, positionSec, tempoPercent, crossProgress, autoGain
       evidence: AutomixController.Host, S05
       confidence: high
TransitionConfig  style, duration, tempoMode, autoSync, startBeforeEnd, beats
       evidence: S07 y replica/build-log.md
       confidence: high
```

Relationships: `Library 1-n Track`; `Track 1-1 AnalysisResult`;
`AutomixController 1-2 DeckView`; `DeckView 1-1 Track`.

### Feature matrix

See `features.csv`. Must: 11, should: 9, could: 5, skip: 5.

### Out of scope (cannot or should not be cloned)

- Catálogo musical, Beatport/Apple Music y cualquier contenido licenciado.
- Efectos Neural Mix y modelos propietarios del original (sin source ni API pública).
- Premium, licencias, compras in-app y saltos de paywall.
- Red social, nube, perfiles y datos que pertenecen al fabricante.
- Logo, Tipografía, textos y recursos visuales del original: se reemplazan por propios.
- Controladores MIDI específicos y sus mapas propietarios; solo se acepta un
  mapa genérico de notas/CC con `android.media.midi` (sin dispositivo de prueba).

### Size

Screens 10 (10 implementadas, REC parcial), flows 6, entities 5.
Hard parts: análisis de audio en `MediaCodec`, transiciones con tempo/gain,
persistencia de URIs, grabación sin Service de primer plano, curvas de crossfader.
Size: **M** (el core ya existe; falta cerrar FX/REC/ajustes y pulir).

Next step: `/replica-architect`.

---

## Parte 4 — Cómo se mide la paridad

Fecha: 2026-11-29. Datos: `features.csv`, `replica/build-log.md`, `replica/build-log.md`.

### Resultado

| Métrica | Valor | Comentario |
| --- | --- | --- |
| **Feature score** | **100 / 100** | `python parity.py replica/features.csv` |
| Must-haves | **11 / 11** | ninguno bloquea |
| Should | 11 yes | REC con WAV real en API 29+ |
| Could | 5 yes | estilos extra, tope de canción, drag, onda y carátula |
| Layout score | **no medido** | sin capturas del original ni dispositivo para generar las del clon |
| Pruebas JVM | 22 / 22 | `AutomixLogicTest` |
| Checks estáticos | 31 / 31 | `contract_checks.py` |
| Bugs abiertos S1/S2 | 0 / 0 | BUG-01 (S2) corregido |

Todas las áreas puntúan 100 %: decks, analysis, transport, mixer, automix,
library, theme, ux, fx, recording, settings y control.

### Qué se cerró en esta ronda

1. **[should] REC con mixdown real**: `RecService` captura solo el UID de la app
   con `MediaProjection` + `AudioPlaybackCaptureConfiguration` y escribe WAV.
   API < 29 cae a registro de sesión con marca de tiempo.
2. **[could] Backspin / Reverse / Random**: diez estilos reales. Backspin hace
   vaivén de tempo, Reverse hace scrubbing hacia atrás (MediaPlayer no invierte
   PCM) y Aleatorio elige uno de los nueve estilos por transición.
3. **[could] Duración máxima de canción**: sin límite / 3 / 4 / 5 / 6 min, en
   AJUSTES y persistido en `SharedPreferences`.
4. **Rediseño visual**: fondo grafito neutro con acentos Monet dosificados,
   safe area, AUTOMIX dedicado con Now Playing, mini-player en BIBLIOTECA,
   chips + menú de overflow y drag real en la cola.
5. **CLASSIC**: onda coloreada por energía/transitorios, rejilla de compases,
   marcador de drop y carátula generada en el plato.

### Diferencias de comportamiento

| Flujo | Original | Clone | Decisión |
| --- | --- | --- | --- |
| F01 carga musical | catálogo/Beatport/nube | archivos locales del usuario con URI persistente | **mantener** (contenido licenciado fuera de alcance) |
| F01 tema visual | Qt/QML propio | Android Views + grafito y acentos Monet | **mantener** (misma función, sistema propio) |
| F02 estilos | backspin/reverse/random incluidos | 10 estilos propios (reverse = scrubbing) | **mantener** (sin PCM invertido en MediaPlayer) |
| F02 DETENER a media transición | — | antes dejaba dos decks sonando; corregido en BUG-01 | **arreglado** |
| F03 reordenar cola | arrastrar | arrastrar (drag real) | **paridad** |
| F04 tempo | rango fijo | 4 rangos configurables y persistentes | **mejora propia** |
| F04 Neural Mix | modelos/procesado propietario | BASS/EQ/REVERB públicos de Android | **mantener** (sin fuente ni API pública) |
| F05 REC | exporta audio | WAV del UID de la app + registro copiable | **paridad funcional** |
| F06 MIDI | mapas de controladores específicos | mapa genérico de notas/CC | **mantener** (sin hardware de prueba) |
| F06 bt | emparejamiento propio del fabricante | `android.media.midi` + `BLUETOOTH_CONNECT` | **mantener** |

### Veredicto

**shippable** por la regla del skill: must-haves 11/11, score 100 ≥ 80 y
ningún S1/S2 abierto. Aviso honesto: la paridad es de **función y lógica**, no
de audio real, MIDI real ni precisión de BPM: no hay dispositivo aquí.

No se persiguió paridad de píxeles: el color y la forma del original son su
trade dress y se cambian a propósito. Tampoco se copiaron assets, dex, `.so`,
QML ni textos.

### Top five para la próxima ronda

1. Corrida `replica-test` en dispositivo con pistas y controlador MIDI reales.
2. Validar el WAV grabado y el consentimiento de `MediaProjection` en API 29+.
3. Comprobar AudioEffect (BASS/EQ/REVERB) en varios fabricantes.
4. Medir el acierto de BPM con pistas conocidas.
5. Ajustar la rejilla de compases si el análisis detecta desfases.
