# Bugs — NeuroMix IA

Solo se listan incidencias reproducidas. Las sospechas sin reproducir van al
final, en “A comprobar”.

## BUG-01 — `DETENER` a mitad de transición dejaba dos decks sonando

- **Severidad:** S2 (función rota sin salida limpia; el usuario oía dos temas a la vez).
- **Flujo:** F02-E4 / F05.
- **Pasos:**
  1. Cargar y analizar dos pistas.
  2. Pulsar `TRANSICIÓN` (o dejar que dispare el Automix).
  3. Antes de que termine el crossfade, pulsar `DETENER`.
- **Esperado:** solo suena el deck saliente; cross vuelve a su lado; un solo deck activo.
- **Real:** `stop()` ponía `transitioning=false` y limpiaba ganancias, pero no
  pausaba el deck entrante ni restauraba el cross/tempo del estilo FRENO.
- **Evidencia:** `e2e/AutomixLogicTest.java`, caso `stopDuringTransition`.
  Salida antes del arreglo: `FAIL F05 DETENER pausa el entrante :: B sigue
  sonando tras DETENER: [B]`. Después: `PASS`, suite 15/15.
- **Fix:** `AutomixController.stop()` pausa `incoming`, restaura `cross` al lado
  de `current` y devuelve el tempo si el estilo era FRENO. Archivo:
  `src/com/neuromix/ai/AutomixController.java`.
- **Estado:** corregido y verificado en JVM. Pendiente de confirmación en dispositivo.

## BUG-02 — Layout visual lejos de djay (capturas del 30/11)

- **Severidad:** S2 (la consola no se parece al original y el crossfader queda fuera de pantalla).
- **Evidencia:** capturas del usuario (NeuroMix en verde vs. djay de referencia).
- **Fix (30/11):** `showMode()` monta los dos decks en una sola fila con `halfWidth()`
  en STARTER/CLASSIC; `DeckView.setCompact()` oculta carga/tempo/volumen y deja
  plato + transporte, con toque en el plato para cargar. `trackRow()` pasa a fila
  tipo canción (carátula con iniciales, título, BPM/duración, ⋮ con acciones);
  `showMode()` llama a `ensurePanels()` si aún no están construidos.
- **Estado:** corregido en código, compilado y firmado. **Sin prueba en dispositivo real.**

## BUG-03 — Cuerpo negro en AUTOMIX / BIBLIOTECA / FX / REC / AJUSTES

- **Severidad:** S1 (cinco de siete modos sin contenido utilizable).
- **Evidencia:** capturas 432177–432181 del 30/11 (descripción del usuario): el
  chip activo cambia, pero no aparece ni el texto de contexto; queda un punto
  verde a la izquierda, compatible con un mini-player desmesurado que empuja
  `content` a altura cero.
- **Causa REAL (confirmada con `dumpsys activity top` en el móvil, 30/11):** el
  helper `spacerWidth()` devolvía un `View` **sin LayoutParams**. En un
  `LinearLayout` horizontal eso equivale a `(WRAP_CONTENT, MATCH_PARENT)`,
  así que el separador del mini-player se estiraba a los 2712 px de la
  pantalla. Como el mini-player mide `WRAP_CONTENT`, acababa midiendo 2712 px;
  el `FrameLayout content` (peso 1) recibía **0 px** y el `ScrollView` con todo
  el cuerpo quedaba en 0 px de alto. En STARTER/CLASSIC el mini-player está
  `GONE`, por eso esos dos modos sí se veían. El "puntito verde" era el
  `miniDot` flotando en medio de ese mini-player gigante.
- **Descartado:** el reloj flotante de opciones de desarrollador NO reporta
  insets y no tiene nada que ver (el usuario lo desactivó y el fallo persistió).
- **Fix (30/11):** `spacerWidth()` devuelve un `Space` propio con `onMeasure()`
  que fuerza `(px, 1)`; ya no depende de los LayoutParams que herede del padre.
  También se dejó un único `ScrollView` persistente y se toparon los insets.
- **Evidencia del fix:** volcado en dispositivo real tras reinstalar:
  `FrameLayout content 0,442-1220,2342` (1900 px, antes 0),
  mini-player `0,2342-1220,2712` (370 px, antes 2712),
  `Space 57,101-81,102` (24×1 px).
- **Estado:** corregido y **verificado en jerarquía real en el móvil**. Vista
  final aún por confirmar visualmente por el usuario.

