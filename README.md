# NeuroMix IA — Dual Deck + Automix

Mezclador DJ con análisis **on-device**, sin servidores. Interfaz inspirada en djay,
con fondos **grafito neutros** y acentos **Material You (Monet)** tomados del
wallpaper solo para estados activos, ondas y platos.

## Stack

Java puro + Android Views programáticas (sin Kotlin, sin Compose, sin XML de layouts —
solo `strings.xml`). Package `com.neuromix.ai`, `minSdk 24`, `targetSdk 35`.
Compilación manual con JDK 21 + build-tools 36 mediante `build.ps1` (sin Gradle).

## Arquitectura (fases 1 a 6)

```
src/com/neuromix/ai/
├─ MainActivity.java        Orquestador: STARTER / CLASSIC / AUTOMIX / BIBLIOTECA,
│                           paneles, hosts, intents y registro de acciones
├─ Palette.java             Grafito fijo + acentos Monet (API 31+) / fallback
├─ DeckView.java            Deck: plato, onda, PLAY/CUE, tempo ±1 %, ganancia y autoGain
├─ PlatterView.java         Vinilo con arco de progreso y carátula generada
├─ WaveformView.java        Onda por energía + rejilla de compases + marcas start/end
├─ AutomixController.java   Cerebro del Automix (10 estilos, duración, tope, sync)
├─ RecService.java          ForegroundService: captura del UID de la app -> WAV
├─ Library.java             Biblioteca, cola Up Next, historial y persistencia
├─ MidiControl.java         Puente android.media.midi (USB/Bluetooth)
├─ Track.java               Pista local (URI + nombre + análisis cacheado)
└─ AudioAnalyzer.java       Motor de análisis intacto (MediaCodec -> PCM)

replica/ROADMAP.md          Estado y plan (única fuente de verdad)
replica/build-log.md        Historia y anexos: bugs, arquitectura, pruebas y Automix
replica/djay-referencia.md  djay de referencia: comparativa, gap y paridad
.opencode/skills/           Skills del pack Replica instaladas solo en este proyecto
```

### Modos

- **STARTER** — vista simple: **los dos decks lado a lado** (plato, nombre, PLAY/CUE;
  toca el plato para cargar) con mixer + ASISTENTE IA debajo. El crossfader siempre cabe.
- **CLASSIC** — igual, pero con la forma de onda completa, tempo y volumen por deck.
- **AUTOMIX** (modo inicial) — modo dedicado: **Now Playing** con onda y rejilla,
  `INICIAR/DETENER`, `TRANSICIÓN`, `DROP`, estilo, duración, tope de canción,
  tempo, sync, aleatorio, offset, beats y **Up Next**. Los decks se abren con
  `ABRIR DECKS`; no se apilan dos consolas debajo de la cola.
- **FX** — BASS / EQ / REVERB por deck (AudioEffect públicos de Android) y 4 pads
  guardables por deck (toque = guardar/saltar, mantener = borrar).
- **REC** — en Android 10+ guarda un **WAV de la mezcla** con permiso de captura
  (`MediaProjection`, solo el UID de la app) además del registro con marca de
  tiempo y copia al portapapeles. En versiones anteriores cae a solo registro.
- **AJUSTES** — rango de tempo, curva del crossfader (energía / lineal / corte),
  MIDI, reset de ganancias, análisis y limpieza. Se guardan curva, rango, tope de
  canción y shuffle/repeat en `SharedPreferences`.
- **BIBLIOTECA** — filtros en chips (Todo / Favoritos / Recientes), menú `⋮` global
  para analizar, aleatorio, repetir y limpiar. Canciones en **filas estilo djay**:
  carátula generada con iniciales, título, `BPM · duración` y `⋮` propio por pista
  (cargar en A/B, cola, favorito). Tocar una fila la carga en A; arrastrar en la cola
  reordena. Mini-reproductor fijo abajo.

### Automix (comportamiento replicado del original)

`AutomixController` usa los datos de `AudioAnalyzer` y reproduce el flujo mapeado
en `replica/build-log.md` (anexo D):

