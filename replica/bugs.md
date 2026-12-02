# Bugs â NeuroMix IA

Solo se listan incidencias reproducidas. Las sospechas sin reproducir van al
final, en âA comprobarâ.

## BUG-01 â `DETENER` a mitad de transiciÃ³n dejaba dos decks sonando

- **Severidad:** S2 (funciÃ³n rota sin salida limpia; el usuario oÃ­a dos temas a la vez).
- **Flujo:** F02-E4 / F05.
- **Pasos:**
  1. Cargar y analizar dos pistas.
  2. Pulsar `TRANSICIÃN` (o dejar que dispare el Automix).
  3. Antes de que termine el crossfade, pulsar `DETENER`.
- **Esperado:** solo suena el deck saliente; cross vuelve a su lado; un solo deck activo.
- **Real:** `stop()` ponÃ­a `transitioning=false` y limpiaba ganancias, pero no
  pausaba el deck entrante ni restauraba el cross/tempo del estilo FRENO.
- **Evidencia:** `e2e/AutomixLogicTest.java`, caso `stopDuringTransition`.
  Salida antes del arreglo: `FAIL F05 DETENER pausa el entrante :: B sigue
  sonando tras DETENER: [B]`. DespuÃ©s: `PASS`, suite 15/15.
- **Fix:** `AutomixController.stop()` pausa `incoming`, restaura `cross` al lado
  de `current` y devuelve el tempo si el estilo era FRENO. Archivo:
  `src/com/neuromix/ai/AutomixController.java`.
- **Estado:** corregido y verificado en JVM. Pendiente de confirmaciÃ³n en dispositivo.

## BUG-02 â Layout visual lejos de djay (capturas del 30/11)

- **Severidad:** S2 (la consola no se parece al original y el crossfader queda fuera de pantalla).
- **Evidencia:** capturas del usuario (NeuroMix en verde vs. djay de referencia).
- **Fix (30/11):** `showMode()` monta los dos decks en una sola fila con `halfWidth()`
  en STARTER/CLASSIC; `DeckView.setCompact()` oculta carga/tempo/volumen y deja
  plato + transporte, con toque en el plato para cargar. `trackRow()` pasa a fila
  tipo canciÃ³n (carÃ¡tula con iniciales, tÃ­tulo, BPM/duraciÃ³n, â® con acciones);
  `showMode()` llama a `ensurePanels()` si aÃºn no estÃ¡n construidos.
- **Estado:** corregido en cÃ³digo, compilado y firmado. **Sin prueba en dispositivo real.**

## BUG-03 â Cuerpo negro en AUTOMIX / BIBLIOTECA / FX / REC / AJUSTES

- **Severidad:** S1 (cinco de siete modos sin contenido utilizable).
- **Evidencia:** capturas 432177â432181 del 30/11 (descripciÃ³n del usuario): el
  chip activo cambia, pero no aparece ni el texto de contexto; queda un punto
  verde a la izquierda, compatible con un mini-player desmesurado que empuja
  `content` a altura cero.
- **Causa REAL (confirmada con `dumpsys activity top` en el mÃ³vil, 30/11):** el
  helper `spacerWidth()` devolvÃ­a un `View` **sin LayoutParams**. En un
  `LinearLayout` horizontal eso equivale a `(WRAP_CONTENT, MATCH_PARENT)`,
  asÃ­ que el separador del mini-player se estiraba a los 2712 px de la
  pantalla. Como el mini-player mide `WRAP_CONTENT`, acababa midiendo 2712 px;
  el `FrameLayout content` (peso 1) recibÃ­a **0 px** y el `ScrollView` con todo
  el cuerpo quedaba en 0 px de alto. En STARTER/CLASSIC el mini-player estÃ¡
  `GONE`, por eso esos dos modos sÃ­ se veÃ­an. El "puntito verde" era el
  `miniDot` flotando en medio de ese mini-player gigante.
- **Descartado:** el reloj flotante de opciones de desarrollador NO reporta
  insets y no tiene nada que ver (el usuario lo desactivÃ³ y el fallo persistiÃ³).
- **Fix (30/11):** `spacerWidth()` devuelve un `Space` propio con `onMeasure()`
  que fuerza `(px, 1)`; ya no depende de los LayoutParams que herede del padre.
  TambiÃ©n se dejÃ³ un Ãºnico `ScrollView` persistente y se toparon los insets.
- **Evidencia del fix:** volcado en dispositivo real tras reinstalar:
  `FrameLayout content 0,442-1220,2342` (1900 px, antes 0),
  mini-player `0,2342-1220,2712` (370 px, antes 2712),
  `Space 57,101-81,102` (24Ã1 px).
