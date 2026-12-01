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

