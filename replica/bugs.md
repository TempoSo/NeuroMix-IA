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

---

## BUG-12 - El key lock dejaba un escalón al cambiar de tempo

- **Severidad:** S2 (clic audible al mover el fader de tempo o al llegar a 1,0×).
- **Cómo se encontró:** `e2e\TimeStretchTest`, midiendo la diferencia máxima
  entre muestras consecutivas de un seno de 440 Hz: apareció un salto de 0,43
  donde el máximo teórico era 0,03.
- **Causa:** con key lock, a tempo exacto 1,0× se saltaba a la rama de
  remuestreo lineal (para no gastar CPU), y al volver a un tempo distinto se
  reiniciaba el WSOLA. La primera ventana entra con la ventana de Hann desde
  cero, así que la unión empezaba con un fade de 11 ms que se oía como un
  escalón. Con los tempos del fader casi nunca se cae exactamente en 1,0, pero
  el botón RESET y el sincronizado sí lo hacen.
- **Fix doble:** el WSOLA manda siempre que el key lock está activo (a 1,0×
  es una reconstrucción exacta, y la búsqueda de fase ni se lanza), y el tempo
  aplicado se acerca al pedido como máximo un 2 % por bloque (11,6 ms), de
  forma que un salto del fader o del sync llega en menos de 200 ms sin
  discontinuidad.
- **Test que lo cubre:** barrido de tempos (0,6× a 1,75×), vaivén
  `1,0 → 1,3 → 0,7 → 1,0 → 1,4 → 0,85` y comprobación de que el tono sigue en
  440 Hz y no hay saltos entre muestras.
- **Estado:** corregido, 31/31 en JVM.

---

## BUG-13 - El key lock dejaba un timbre metalico

- **Severidad:** S2 (la funcion prometida suena sucia: artefactos en voces
  sostenidas y aspereza en los ataques, sobre todo en negativo profundo).