- **Estado:** corregido y **verificado en jerarquÃ­a real en el mÃ³vil**. Vista
  final aÃºn por confirmar visualmente por el usuario.

## BUG-04 â STARTER/CLASSIC con los decks en altura 0 tras el P0 visual

- **Severidad:** S1 (las dos vistas de consola quedaban en blanco).
- **Evidencia:** al aÃ±adir las pestaÃ±as `1 | Mix | 2`, el volcado mostraba
  `View 30,79-1190,2210` para el separador de 8 dp y los decks en
  `30,2210-1190,2210` (altura 0), con platos de 264 px desbordÃ¡ndose.
- **Causa:** el hermano `spacer()` tenÃ­a el **mismo fallo** que `spacerWidth()`:
  un `View` sin LayoutParams. En vertical heredaba altura `MATCH_PARENT` del
  `ScrollView` con `fillViewport=true` y se comÃ­a 2131 px del cuerpo.
- **Fix:** `spacer()` devuelve un `SpaceV` con `onMeasure()` que fija la altura
  y toma el ancho del `MeasureSpec` del padre.
- **Evidencia del fix:** `SpaceV 30,79-1190,103` (24 px), pestaÃ±as 144 px,
  decks `30,265-1190,980` (715 px), plato 264 px, onda 132 px y 4 botones
  PLAY/CUE/SYNC/SET por deck. OCR confirma `MIX`, `SYNC`, `SET`,
  `FUNDIDO Â· CROSSFADER`, `MEZCLAR AHORA` y `4 barras`.
- **Estado:** corregido y verificado en jerarquÃ­a + OCR en dispositivo real.

## BUG-05 â Crash al cambiar de modo (AUTOMIX â CLASSIC â STARTER y otras)

- **Severidad:** S1 (la app se cerraba al navegar).
- **Evidencia:** `mCurrentFocus=Application Error: com.neuromix.ai` al hacer
  AUTOMIX â CLASSIC â STARTER, y tambiÃ©n AUTOMIX â STARTER â CLASSIC y
  STARTER â AUTOMIX â CLASSIC. Reproducido en el mÃ³vil 30/11.
- **Causa REAL (logcat):** `java.lang.IllegalStateException: The specified child
  already has a parent` en `MainActivity.showMode()`. `body.removeAllViews()`
  soltaba el contenedor `decks` pero **deckA/deckB seguÃ­an siendo hijos del
  contenedor viejo**; al crear el nuevo `decks` y re-aÃ±adirlos, Android abortaba.
- **Fix:** `detach(deckA)` y `detach(deckB)` antes de reutilizarlos en el nuevo
  contenedor (helper `detach()` ya existente).
- **Evidencia del fix:** 6 secuencias de cambio de modo repetidas con logcat
  activo â todas `mCurrentFocus=...MainActivity`, **0 FATAL EXCEPTION**.
- **Estado:** corregido y verificado en dispositivo real.

## BUG-06 â El Automix se paraba al terminar una canciÃ³n

- **Severidad:** S1 (el Automix morÃ­a en silencio tras una pista).
- **SÃ­ntoma:** reportado por el usuario: el Automix arrancaba bien pero, al
  finalizar una canciÃ³n, dejaba de haber transiciÃ³n y todo quedaba en silencio
  con el botÃ³n aÃºn en DETENER.
- **Causa REAL (3 fallos encadenados):**
  1. `beginTransition()` exigÃ­a `host.decksReady()` (ambos decks analizados).
     `prepareIncoming()` carga la pista entrante con `analysis = null` hasta que
     el anÃ¡lisis termina en el executor; si ese anÃ¡lisis tardaba mÃ¡s que los
     3 s de margen (o estaba encolado tras "Analizar todo"), la transiciÃ³n
     **nunca** se disparaba y la pista llegaba a `onCompletion` en silencio.
  2. `onCompletion` no hacÃ­a nada: no habÃ­a recuperaciÃ³n posible.
  3. `DeckView.play()` llamaba a `player.start()` durante `prepareAsync()` y
     la `IllegalStateException` se tragaba â deck mudo aunque se pidiera play.