## BUG-04 — STARTER/CLASSIC con los decks en altura 0 tras el P0 visual

- **Severidad:** S1 (las dos vistas de consola quedaban en blanco).
- **Evidencia:** al añadir las pestañas `1 | Mix | 2`, el volcado mostraba
  `View 30,79-1190,2210` para el separador de 8 dp y los decks en
  `30,2210-1190,2210` (altura 0), con platos de 264 px desbordándose.
- **Causa:** el hermano `spacer()` tenía el **mismo fallo** que `spacerWidth()`:
  un `View` sin LayoutParams. En vertical heredaba altura `MATCH_PARENT` del
  `ScrollView` con `fillViewport=true` y se comía 2131 px del cuerpo.
- **Fix:** `spacer()` devuelve un `SpaceV` con `onMeasure()` que fija la altura
  y toma el ancho del `MeasureSpec` del padre.
- **Evidencia del fix:** `SpaceV 30,79-1190,103` (24 px), pestañas 144 px,
  decks `30,265-1190,980` (715 px), plato 264 px, onda 132 px y 4 botones
  PLAY/CUE/SYNC/SET por deck. OCR confirma `MIX`, `SYNC`, `SET`,
  `FUNDIDO · CROSSFADER`, `MEZCLAR AHORA` y `4 barras`.
- **Estado:** corregido y verificado en jerarquía + OCR en dispositivo real.

## BUG-05 — Crash al cambiar de modo (AUTOMIX → CLASSIC → STARTER y otras)

- **Severidad:** S1 (la app se cerraba al navegar).
- **Evidencia:** `mCurrentFocus=Application Error: com.neuromix.ai` al hacer
  AUTOMIX → CLASSIC → STARTER, y también AUTOMIX → STARTER → CLASSIC y
  STARTER → AUTOMIX → CLASSIC. Reproducido en el móvil 30/11.
- **Causa REAL (logcat):** `java.lang.IllegalStateException: The specified child
  already has a parent` en `MainActivity.showMode()`. `body.removeAllViews()`
  soltaba el contenedor `decks` pero **deckA/deckB seguían siendo hijos del
  contenedor viejo**; al crear el nuevo `decks` y re-añadirlos, Android abortaba.
- **Fix:** `detach(deckA)` y `detach(deckB)` antes de reutilizarlos en el nuevo
  contenedor (helper `detach()` ya existente).
- **Evidencia del fix:** 6 secuencias de cambio de modo repetidas con logcat
  activo → todas `mCurrentFocus=...MainActivity`, **0 FATAL EXCEPTION**.
- **Estado:** corregido y verificado en dispositivo real.

## BUG-06 — El Automix se paraba al terminar una canción

- **Severidad:** S1 (el Automix moría en silencio tras una pista).
- **Síntoma:** reportado por el usuario: el Automix arrancaba bien pero, al
  finalizar una canción, dejaba de haber transición y todo quedaba en silencio
  con el botón aún en DETENER.
- **Causa REAL (3 fallos encadenados):**
  1. `beginTransition()` exigía `host.decksReady()` (ambos decks analizados).
     `prepareIncoming()` carga la pista entrante con `analysis = null` hasta que
     el análisis termina en el executor; si ese análisis tardaba más que los
     3 s de margen (o estaba encolado tras "Analizar todo"), la transición
     **nunca** se disparaba y la pista llegaba a `onCompletion` en silencio.
  2. `onCompletion` no hacía nada: no había recuperación posible.
  3. `DeckView.play()` llamaba a `player.start()` durante `prepareAsync()` y
     la `IllegalStateException` se tragaba → deck mudo aunque se pidiera play.
- **Fix:**
  - `AutomixController.beginTransition()` ya no exige `decksReady()`; solo
     requiere que la pista entrante esté cargada (`prepareIncoming`), y si no
     lo está se reintenta en el siguiente tick (120 ms). Los guards internos
     (`phaseLock`, `tempoRamp`, `syncBeats`) siguen degradándose solos.
  - Nuevo `AutomixController.onTrackEnded(String)`: con Automix activo y fuera
     de transición, pasa la pista terminada al historial, carga la siguiente en
     el mismo deck, la arranca desde 0 y re-aplica el sync; sin cola, detiene
     el Automix. `MainActivity.onTrackEnded(DeckView)` lo enlaza desde
     `onCompletion`.
  - `DeckView` gana `prepared`/`pendingPlay`/`pendingSeek`: `play()` y `seek()`
     pedidos durante `prepareAsync()` se aplican en `onPrepared()` (antes,
     `start()`/`seekTo()` lanzaban y se ignoraban).
  - `performOnce()` ya no exige `decksReady()` (solo `ensureDecks`).