- Disparo automático **N segundos antes del final** (0–15 s, configurable).
- Puntos **start/end** dibujados sobre la onda (start ≈ 2 %, end = duración − offset).
- **Auto-Sync BPM** con rango de tempo configurable
  (`OFF / SYNC / SYNC+FUSIÓN / AUTO`).
- Compensación de ganancia por energía (`energía_activa / energía_entrante`).
- Duración **automática** (`60000 / BPM * beats`) o manual (segundos / compases).
- **Tope de canción** configurable: sin límite, 3, 4, 5 o 6 minutos; dispara la
  transición antes de que acabe el archivo. Se persiste en `neuromix_settings`.
- Estilos propios: **FUNDIDO, EQ, FILTRO, ECO, DISUELVE, CRESCENDO, FRENO,
  BACKSPIN, REVERSE, ALEATORIO**. `BACKSPIN` hace un vaivén de tempo; `REVERSE`
  hace scrubbing hacia atrás del deck saliente (MediaPlayer no invierte PCM) y
  `ALEATORIO` elige uno de los nueve estilos reales por transición.
- `ALEATORIO` también elige el deck inicial al azar; `repeat` encadena transiciones.
- El estado se resume en una badge de una línea; el registro completo vive en REC.

La UI se conecta mediante las interfaces `DeckView.Host` y `AutomixController.Host`.
**No se reescribió ningún motor de audio ni se copió código/recursos del APK analizado.**

### Fase 2 — biblioteca + cola (Up Next)

Replica la estructura del original sin copiarla: la vista **BIBLIOTECA** alimenta
una cola y un historial, y el Automix ya no alterna solo A↔B:

1. `INICIAR` toma dos pistas de la cola si los decks están vacíos.
2. Cerca del final, `prepareIncoming()` carga la siguiente de la cola evitando
   repetir la pista que suena en el otro deck.
3. Al terminar cada transición, `markPlayed()` mueve la pista saliente al
   historial y el deck libre se recarga desde la cola.
4. `ALEATORIO` y `REPETIR` son compartidos entre biblioteca y Automix.
5. La biblioteca persiste en `SharedPreferences` (URIs + favoritos + orden de cola),
   con permisos URI persistentes para que sobreviva al reinicio.

La tarjeta compacta **UP NEXT** dentro de AUTOMIX muestra la siguiente pista
mientras mezclas, sin salir de la vista principal.

### Fase 4 — rango de tempo y MIDI

- **Tempo:** el botón `TEMPO:` cicla `70–130`, `80–120`, `90–110` y `60–140 %`.
  El SeekBar de cada deck se re-mapea en caliente (`setMin` no existe en minSdk 24),
  se conserva el porcentaje que sonaba y el límite se aplica también al SYNC y al
  auto-sync del Automix (`AutomixController.setTempoRange`).
- **MIDI:** `MidiControl` usa `android.media.midi` (API 23+) sin drivers ni JNI.
  Detecta controladores USB/Bluetooth, abre el primer puerto de salida y traduce:
  notas 36–43 → pads A/B, 44/45 → PLAY, 46 → SYNC, 47 → DROP, 48 → AUTOMIX,
  49/50 → CUE; CC1 → crossfader, CC7/8 → volumen, CC74/75 → tempo, CC80 → beats.
  Si no hay dispositivo, la app sigue funcionando con la pantalla táctil.
  En Android 12+ el botón puede pedir `BLUETOOTH_CONNECT` para ver controladores BT.
- **Persistencia:** `neuromix_settings` guarda curva y rango; `neuromix_library`
  sigue guardando canciones, cola e historial.

### Material You

`Palette.of()` fija superficies `#121212`/`#1A1A1A` y lee solo los acentos
`system_accent1_400`, `system_accent3_400` y `system_accent1_300` de Monet (las tarjetas de modo usan los tonos 500/700).
Así un wallpaper verde oliva no tiñe toda la pantalla: el acento queda reservado
a decks activos, ondas, platos y botones encendidos. `buildTopBar()` aplica
`WindowInsets` (status bar, notch y barra de gestos) para que nada se encime.
En API < 31 se usa la paleta cyan/magenta/amarillo propia.