- **Como se encontro:** lo oyo el usuario en el movil ("no esta limpio, se
  percibe un timbre metalico y aspereza en voces sostenidas y transitorios").
  Despues se midio con `e2e\StretchQualityTest`, que compara el peso de cada
  armonico contra la salida a 1,0x.
- **Causa:** tres cosas a la vez.
  1. La busqueda de fase comparaba 128 muestras (2,9 ms): menos de medio
     periodo de un bajo de 60 Hz. La fase de los graves se desalineaba y los
     armonicos se cancelaban entre ventanas (0,47 dB rms de desvio medido).
  2. Ventana de 23 ms: poco contexto para que los armonicos encajen.
  3. Durante un ataque la busqueda desplazaba el golpe de un frame a otro, y al
     comprimir las dos ventanas solapadas contenian el ataque y se sumaban con
     3,6 ms de desfase: unos golpes sonaban y otros se cancelaban (18 dB de
     dispersion, medido).
- **Fix final en `Wsola`:**
  1. Ventana de 1536 frames (35 ms), con hop de sintesis de 384 (solape del
     75 %, ver BUG-15).
  2. Busqueda en dos pasadas: gruesa cada 4 frames por todo el margen (+-384)
     comparando la ventana entera salteada de 8 en 8, y fina frame a frame.
  3. En un ataque se sigue buscando, pero con doce veces mas penalizacion por
     alejarse de la posicion nominal: prohibir la busqueda dejaba los golpes
     entre 1,5 y 3,4 dB de dispersion y dejarla libre hacia que el golpe saltara
     de una ventana a otra (arrastre).
- **En `PcmTrack`:** se quito la rampa de tempo que se habia puesto para el clic
  de BUG-12. Con el WSOLA realineando fase en cada ventana el salto no se oye,
  y la rampa era justo el efecto "goma elastica" al mover el fader rapido.

Pairs of numbers (medidos con el mismo test):

  | Medida | Fase 2 | Final |
  |---|---|---|
  | Fuga fuera de banda, seno 440 a 1,3x | -31,9 dB | -40,3 dB |
  | Fuga fuera de banda, seno 440 a 0,8x | -29,9 dB | -42,1 dB |
  | Intermodulacion 440+660 a 1,3x | -32,9 dB | -39,8 dB |
  | Desvio armonico (12 armonicos) a 0,8x | 0,47 dB rms | 0,01 dB rms |
  | Dispersion entre golpes a 1,3x | 0,87 dB | 1,04 dB |
  | Dispersion entre golpes a 0,8x | 18,2 dB (se cancelaban) | 0,87 dB |

  (Los golpes a 1,3x pasaron de 0,21 a 1,04 dB al pasar al solape del 75 %, ver
  BUG-15: con cuatro ventanas el golpe se reparte entre varias. Se acepta a
  cambio de quitar el rizado, que era lo que se oia.)

- **Coste:** 36 ms por 2,3 s de audio en escritorio (2 % de un nucleo), el
  triple que la fase 2. Sigue sobrado para un movil.
- **Test que lo cubre:** `e2e\StretchQualityTest`, en `e2e\run_all.ps1`, con
  umbrales estrechos (fuga < -35 dB, armonicos < 0,5 dB, golpes parejos).
- **Estado:** corregido y medido en JVM. **Pendiente de confirmar de oido en el
  movil.**

---

## BUG-14 - Grabar la pantalla cerraba la app

- **Severidad:** S2 (crash inmediato al pulsar grabar).
- **Como se encontro:** en el logcat del movil, de una ejecucion anterior:
  `Unable to start service com.neuromix.ai.RecService ... Media projections
  require a foreground service of type
  ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION`.
- **Causa:** `RecService.startCapture` pedia el proyector antes de poner el
  servicio en primer plano con el tipo `mediaProjection`, y ademas no
  registraba ningun `MediaProjection.Callback`. Android 14 exige las dos cosas:
  primero el foreground service del tipo correcto y despues el proyector, con
  callback registrado antes de usarlo. Si no, el sistema no arranca el servicio
  (`Unable to start service ... Media projections require a foreground service
  of type ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION`) y la app se
  cierra al pulsar grabar.
- **Arreglo:**
  - `startCapture` muestra la notificacion y llama a `startForeground` con el
    tipo `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION` **antes** de
    `getMediaProjection`.
  - Se registra un `MediaProjection.Callback` antes de construir el
    `AudioPlaybackCaptureConfiguration`; su `onStop` cierra el WAV y suelta los
    recursos si el usuario o el sistema retiran el permiso.
  - `getMediaProjection` va en try/catch: si falla, se anota el motivo en
    `outputPath` en vez de tumbar el proceso.
  - `stopCapture` es idempotente (`released`), porque ahora puede llegar desde
    el boton, desde `onDestroy` y desde el callback.
  - El WAV se llama `neuromix-v<version>-<fecha>.wav`: dos APK distintos
    llamados igual fue justo lo que impidio saber si una grabacion traia el
    motor nuevo o el viejo.
- **Estado:** **corregido y verificado en dispositivo** con la 1.2. El usuario
  grabo 3 canciones desde la app y el WAV salio entero: 299,54 s, 44,1 kHz,
  16 bits, estereo real (L y R distintos), pico -3,0 dBFS, intro en silencio
  digital exacto (0.0, no -80 dB: no entra microfono) y sin un solo corte dentro
  de la musica. Solo dos huecos, los dos esperados: 20,16 s antes de pulsar play
  y 1,69 s entre pistas.
- **Por que importa para el motor:** con esto la app graba su propia salida en
  WAV a 44,1 kHz directamente, sin pasar por grabar pantalla ni reconvertir un
  video. La cadena de medida deja de tener un codec de video en medio.

---

## BUG-15 - El key lock dejaba un rizado metalico a la frecuencia de hop

- **Severidad:** S2 (era la parte del timbre metalico que seguia oyendose a +-20 %
  despues de BUG-13, sobre todo en pistas densas).
- **Como se encontro:** el usuario grabo 3 minutos de la app moviendo el tempo
  por tramos. `tools/audio_probe.py` descarto desafinado (croma 0,92-0,99 en
  todos los tramos, giro de 0 semitonos), clics y cortes; pero al pasar musica
  real por el motor en el PC (`tools/RealMusicProbe.java` +
  `tools/audio_compare.py`) aparecio un pico de 9-16 dB justo en 57,4 Hz, que
  son 44100/768: la frecuencia con la que el WSOLA coloca ventanas.
- **Causa:** con ventanas Hann solapadas al 50 % la suma de amplitudes vale 1
  pero la suma de cuadrados oscila entre 0,5 y 1 a lo largo del hop. El
  contenido que no se puede alinear con la ventana anterior (platos, voces
  susurradas, ruido de fondo, colas de reverb) se suma de forma incoherente y su
  nivel sigue esa oscilacion: una modulacion de amplitud del 30 % a 57 Hz. Con
  un tono puro de 8 armonicos el rizado medido era de 84 dB sobre el fondo; con
  ruido blanco, 31 dB.
- **Fix en `Wsola`:** solape del 75 % (ventana 1536, hop 384) mas ganancia de
  solape 0,5 para compensar que cuatro Hann suman 2. Con cuatro ventanas
  solapadas la suma de cuadrados es constante, asi que el contenido no
  correlacionado ya no se modula. Hubo que corregir tambien el desplazamiento
  del acumulador: al pasar de dos a cuatro ventanas hay que arrastrar
  `WINDOW - HOP` frames de solape, no uno (dejarlo mal cortaba el solape y
  metia fuga de -10 dB).
- **Medido a la frecuencia de hop:** tono de 8 armonicos a 1,25x, de 84,3 a
  10,2 dB; ruido blanco a 1,25x, de 31,1 a 1,6 dB. En musica real el pico queda
  en -0,7 a -7,6 dB, igual o por debajo del original (-1,6 dB).
- **Coste:** el doble de ventanas por segundo: 1,7-1,9 % de un nucleo en
  escritorio (antes 0,9 %). 60 s de audio a 0,8x tardan 1,1 s.
- **Lo que no arregla:** el material de origen a 160 kbps sigue teniendo sus
  propios artefactos en los agudos, y a +20 % la perdida de agudos por el propio
  MP3 se nota mas. Eso no lo puede devolver el motor.
- **Test que lo cubre:** `e2e\StretchQualityTest` (fuga, intermodulacion,
  armonicos y golpes, ahora con umbral de 1,5 dB de dispersion a 1,3x) y las
  herramientas de medida con musica real, que no entran en la suite.
- **Estado:** corregido y medido en JVM y en escritorio con musica real.
  **Pendiente de confirmar de oido en el movil** (sin ADB hasta que el usuario
  vuelva a casa).

## BUG-16 - Una pista no carga y el deck se queda mudo (aviso `(38/0)`)

- **Sintoma:** al cargar la tercera pista de una sesion salta el aviso
  `No se pudo reproducir <pista> (38/0)` y esa cancion no suena; las otras dos
  van bien. Medido en la grabacion del 02-12 (1.2): solo hay dos bloques de
  musica separados por 1,69 s, aunque se cargaron tres pistas.
- **Causa:** `MediaPlayer.prepareAsync()` puede fallar la primera vez con
  archivos que el indexador del sistema todavia no tiene listos (URI de
  MediaStore recien escaneada, tarjeta recien montada, archivo en la nube). El
  deck no reintentaba: un unico `onError` dejaba el reproductor muerto y el
  deck mudo el resto de la sesion. Ademas el aviso enseñaba el codigo del
  sistema (`what/extra`), que no le dice nada a nadie, y el fallo solo quedaba
  en el logcat, invisible sin ADB.
- **Arreglo:**
  - Hasta 3 intentos de apertura, con 250 ms y 500 ms de espera entre ellos.
    Los errores de un reproductor ya descartado se ignoran (`mp != player`),
    para que no gasten intentos del nuevo.
  - Si tras los 3 intentos el motor propio ya decodifico la pista, el deck
    cambia a el y lo dice: la cancion suena igual. Si no, el aviso pasa a ser
    legible ("No se pudo abrir X. Prueba otra vez o elige otra pista.") y el
    codigo real queda en el registro.
  - Al reintentar se suelta solo el `MediaPlayer`; el PCM decodificado, el
    motor, el tempo y el cue del deck no se tocan (`release()` entero los
    borraba, que era justo lo que no habia que hacer).
  - Nuevo `SessionLog`: escribe en `files/logs/session.log` (rotando a
    `session.old.log` al pasar de 256 KB) todo lo que antes solo iba al
    logcat. "EXPORTAR LOGS" ahora añade ese archivo al final del volcado.
- **Estado:** corregido en 1.3 (versionCode 4). **Verificado en 1.5:** el usuario
  confirmó que ya carga varias pistas seguidas sin quedarse muda ninguna.

## BUG-17 - A tempo 0 % la pista suena mas lenta y mas grave que el original

- **Sintoma:** al cargar una cancion y dejarla a 0 %, el deck va por detras
  del original. No es impresion: con pistas que vienen de video (48 kHz) la
  diferencia es de un 8,8 %, o sea 1,5 semitonos por debajo.
- **Causa:** el motor tiene un unico `AudioTrack` a 44100 Hz y `PcmTrack`
  consume un frame de la fuente por frame de salida, pero `PcmDecoder` volcaba
  el PCM del `MediaCodec` tal cual, a la frecuencia que trajera (48 kHz casi
  siempre). Nadie hacia el remuestreo: 48000 muestras por segundo metidas en
  una salida de 44100 suenan exactamente 48000/44100 = 1,0884 veces mas
  lentas. El BPM del deck salia bien porque `AudioAnalyzer` decodifica aparte
  a la frecuencia nativa, y eso hacia que el numero cuadrara y el oido no.
- **Arreglo:**
  - Nuevo `Resample`: remuestreo polifasico a 44,1 kHz con sinc y ventana de
    Kaiser de 60 dB, 2048 fases y 64/96/144 taps segun la frecuencia de
    entrada. Copia literal cuando la pista ya viene a 44,1 kHz.
  - `PcmDecoder` normaliza la cache a 44,1 kHz y lo escribe en la cabecera;
    el remuestreador se crea con el primer bloque de salida, no al anunciar
    el formato, para no asumir 44,1 si el codec no lo anuncia.
  - Las caches antiguas (`pcm-`) se ignoran: el prefijo nuevo es `pcm2-`, asi
    que la primera carga de cada pista vuelve a decodificar una vez.
  - `ResampleTest` en la suite: duracion, nivel, continua, canales y rechazo
    por encima de la Nyquist de salida.
- **Medida:** 30 s de una pista real a 48 kHz por el motor Java: la 1.3 daba
  32,67 s (estirada), la 1.4 da 30,00 s. Espectro dentro de +-0,4 dB hasta
  16 kHz del PCM original y un tono de 23,5 kHz rechazado a -75 dBFS.
- **Estado:** corregido en 1.4 (versionCode 5) y **verificado en
  dispositivo** con la grabacion de la app (214,09 s) y el MP3 original
  (201,13 s): la pista arranca 9,50 s dentro de la grabacion y el desfase se
  mantiene igual hasta el final, o sea velocidad 1,00000. En ocho tramos
  comparados muestra a muestra: correlacion 0,995-0,997, croma 1,000 (sin
  cambio de tono) y nivel 3,0 dB por debajo del MP3, constante en todo el tema
  (es la ganancia del deck, no coloracion). La cache vieja se regenera sola en
  la primera carga.

## BUG-18 - En modo motor, el EQ, el filtro y el reverb no hacen nada

- **Sintoma:** con el motor propio encendido (viene ON desde la 1.1), mover los
  tres mandos de EQ, el filtro o el reverb no cambia el sonido. No suenan mal:
  no suenan.
- **Causa:** `DeckView.applyFx()` crea `Equalizer`, `BassBoost` y
  `PresetReverb` sobre `player.getAudioSessionId()`. Con el motor, el
  `MediaPlayer` se pone en pausa y el audio sale del `AudioTrack` de
  `MixEngine`; los `AudioEffect` de la sesion del `MediaPlayer` ya no procesan
  nada. Los tres botones solo funcionan cuando el deck ha caido al
  `MediaPlayer` como plan B.
- **No es un fallo de la 1.4:** viene desde la fase 1, pero no se noto porque
  los decks seguian usando el `MediaPlayer` cuando el motor fallaba.
- **Arreglo:** hecho en la 1.5. La fase 3 del motor (`replica/ROADMAP.md`) mete
  `Biquad` + `DeckFx` dentro de `PcmTrack.render` (antes de la ganancia):
  EQ de 3 bandas, filtro LP con barrido y `SchroederReverb`. `DeckView` empuja
  el estado de los tres botones a esa cadena al cargar PCM. Los `AudioEffect`
  de sistema se quedan solo para el camino del `MediaPlayer`.
  Extra: el Automix resetea EQ/filtro/reverb al empezar y al acabar cada
  transición; antes se quedaban puestos en el deck recargado.
- **Estado:** **arreglado y verificado de oído en la 1.6**. `FxChainTest` (30
  casos) mide la cadena y la identidad; en el móvil, con logcat y grabaciones,
  se confirmó que BASS, EQ y REVERB entran de verdad y no distorsionan. En la
  1.6 se ajustó el BASS (pico +10 dB en 150 Hz, porque el estante a 120 Hz no
  se oía en el altavoz) y la cola del reverb (1,4 s al apagar).

## BUG-19 - La app suena 3,0 dB por debajo del original (no es un bug)

- **Sintoma:** comparando la grabacion con el MP3, el nivel constante es 3,0 dB
  mas bajo en todo el tema.
- **Causa:** la curva del crossfader por defecto es de **energia constante**
  (`MixMath.crossGain`, caso 0): con el crossfader en el centro, cada deck
  recibe `cos(45°) = 0,7071`, o sea -3,01 dB. Es lo correcto: cuando suenan los
  dos decks, 0,7071 + 0,7071 suman 1,0 en potencia y no hay un salto de +3 dB al
  cruzar.
- **Por que no se "arregla":** subir el nivel en el centro rompe la curva (dos
  decks sumarian de mas y el `softClip` empezaria a comprimir), y compensar solo
  cuando el otro deck esta callado mete un salto de nivel en cuanto entra.
- **Como comprobarlo:** con el crossfader a tope hacia el deck que suena, la
  ganancia es 1,0 y el nivel coincide con el original. Si aun asi faltara nivel,
  entonces si seria otra cosa.
- **Estado:** no es un bug, es la curva. Se cambia con Ajustes → Crossfader
  (Lineal da 0 dB en el centro, a costa del bache al mezclar).

## BUG-20 - Crash con pistas largas que no van a 44,1 kHz (OutOfMemoryError)

- **Sintoma:** `FATAL EXCEPTION` en el hilo `nmx-decode-A` al cargar un WAV de
  3 minutos a 48 kHz: `java.lang.OutOfMemoryError: Failed to allocate a
  152813584 byte allocation` en `Resample.push` (`Resample.java:126`).
- **Causa:** en `Resample.emit`, si la ventana del sinc colgaba por la izquierda
  (`i0 < 0`, lo que pasa al principio del archivo) con `drain == false`, se
  hacía `break` sin consumir nada. Como `pos` no avanzaba, `compact()` tampoco
  liberaba y `buf` se quedaba con **la pista entera**: 180 s × 48 kHz × 2 canales
  en float = ~138 MB, más la copia al crecer. Cualquier pista a 48 kHz (todo lo
  que sale de un vídeo) revienta en cuanto pasa de un minuto. Pasaba inadvertido
  porque las pistas de prueba eran cortas y los MP3 a 44,1 kHz van por el camino
  `bypass`.
- **Arreglo:** en el arranque la ventana se trata como ceros (igual que al
  drenar el final) en vez de cortar, y `push` parte la entrada en trozos de
  4096 frames, así que un decodificador que entregue el archivo entero de una
  vez tampoco infla el búfer. Medido en JVM con 20 s a 48 kHz: el búfer pasa a
  ~24 000 floats en vez de 25 millones. `ResampleTest` tiene un caso nuevo
  ("búfer acotado con pista larga a 48 kHz") y la duración de salida no cambia
  (7 938 030 frames antes y después).
- **Estado:** arreglado en la 1.6 y **reproducido en el móvil** con el caso
  exacto: WAV de 3 min a 48 kHz (`/sdcard/Music/nmx48.wav`, 34,6 MB) cargado en
  el deck A del APK release. Logcat: `pista a 48000 Hz: se remuestrea a 44100
  Hz`, la pista suena y el tiempo avanza de `-03:00` a `-02:13` sin crash; PSS
  entre 76 y 89 MB durante y después del decode. Suite `ResampleTest` 17 casos.

## BUG-21 - El panel REC decía "INICIAR REC" con la grabación en marcha

- **Sintoma:** se pulsaba INICIAR REC, el servicio grababa de verdad, pero el
  panel seguía en INICIAR REC ("Detenido") y no había forma de parar desde ahí.
- **Causa:** el refresco del panel solo se ejecutaba `if (recording)`, y el
  booleano se sincronizaba después del guard de `recStartBtn`. Si el servicio
  arrancaba después de dibujar la vista, el estado nunca se enteraba.
- **Arreglo:** `syncRecState()` se llama en cada tick **antes** del guard, y
  `refreshRecUi()` lo llama antes de tocar el botón. `stopRec()` manda
  `ACTION_STOP` también cuando el servicio está activo aunque `recording` esté
  a false.
- **Estado:** arreglado y usado en las pruebas de la 1.6 (se pudo parar la
  grabación y el WAV quedó con la cabecera correcta).

## BUG-22 - Play durante la decodificación sonaba con el camino del MediaPlayer

- **Sintoma:** si se pulsaba play antes de que terminara de decodificar, la
  pista sonaba pero el FX de la cadena propia no estaba aplicado (iba por los
  `AudioEffect` del sistema). Al acabar la decodificación no se corregía.
- **Arreglo:** `DeckView.startDecode` pasa posición, key lock, FX, tempo y
  ganancia al motor cuando termina el decode si el deck ya estaba sonando por
  el `MediaPlayer`, y lo pausa. Log esperado: `deck <id> migrado a motor en X s`.
- **Estado:** arreglado en la 1.6 y **verificado en el móvil** con una pista sin
  caché (WAV de 3 min a 48 kHz). Logcat del APK release:
  `deck.play id=A prepared=true src=player` → `decode A ok=true sec=180` →
  `deck A migrado a motor en 4.819 s`; la pista siguió avanzando después del
  cambio (`-02:24` en el deck) con el stream activo, sin silencio ni salto.

## BUG-23 - Corte de ~0,1 s al pasar del MediaPlayer al motor

- **Síntoma:** se oye un corte seco de unas décimas al relevar el MediaPlayer
  por el motor propio. Dos casos: (1) play durante la decodificación, ~2 s
  antes de que acabe, justo cuando termina; (2) en mitad de una transición
  (Automix o botón TRANSICIÓN), sobre los ~6 s, aunque los BPM ya estén
  calculados. En altavoces grandes se nota más.
- **Causa:** al migrar se hacía `engine.play(slot)` y `player.pause()` a la vez.
  El motor escribe su primer bloque con la ganancia a cero y el sonido no sale
  del `AudioTrack` hasta pasado el búfer de salida (~60–100 ms), así que en
  medio quedaba silencio: eso era el corte. En la transición el corte aparecía
  a los ~6 s porque es cuando acaba de decodificar la pista entrante que se
  había empezado a cargar al arrancar la transición; iba sonando por el
  `MediaPlayer` y ahí migraba.
- **Arreglo (dos capas):**
  1. **Relevo corto y medido** (cuando el motor ya suena): el deck arranca el
     motor con la ganancia a cero y espera a que el primer sample sea audible de
     verdad, medido con `AudioTrack.getTimestamp()` (no la cabeza de
     reproducción, que va por delante del altavoz). Si hay rejilla, se alinea al
     siguiente beat. Solo entonces se cruza en ~12 ms (3 pasos de 4 ms,
     seno/coseno), en vez del fundido largo anterior que solapaba dos copias del
     mismo tema con desfase (eso era el "cambio de sala"). La posición de
     arranque del motor se corrige con las dos latencias: la del motor
     (`AudioTrack.getTimestamp`) y la del `MediaPlayer` (`getTimestamp`, con 80
     ms de reserva si el equipo no la da). La migración se anuncia con
     `deck A migrado a motor en … (motor X ms, player Y ms)` y
     `relevo: player … / motor … (desfase Z ms)`.
  2. **Sin relevo en las transiciones** (arreglo estructural): el Automix deja
     decodificada la pista siguiente 60 s antes del final (`Library.peek()` +
     `PcmDecoder.warm()`), y como `PcmDecoder.readMeta()` detecta la caché ya
     completa, `startDecode()` la abre de forma síncrona (`mmap`) y el deck
     entrante arranca directamente en el motor. En el `tick()` la transición usa
     el deck que ya tiene PCM (`incomingReady`) antes de cargar otro. Resultado
     en el registro: `automix.beginTransition` → `deck.play id=B
     prepared=true src=engine`, **sin** `relevo` ni `migrado a motor`.
     Dos decodes del mismo fichero no se pisan (guarda `BUSY` por ruta).
- **Estado:** **verificado de oído y por logcat** en el móvil (POCO X6 Pro 5G,
  APK de la 1.6 revisado): el usuario confirma que **ya no oye el corte** ni al
  cargar una pista nueva desde CLASSIC ni en la transición del Automix; los
  logs muestran la transición motor→motor sin relevo.