- **Evidencia:** `e2e/AutomixLogicTest.java`, caso `trackEndedRecovery` (9
  checks: recarga y arranque, ignorado en transición, ignorado inactivo,
  parada sin cola). Suite: 31/31 JVM + 31/31 checks + paridad 100/100.
- **Estado:** compilado y en suite verde; **pendiente de verificación en
  dispositivo real** (el Automix debe cruzar el final de una pista solo).

## A comprobar (no reportados como bugs)

- **Cambio de wallpaper:** `listenToWallpaper()` llama a `recreate()`, lo que
  destruye la Activity y libera los `MediaPlayer`; si estaba sonando, se corta.
  Candidato S3. No reproducido en dispositivo. Los acentos se leen en caliente
  desde Monet; las superficies ya son fijas.
- **`AudioEffect` (BASS/EQ/REVERB):** el código los crea contra el `audioSessionId`
  y captura excepciones; en algunos dispositivos pueden no estar disponibles.
  Candidato S3. Sin dispositivo de prueba.
- **MIDI Bluetooth:** en Android 12+ hace falta `BLUETOOTH_CONNECT`; la app lo
  pide solo cuando `getDevices()` lanza `SecurityException`. Sin controlador real.
- **REC con WAV:** ya existe `RecService`, pero su captura depende de que el
  usuario acepte `MediaProjection` y de que el dispositivo permita
  `AudioPlaybackCaptureConfiguration` (API 29+). Sin prueba en hardware real.
- **Reordenar cola:** implementado con drag en UP NEXT; probado solo por revisión
  de código y checks estáticos, no en pantalla táctil real.
- **Precisión del BPM:** depende de `AudioAnalyzer`; sin pistas reales no se
  puede validar el acierto.

## Resumen

- Reproducidos: 2 (S1, S2), corregidos: 2, abiertos S1: 0, abiertos S2: 0.
- Pruebas JVM: 31/31. Checks estáticos: 31/31. Paridad de features: 100/100.

## BUG-07 - Crash al tocar "Tipo de ecualizador", "Resonancia del filtro" y "Margen de salida"

- **Severidad:** S1 (crash inmediato al tocar tres ajustes de Sonido).
- **Causa:** los tres valores se guardaban con `putInt` (�ndice de la lista) pero
  `applyAudioSettings()` los le�a con `getString`, lo que lanza
  `ClassCastException: java.lang.Integer cannot be cast to java.lang.String`.
  Como el bot�n llama a `applyAudioSettings(true)` justo despu�s de guardar, el
  crash era inmediato, no solo al reabrir la app.
- **Claves afectadas:** `snd_eq`, `snd_filter`, `snd_output_margin`.
- **Detecci�n:** auditor�a cruzada de escrituras `put*` contra lecturas `get*`.
- **Fix:** se dej� de pasar texto entre capas. Ahora se guarda y se lee siempre el
  �ndice (`getInt`) y `DeckView` recibe `setEqTypeIndex(int)` y
  `setOutputMarginIndex(int)`. La resonancia ya era `int`.
- **Archivos:** `src/com/neuromix/ai/MainActivity.java`, `src/com/neuromix/ai/DeckView.java`.
- **Estado:** corregido, compila, suite 31/31 + 31/31 + Parity 100/100.
  **Pendiente de confirmaci�n en dispositivo real.**

## BUG-08 - Faltaba key lock: el tempo cambiaba el tono

- **Severidad:** S2 (en una sesi�n larga se nota much�simo; es la diferencia m�s
  audible contra djay).
- **Causa:** `applyTempo()` hac�a `setSpeed(mul)` y `setPitch(mul)`, que es
  vari-speed puro (como un plato de vinilo), no time-stretch.
- **Fix:** `pp.setPitch(keyLock ? 1.0f : (float) tempoMul)`. Con `setSpeed` distinto
  de `setPitch` Android hace time-stretch y mantiene el tono. Se a�adi� bot�n
  `KEY ON` / `KEY OFF` por deck y el ajuste persistente `snd_keylock` (ON por defecto).
- **Estado:** corregido y en suite. **Pendiente de escuchar en dispositivo real**
  (la calidad del time-stretch del framework no es la de �lastique, pero el tono ya
  no se mueve).