## Estructura de carpetas

```
NeuroMix/
├─ AndroidManifest.xml
├─ build.ps1                    Compilación reproducible (Windows)
├─ build.sh                     Lo mismo en Linux / macOS / WSL
├─ README.md                    Entrada del proyecto
├─ AGENTS.md                    Reglas para agentes
├─ replica/                     ROADMAP, build-log, djay-referencia y features.csv
├─ src/  res/  assets/
├─ e2e/                         Arnés JVM + checks estáticos (sin dispositivo)
├─ resources/res/               Recursos AndroidX de referencia
├─ build/                       Generado
├─ dist/                        APKs de release versionados (< 1 MB)
└─ neuromix-ia*.apk             APKs firmados (no versionados)
```

## Compilar

En Windows (PowerShell):

```powershell
.\build.ps1                                   # APK limpio (~0.3 MB)
.\build.ps1 -WithMotors -OutName neuromix-ia-motores   # mismo APK, nombre aparte
.\build.ps1 -Release                        # dex de release (sin depuracion)
```

En Linux, macOS o WSL, el mismo script en bash:

```bash
chmod +x build.sh e2e/run_all.sh
./build.sh                                              # neuromix-ia.apk
./build.sh --with-motors --out-name neuromix-ia-motores
./build.sh --release
```

Ambos necesitan **JDK 21** (`javac`, `jar`, `keytool`) y el **Android SDK** con
`build-tools` (36.0.0 o la más nueva) y `platforms/android-36`. El SDK se busca
en `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `%LOCALAPPDATA%\Android\Sdk`,
`~/Android/Sdk` y `~/Library/Android/sdk`. No hace falta Gradle ni Android
Studio: `aapt2`, `d8`, `zipalign` y `apksigner` se llaman directamente.

> `motors/` ya no existe: el clean-room eliminó las librerías de terceros.
> `-WithMotors` se conserva por compatibilidad con los scripts, avisa y compila
> el APK simple. No hay `.so` ni JNI en ninguna build.

## Pruebas

Sin dispositivo disponible se automatizó la lógica y los contratos:

```powershell
.\e2e\run_all.ps1        # Windows
```

```bash
./e2e/run_all.sh         # Linux / macOS (necesita python3)
```

- `e2e/AutomixLogicTest.java`: 43 casos JVM con un `Handler` fake (F01, F02,
  F04, F05).
- `e2e/contract_checks.py`: 33 checks de clean-room, contratos, REC, UI,
  manifiesto, firma, ZIP y contraste.
- Suites JVM: MidiBle 16, MixMath 38, PcmTrack 54, Resample 17, TimeStretch 31,
  FxChain 30, Sections 35, BeatGrid 46, HotCues 28 y LibraryFilter 38.
- Resultados y caos pendientes en `replica/build-log.md` (anexos A y C) y
  `replica/djay-referencia.md` (parte 4) — feature score **100 %**, 14/14
  must-haves.

## Flujo Replica (clean-room)

El pack de skills `replica-*` está instalado **solo en este proyecto** (`.opencode/skills/`).
El orden es `recon → architect → design → build → test → diff`. Sus salidas viven
en `replica/`. Todas las skills respetan la misma regla: reconstruir
**funciones y flujos**, nunca código, assets, logos ni licencias del original.

## Fase final cerrada (pendiente de dispositivo)

- REC real ya existe: `RecService` usa `ForegroundService` + `MediaProjection`
  y escribe WAV en `Android/data/com.neuromix.ai/files/Music/`.
- Backspin/Reverse/Aleatorio y tope de canción ya están en el panel AUTOMIX.
- **Sin prueba en hardware real**: MIDI, AudioEffect, precisión de BPM y la
  captura WAV dependen del dispositivo. Aquí solo se validaron compilación,
  firma, arnés JVM y checks estáticos.