- **Fix:**
  - `AutomixController.beginTransition()` ya no exige `decksReady()`; solo
     requiere que la pista entrante estÃ© cargada (`prepareIncoming`), y si no
     lo estÃ¡ se reintenta en el siguiente tick (120 ms). Los guards internos
     (`phaseLock`, `tempoRamp`, `syncBeats`) siguen degradÃ¡ndose solos.
  - Nuevo `AutomixController.onTrackEnded(String)`: con Automix activo y fuera
     de transiciÃ³n, pasa la pista terminada al historial, carga la siguiente en
     el mismo deck, la arranca desde 0 y re-aplica el sync; sin cola, detiene
     el Automix. `MainActivity.onTrackEnded(DeckView)` lo enlaza desde
     `onCompletion`.
  - `DeckView` gana `prepared`/`pendingPlay`/`pendingSeek`: `play()` y `seek()`
     pedidos durante `prepareAsync()` se aplican en `onPrepared()` (antes,
     `start()`/`seekTo()` lanzaban y se ignoraban).
  - `performOnce()` ya no exige `decksReady()` (solo `ensureDecks`).
- **Evidencia:** `e2e/AutomixLogicTest.java`, caso `trackEndedRecovery` (9
  checks: recarga y arranque, ignorado en transiciÃ³n, ignorado inactivo,
  parada sin cola). Suite: 31/31 JVM + 31/31 checks + paridad 100/100.
- **Estado:** compilado y en suite verde; **pendiente de verificaciÃ³n en
  dispositivo real** (el Automix debe cruzar el final de una pista solo).

## A comprobar (no reportados como bugs)

- **Cambio de wallpaper:** `listenToWallpaper()` llama a `recreate()`, lo que
  destruye la Activity y libera los `MediaPlayer`; si estaba sonando, se corta.
  Candidato S3. No reproducido en dispositivo. Los acentos se leen en caliente
  desde Monet; las superficies ya son fijas.
- **`AudioEffect` (BASS/EQ/REVERB):** el cÃ³digo los crea contra el `audioSessionId`
  y captura excepciones; en algunos dispositivos pueden no estar disponibles.
  Candidato S3. Sin dispositivo de prueba.
- **MIDI Bluetooth:** en Android 12+ hace falta `BLUETOOTH_CONNECT`; la app lo
  pide solo cuando `getDevices()` lanza `SecurityException`. Sin controlador real.
- **REC con WAV:** ya existe `RecService`, pero su captura depende de que el
  usuario acepte `MediaProjection` y de que el dispositivo permita
  `AudioPlaybackCaptureConfiguration` (API 29+). Sin prueba en hardware real.
- **Reordenar cola:** implementado con drag en UP NEXT; probado solo por revisiÃ³n
  de cÃ³digo y checks estÃ¡ticos, no en pantalla tÃ¡ctil real.
- **PrecisiÃ³n del BPM:** depende de `AudioAnalyzer`; sin pistas reales no se
  puede validar el acierto.

## Resumen

- Reproducidos: 2 (S1, S2), corregidos: 2, abiertos S1: 0, abiertos S2: 0.
- Pruebas JVM: 31/31. Checks estÃ¡ticos: 31/31. Paridad de features: 100/100.

## BUG-07 - Crash al tocar "Tipo de ecualizador", "Resonancia del filtro" y "Margen de salida"

- **Severidad:** S1 (crash inmediato al tocar tres ajustes de Sonido).
- **Causa:** los tres valores se guardaban con `putInt` (índice de la lista) pero
  `applyAudioSettings()` los leía con `getString`, lo que lanza
  `ClassCastException: java.lang.Integer cannot be cast to java.lang.String`.
  Como el botón llama a `applyAudioSettings(true)` justo después de guardar, el
  crash era inmediato, no solo al reabrir la app.
- **Claves afectadas:** `snd_eq`, `snd_filter`, `snd_output_margin`.
- **Detección:** auditoría cruzada de escrituras `put*` contra lecturas `get*`.
- **Fix:** se dejó de pasar texto entre capas. Ahora se guarda y se lee siempre el
  índice (`getInt`) y `DeckView` recibe `setEqTypeIndex(int)` y
  `setOutputMarginIndex(int)`. La resonancia ya era `int`.
- **Archivos:** `src/com/neuromix/ai/MainActivity.java`, `src/com/neuromix/ai/DeckView.java`.
- **Estado:** corregido, compila, suite 31/31 + 31/31 + Parity 100/100.
  **Pendiente de confirmación en dispositivo real.**

## BUG-08 - Faltaba key lock: el tempo cambiaba el tono

- **Severidad:** S2 (en una sesión larga se nota muchísimo; es la diferencia más
  audible contra djay).
- **Causa:** `applyTempo()` hacía `setSpeed(mul)` y `setPitch(mul)`, que es
  vari-speed puro (como un plato de vinilo), no time-stretch.
- **Fix:** `pp.setPitch(keyLock ? 1.0f : (float) tempoMul)`. Con `setSpeed` distinto
  de `setPitch` Android hace time-stretch y mantiene el tono. Se añadió botón
  `KEY ON` / `KEY OFF` por deck y el ajuste persistente `snd_keylock` (ON por defecto).
- **Estado:** corregido y en suite. **Pendiente de escuchar en dispositivo real**
  (la calidad del time-stretch del framework no es la de élastique, pero el tono ya
  no se mueve).

## BUG-09 - `build.ps1 -WithMotors` reventaba si no existe `motors/`

- **Severidad:** S3 (solo afecta a la compilación; el APK nunca salió mal).
- **Causa:** al no encontrar `motors/qt`, el script ponía `$WithMotors = $false`
  pero seguía ejecutando `jar u0f $baseApk lib` fuera del `else`, así que fallaba con
  `lib : no existe tal archivo o directorio` y abortaba el build.
- **Fix:** el `jar u0f lib` y los dex extra quedaron dentro del bloque condicional;
  si falta `motors/` se avisa y se compila el APK simple.
- **Efecto secundario bueno:** el `neuromix-ia-motores.apk` de 184 MB que había en
  la carpeta (librerías de djay copiadas) se ha sobrescrito con el build limpio de
  0,18 MB. `contract_checks.py` ahora verifica que **ningún** APK lleve `.so`.
- **Estado:** corregido, suite verde.

---

## BUG-10 - El PCM decodificado sonaba a ruido blanco (big-endian vs little-endian)

- **Severidad:** S1 dentro del motor propio (audio inservible), S4 para la app
  porque el motor tiene respaldo y se puede apagar en Ajustes.
- **Dónde:** `PcmDecoder.writeStereo` escribía las muestras con
  `DataOutputStream.writeShort`, que va en **big-endian**. `PcmTrack` mapea el
  archivo y lo lee con `ByteOrder.nativeOrder()`, que en todas las ABI de Android
  es **little-endian**. Cada muestra salía con los bytes cambiados: 1 → 256,
  32767 → -256.
- **Cómo se encontró:** no por el oído, porque no hay móvil conectado, sino con
  `e2e\PcmTrackTest`: un PCM de prueba con muestras conocidas (0, 1, 2…) reveló
  el factor 256 exacto de un byte desplazado.
- **Fix:** escribir little-endian explícito byte a byte (y documentarlo en
  `PcmFormat`). El test comprueba ahora 32767 y -32768 exactos.
- **Lección:** el formato de la caché es nuestro, pero tiene que estar escrito en
  un solo sitio y con un test que lo lea de vuelta. Si no, el primer día que se
  cambie un lado, el otro sigue compilando.
- **Estado:** corregido, `PcmTrackTest` 45/45 en verde.

---

## BUG-11 - La pista arrancaba sola al cargarla (y se "terminaba" en cadena)

- **Severidad:** S1 (audio sin pedirlo y decks que se vaciaban solos).
- **Cómo se vio:** con el móvil conectado por ADB. El log mostraba, tras cada
  `deck.load`, una ráfaga de `deck.onCompletion` / `onTrackEnded` cada ~200 ms
  sin que nadie pulsara play.
- **Causa:** `applyTempo()` llamaba a `player.setPlaybackParams()` en
  `onPrepared`. En Android, aplicar `PlaybackParams` con velocidad distinta de 0
  a un `MediaPlayer` **preparado** lo pone a reproducir. Como además se llamaba
  desde `onDeckChanged` (dos veces por carga) y desde el cambio de tempo, la
  pista se arrancaba sola y, si el archivo no le gustaba al reproductor, se
  sucedían los finales falsos.
- **Fix:** `applyTempo` solo aplica los parámetros si `player.isPlaying()`. Al
  pulsar play se aplican justo antes de `start()`, que es donde sí toca.
- **Extra:** se añadió `setOnErrorListener` para registrar `what/extra` y evitar
  el `onCompletion` falso que Android dispara después de un error.
- **Dato del dispositivo:** los dos archivos de prueba daban
  `MEDIA_ERROR_UNSUPPORTED (-38)` en el `MediaPlayer`, pero `PcmDecoder` los
  decodificó enteros (83 s y 207 s). El motor propio cubre casos que el
  reproductor del sistema rechaza.
- **Estado:** corregido, probado en el móvil (dos decks, `src=engine`, fin de
  pista correcto).
