# Build log — NeuroMix IA

| Screen | Fecha | Estado | Falta / difícil |
| --- | --- | --- | --- |
| S01 AUTOMIX (modo dedicado) | 2026-11-29 | done | Now Playing + Up Next; decks tras `ABRIR DECKS` |
| S02 BIBLIOTECA / UP NEXT | 2026-11-29 | done | Chips de filtro, menú `⋮`, drag real en la cola y mini-player fijo |
| S03 STARTER | 2026-11-29 | done | — |
| S04 CLASSIC | 2026-11-29 | done | Onda por energía, rejilla de compases y carátula generada |
| S05 Mesa / crossfader | 2026-11-29 | done | Curva configurable añadida en Fase 3 |
| S06 ASISTENTE IA | 2026-11-29 | done | Estados breves; detalle en REC |
| S07 Opciones de transición | 2026-11-29 | done | 10 estilos + tope de canción persistido |
| S08 FX / Pads | 2026-11-29 | done | Efectos nativos pueden no estar disponibles en algunos dispositivos |
| S09 REC | 2026-11-29 | done | WAV real con `MediaProjection` en API 29+; solo registro en versiones anteriores |
| S10 Ajustes | 2026-11-29 | done | Fases 4 y 6: tempo, curva, MIDI y tope de canción persistidos |

| S01–S10 (revisión visual 30/11) | 2026-11-30 | done | Decks lado a lado en STARTER/CLASSIC (crossfader siempre visible), filas de canción estilo djay con carátula/BPM/duración/⋮, mini-player fijo y paneles reconstruidos con guardia `ensurePanels()`. |
| P0 visual vs djay (30/11) | 2026-11-30 | done | Plato con artista/título/tiempo restante, BPM decimal + `% pitch`, SYNC/SET por deck, onda coloreada con números de compás, pestañas `1 \| Mix \| 2` y franja `FX · FUNDIDO · CROSSFADER · FX` con `MEZCLAR AHORA`. Verificado por OCR y `dumpsys` en móvil. |
| P1 biblioteca/ajustes (30/11) | 2026-11-30 | done | Pestañas `Listas / Canciones / Biblioteca / Cola / Historia`, artista + KEY por fila, contador `N Canciones · duración · en cola`, selector `ORDEN: Predeterminado/Título/BPM/Recientes` persistido, y bloque `SONIDO · Mi djay` con Volumen Principal, Pre-Cueing y Salida Split (aproximación de ganancia: Android tiene una sola salida). Verificado por OCR en móvil. |
| P2 ajustes completos (30/11) | 2026-11-30 | done | Secciones `General / Sonido / Automix / Biblioteca / Avanzado / MIDI` sin "Mi djay" (es cuenta), con selectores en ciclo y toggles persistentes, Volumen Principal/Pre-Cue/Split, MIDI conectable. Mapeado por OCR contra djay real. Verificado en móvil. |
| BPM guardado (30/11) | 2026-11-30 | done | Al analizar pistas, el BPM se guarda en `SharedPreferences` con clave `saved_bpm`. No se reinicia al limpiar cola ni al cerrar la app. Verificado en compilación + dispositivo real. |
| BUG-05 crash de modos (30/11) | 2026-11-30 | fixed | `detach(deckA/deckB)` antes de re-add en `showMode()`. 6 secuencias verificadas vivas, 0 excepciones. |
| BUG-06 Automix parado al fin de pista (30/11) | 2026-11-30 | fixed | `beginTransition()` sin exigir `decksReady()` (la transición no se perdía si el análisis tardaba); `AutomixController.onTrackEnded()` recarga y arranca la siguiente pista (o detiene si no hay cola); `DeckView` con `prepared/pendingPlay/pendingSeek` para no perder `play()`/`seek()` durante `prepareAsync()`. 9 checks F06 en JVM. Pendiente de verificación en dispositivo. |
| Comparativa djay 5.6.8 (01/12) | 2026-12-01 | done | Análisis del APK (solo símbolos y arquitectura, sin copiar nada): motor `libdjayApp` (82,8 MB) con secuenciador y reloj de beats, élastique de zplane, FX de Sugar Bytes Turnado, modelos TFLite de BPM/cortes y separador de stems. Documento `replica/djay-referencia.md` con tablas función por función y ajuste por ajuste, más roadmap P0/P1/P2. |
| Key lock real (01/12) | 2026-12-01 | done | `applyTempo()` pasa de vari-speed a time-stretch: `setSpeed(mul)` + `setPitch(1.0)`. Botón `KEY ON/OFF` por deck y ajuste `snd_keylock`. Pendiente de escuchar en dispositivo. |
| BUG-07 crash de ajustes (01/12) | 2026-12-01 | fixed | `snd_eq`, `snd_filter` y `snd_output_margin` se guardaban con `putInt` y se leían con `getString`. Ahora todo va por índice (`getInt`), con `setEqTypeIndex` y `setOutputMarginIndex`. |

## Notas

- Todo escrito desde cero en Java puro; sin código, assets ni textos del original.
- `features.csv` actualizado: must 11/11 yes, should 11/11 yes,
  could 5/5 yes; paridad de features 100/100.
- Fase 4: `DeckView.setTempoRange`, `AutomixController.setTempoRange`,
  `MidiControl` (API pública `android.media.midi`) y `neuromix_settings`.
- Fase 5: tema grafito, insets (notch/gestos), mini-player, biblioteca con
  chips/overflow y drag, onda por energía, rejilla y carátula generada.
- Fase 6: `RecService` (captura del UID al WAV), estilos BACKSPIN / REVERSE /
  ALEATORIO y tope de canción de 3/4/5/6 min persistido.
- Sin dispositivo de prueba: validación = javac + firma + zipalign + arnés JVM.
  MIDI, AudioEffect, BPM real y la captura WAV quedan sujetos al hardware real.
- Bug corregido: `stop()` a mitad de transición dejaba dos decks sonando
  (BUG-01, S2). Regresión cubierta por `e2e/AutomixLogicTest.java`.
- QA visual (reporte descrito, sin imagen): los decks completos ya solo se
  montan en STARTER/CLASSIC; FX/REC/AJUSTES muestran su panel + mini-player y
  `ABRIR DECKS COMPLETOS`. Párrafos con `matchWidth()` y sin ellipsize para
  que nada se corte; botones con más padding; `addPanel()` da altura mínima a
  AUTOMIX/BIBLIOTECA. `setDropMark` recibe segundos y la onda normaliza el rango.
- Suite: 31/31 casos JVM, 31/31 checks estáticos, paridad 100 %.

- Auditoría del APK de djay 5.6.8 con apktool 3.0.3 + jadx 1.5.7 + radare2 6.2.6
  en sandbox fuera del repo: 3.317 clases Java (44 propias), 33.396 símbolos
  nativos (32.424 demanglados), 444 unidades QML AOT. Se documenta en
  `replica/djay-referencia.md` §8 con tabla de 24 huecos verificados.
- `AudioSession.java` + `AudioRelay.java`: foco de audio, wake lock, pausa al
  desenchufar auriculares y notificación `MediaStyle` con pausa/parar. Cuatro
  features nuevas en `features.csv` (30 -> 34), paridad sigue 100/100.
- `build.ps1`: `-WithMotors` sin `motors/` ya no rompe (BUG-09). Suite: 31/31 JVM,
  33/33 checks, paridad 100/100.

- Huecos de "pegamento" cerrados con cuatro clases nuevas, cada una con su
  equivalente en djay (ver `replica/djay-referencia.md` §8.9):
  - `PhoneLibrary.java`: `MediaStore` con `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`.
    Botón **MÓVIL** en BIBLIOTECA; `Library.addAll` evita duplicados por URI.
  - `MidiBle.java`: escaneo del servicio `03B80E5A`, GATT, notificaciones en
    `7772E5DB` y parser de timestamps BLE MIDI. Reutiliza el intérprete de
    `MidiControl` (ahora `process()` es de paquete).
  - `AudioRoute.java`: `AudioDeviceCallback` y nombres legibles de salida;
    panel SONIDO con `ACTUALIZAR SALIDA` y aviso al conectar.
  - `UsbAudio.java`: `ACTION_USB_DEVICE_ATTACHED/DETACHED` en runtime
    (`RECEIVER_NOT_EXPORTED` desde API 33) y lectura de clases audio/HID/MIDI.
- Manifest: `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (≤32) y permisos
  Bluetooth (`BLUETOOTH_SCAN`/`CONNECT` en 31+, `BLUETOOTH`/`ADMIN` y
  `ACCESS_FINE_LOCATION` en ≤30).
- `features.csv`: 34 -> **38** features, paridad 100/100, must 12/12.
- Suite: 31/31 casos JVM del Automix + **16 casos nuevos** del traductor BLE
  (`MidiBleCodecTest`, paquetes BLE reales construidos a mano), 33/33 checks,
  paridad 100/100.
- Sin verificar en dispositivo: no hay ADB conectado. MIDI BLE y USB solo se han
  probado contra el compilador y el parser; falta hardware real.

---

## Motor de mezcla propio, fase 1

- Decisión: **replicar, no copiar**. Se reescribe el trozo que en djay vive en C++,
  sin `.so` ni librerías licenciadas (élastique de zplane, Turnado de Sugar Bytes).
- `MixMath.java`: curvas del crossfader (energía constante, lineal, corte),
  saturación suave con rodilla en 0,85 y paso a PCM de 16 bits.
- `PcmFormat.java`: formato de la caché (`NMX1`, cabecera de 20 bytes, PCM
  estéreo 16 bits little-endian). Sin imports de Android para poder probarlo.
- `PcmDecoder.java`: `MediaExtractor` + `MediaCodec` a PCM en caché, con
  cabecera provisional, `.part` y borrado del archivo si falla. Límite de 6
  pistas en caché.
- `PcmTrack.java`: archivo mapeado en memoria, remuestreo lineal y rampa de
  ganancia por bloque (arranque y parada sin chasquido).
- `MixEngine.java`: **un** `AudioTrack` en stream a 44,1 kHz y **un** hilo de
  audio (`THREAD_PRIORITY_URGENT_AUDIO`) que suma los dos decks en coma flotante,
  aplica la saturación y escribe bloques de 512 frames.
- `DeckView`: decodifica en segundo plano al cargar; el deck usa el motor cuando
  el PCM está listo y hereda la posición del `MediaPlayer` la primera vez.
  `play`, `pause`, `seek`, posición, duración, tempo y ganancia tienen rama
  propia. `refresh` mueve onda y plato con el reloj del motor.
- `MainActivity`: crea el motor, lo engancha a los dos decks, atiende el fin de
  pista y lo suelta en `onDestroy`. Nuevo ajuste en **Sonido**:
  *Motor de mezcla propio* (ON por defecto, se puede apagar para comparar).
- Bugs propios cazados por los tests: mezcla en escala 16 bits en vez de −1..1
  (corregido normalizando en `PcmTrack`) y BUG-10, big-endian contra
  little-endian.
- Suite: **MixMathTest 24/24** + **PcmTrackTest 45/45**, enganchados a
  `e2e\run_all.ps1`; paridad 100/100 con 39 features.
- Ambos APK recompilados (0,22 MB, sin `.so`).
- Sin verificar en dispositivo: el motor no se ha escuchado. Compila, la
  matemática está probada y tiene respaldo automático al `MediaPlayer`.

---

## Primera prueba en el móvil (ADB inalámbrico)

- Conexión: `adb pair` con código de 6 dígitos y `adb connect` a la IP real que
  anuncia mDNS (`192.168.100.30`), no la que mostraba la pantalla.
- La app arrancó sin crash y el motor inicializó a la primera.
- Ruido detectado y quitado: el hilo de audio escribía silencio en bucle y
  llenaba el log (`AudioTrackShared ... WOULD_BLOCK`). Ahora, si ningún deck
  suena, duerme 8 ms en vez de escribir.
- **BUG-11**: `setPlaybackParams` arrancaba el `MediaPlayer` al prepararlo, así
  que las pistas sonaban solas y encadenaban finales falsos. Corregido.
- Prueba real: dos pistas cargadas, las dos por `src=engine` (83 s y 207 s), fin
  de pista del deck A correcto con el deck B sonando.
- Hallazgo: el `MediaPlayer` del móvil devolvía `MEDIA_ERROR_UNSUPPORTED (-38)`
  con esos dos archivos; el decodificador propio los abrió sin problema.
- Pendiente de oído: calidad, chasquidos, latencia del crossfader y consumo.

### Resultado en el móvil (dicho por el usuario)

- "Suena limpio y todo": sin crujidos en el arranque ni al mover el crossfader.
- El crossfader **corta de verdad** (curva por muestra, no dos volúmenes de Android).
- **Sin latencia** al pulsar play con la pista ya decodificada.
- Archivos de prueba: MP3 descargados de SnapTube. El `MediaPlayer` del móvil los
  rechazaba con `-38`; el decodificador propio los abre y los mezcla.
- Fase 1 cerrada. Siguiente: fase 2 (time-stretch propio para que el tempo no
  cambie el tono, sin élastique).

---

## Key lock propio, fase 2 (WSOLA)

- `Wsola.java`: time-stretch desde cero. Ventanas Hann de 1024 frames, hop de
  síntesis fijo de 512 (la suma vale 1, sin normalizar) y búsqueda de fase de
  ±192 frames por diferencia absoluta sobre 128 muestras, con poda temprana.
- `PcmTrack`: `setKeyLock` conmutable en caliente desde el hilo principal (el
  reseteo lo hace el hilo de audio con una bandera volátil) y `renderStretch`
  que suaviza el tempo un 2 % por bloque.
- `DeckView`: el key lock del deck sincroniza con el PCM al cargar y al pulsar
  KEY. Con KEY OFF se mantiene el remuestreo de la fase 1, que sí cambia el tono.
- Rango admitido: 0,5–2,0×. Fuera de ahí se cae al remuestreo para no mentir
  sobre la velocidad; el rango real de un DJ es ±8 %.
- BUG-12: al pasar por 1,0× exacto se salía del WSOLA y al volver dejaba el
  fade de la primera ventana (escalón de 0,43). Ahora el WSOLA manda siempre
  con KEY ON; a 1,0× reconstruye exacto y no gasta búsqueda.
- `TimeStretchTest`: 31 casos (tono constante en 440 Hz a 1,5× y 0,75×,
  barrido 0,6–1,75×, energía, saltos, vaivén de tempo, fin de pista, coste).
- Coste medido en escritorio: 11 ms por 2,32 s de audio a 1,05× (0,5 % de un
  núcleo). En el móvil queda margen.
- Suite: 16 BLE + 24 mezcla + 45 PCM + 31 estirado, paridad 100/100 con 40
  features.


## Fase 2.1 - Calidad del estirado y build de release

Segunda escucha del usuario: a +8 % y en rangos moderados "bastante limpio y
estable", pero en negativo profundo (-17 % a -21 %) quedaba aspereza y un
ligero arrastre, y al mover el fader rapido se notaba "goma elastica".

- El timbre metalico era la busqueda de fase corta (128 muestras = 2,9 ms, menos
  de medio periodo de un bajo de 60 Hz) y la ventana de 23 ms. Ahora ventana de
  1536 frames (35 ms), busqueda gruesa por todo el margen (+-384 frames) con la
  ventana entera y refinado fino al frame.
- El arrastre al mover el fader era la rampa de tempo del BUG-12 (2 % por
  bloque). Con el WSOLA nuevo realineando fase en cada ventana sobra: se quito.
- Los golpes que desaparecian en negativo eran la copia desfasada del ataque en
  la segunda mitad de la ventana. Ahora el ataque se coloca en la primera mitad.
- Medido con `e2e\StretchQualityTest` (FFT propia): fuga fuera de banda -40 dB a
  1,3x y -41,8 dB a 0,8x (antes -31,9 y -29,9), desvio armonico 0,01 dB rms
  (antes 0,47), dispersion entre golpes 0,21 dB a 1,3x y 2,28 dB a 0,8x (antes
  18 dB, se cancelaban). Coste 36 ms por 2,3 s en escritorio (2 % de un nucleo).
- `build.ps1` gana `-Release`: d8 en modo release (dex sin metadatos de
  depuracion), `versionCode` 2 / `versionName` 1.1 en el manifiesto y el mismo
  keystore, para que se instale encima de la version anterior sin desinstalar.
- Publicado en gofile (HTTP 200): https://gofile.io/d/SObZcDx7
  (`neuromix-ia-release.apk`, `neuromix-ia-motores-release.apk` y
  `neuromix-fuentes.zip`).
- **Pendiente:** confirmacion de oido en el movil con el APK de release y, si
  hace falta, analisis del audio grabado por el usuario.

## Fase 2.2 - Rizado a la frecuencia de hop (medido con musica real)

Tercera escucha, con la grabacion de pantalla del usuario (186,8 s, dos pistas
de 160 kbps, tramos de 0 % a +-20 %). El key lock aguanta: el croma de cada
tramo correlaciona 0,92-0,99 con su propio tramo a 0 %, con giro de 0
semitonos, ni un clic y ni un corte. La aspereza que quedaba a +-20 % no era
desafinado: era un rizado.

- Se paso una pista real (60 s de musica instrumental densa, decodificada a
  PCM) por el motor fuera del movil: `tools/RealMusicProbe.java` renderiza a
  1,0x, 0,8x, 0,75x, 1,2x, 1,25x y 1,25x con key lock apagado (esta ultima como
  control: tiene que marcar +386 cents de desafinado, y los marca).
- `tools/audio_compare.py` midio desafinado global, desviacion por tercios de
  octava, brillo, ataques, rizado y clics. Ahi salio el pico: **9 a 16 dB en
  57,4 Hz**, que es 44100/768, la frecuencia de hop del WSOLA. En el original
  ese pico no existe (-1,6 dB).
- Causa: con solape del 50 % la ventana de Hann suma 1 en amplitud, pero su
  suma de cuadrados oscila entre 0,5 y 1 dentro de cada hop. El contenido que no
  se puede alinear (platos, colas, ruido) se modula al ritmo del hop. Con un
  tono de 8 armonicos el rizado era de 84 dB; con ruido blanco, 31 dB.
- Fix: solape del 75 % (ventana 1536, hop 384, ganancia de solape 0,5). Cuatro
  ventanas solapadas dan suma de cuadrados constante. Hubo que arrastrar
  `WINDOW - HOP` frames en el acumulador en vez de uno (el error cortaba el
  solape y metia fuga de -10 dB).
- En un ataque se sigue buscando la forma, pero con 12 veces mas penalizacion
  por alejarse de la posicion nominal: sin busqueda los golpes variaban 1,5-3,4
  dB; con busqueda libre, el golpe saltaba de ventana (arrastre). Asi quedan en
  1,04 / 0,87 dB de dispersion.

| Medida (JVM, `StretchQualityTest`) | Fase 2.1 | Fase 2.2 |
|---|---|---|
| Fuga fuera de banda, 1,3x | -40,0 dB | -40,3 dB |
| Fuga fuera de banda, 0,8x | -41,8 dB | -42,1 dB |
| Intermodulacion 440+660, 1,3x | -38,8 dB | -39,8 dB |
| Desvio armonico, 0,8x | 0,01 dB rms | 0,01 dB rms |
| Dispersion de golpes, 1,3x | 0,21 dB | 1,04 dB |
| Dispersion de golpes, 0,8x | 2,28 dB | 0,87 dB |

| Musica real (60 s, `RealMusicProbe` + `audio_compare`) | 1,0x | 0,8x | 0,75x | 1,2x | 1,25x |
|---|---|---|---|---|---|
| Desafinado | 0 cents | 0 | 0 | 0 | 0 |
| Desviacion espectral | 0,00 dB | 0,68 | 0,90 | 0,44 | 0,55 |
| Brillo (>4 kHz vs 0,5-4 kHz) | -42,1 dB | -42,5 | -42,5 | -42,6 | -42,7 |
| Contraste de ataques | 1,78 | 1,91 | 1,88 | 1,83 | 1,81 |
| Rizado en la frecuencia de hop | -1,6 dB | -0,9 | -7,6 | -7,6 | -0,7 |
| Clics | 0 | 0 | 0 | 1 | 1 |
| Nivel | -20,3 dB | -20,6 | -20,7 | -20,6 | -20,6 |

- Rizado a la frecuencia de hop en señales de laboratorio: tono de 8 armonicos
  a 1,25x, de 84,3 a 10,2 dB; ruido blanco a 1,25x, de 31,1 a 1,6 dB.
- Coste: 1,7-1,9 % de un nucleo en escritorio (antes 0,9 %); 60 s de audio a
  0,8x tardan 1,1 s. Sigue de sobra para el movil.
- Herramientas nuevas (fuera de la suite): `tools/RealMusicProbe.java`,
  `tools/audio_compare.py`, `tools/audio_probe.py`.
- Publicado en gofile (HTTP 200): https://gofile.io/d/jEdx1IOD
  (`neuromix-ia-release.apk` md5 87b30d05..., `neuromix-ia-motores-release.apk`
  md5 99dcf680... y `neuromix-fuentes.zip` md5 1d33bf19...).
- **Pendiente:** escucha en el movil. Sin ADB no se puede instalar ni mirar el
  logcat; hasta que el usuario vuelva a casa esto esta medido, no escuchado.

### Segunda grabacion, esta vez en WAV (137,6 s)

El usuario repitio la prueba grabando en WAV (contenedor sin perdida) y
cambiando de pistas: ACIDO III de 0 a 51 s, cambio de pista, y Beso Al Aire de
62 a 137 s, con subidas y bajadas hasta +-20 %.

- Key lock: el croma de cada tramo comparado con el primero de su propia pista
  da 0,96-1,00 en ACIDO III y 0,87-0,99 en Beso, siempre con **giro de 0
  semitonos**. Ni una desafinacion, tambien en los extremos.
- Pico -4,5 dBFS: no hay recorte. Nivel estable por tramos (de -11,4 a -17,6
  dBFS) y ni un clic dentro de la musica; los 210 y 387 clics que salen entre
  los segundos 52 y 60 son el cambio de pista y el aviso de la app, no el motor.
- **De que build viene, resuelto por la banda de 4-12 kHz.** El detector de la
  linea de hop sobre la mezcla completa no separaba (6,6/7,7 dB aqui y 7,2/7,8 dB
  en la grabacion anterior, sin diferencia utilizable), porque el fondo musical
  ya tiene energia en esas frecuencias. Midiendo solo la envolvente de 4 a 12
  kHz, que es donde vive el rizado del motor, la separacion es clara:

  | senal | linea 57,34 Hz | linea 114,84 Hz |
  |---|---:|---:|
  | original sin estirar (1,0x) | 12,6 dB | 4,9 dB |
  | motor viejo, +20 % | 26,6 dB | 9,9 dB |
  | motor viejo, -20 % | 26,4 dB | 7,3 dB |
  | motor nuevo, +20 % | 9,0 dB | 8,2 dB |
  | motor nuevo, -20 % | 8,2 dB | 9,4 dB |

  El motor viejo deja una linea de 26,6 dB en el hop; el nuevo baja a 8-9 dB, por
  debajo de la que ya trae la propia musica sin estirar. La grabacion del usuario
  mide **5,9 dB en 57,34 Hz y 5,5 dB en 114,84 Hz**: perfil del motor nuevo, no
  del viejo. Coincide con lo que dijo (APK de las 09:10) y ahora esta medido, no
  solo declarado.
- **El WAV es solo el contenedor.** La grabacion es WAV de 96 kHz y 24 bits
  (137,6 s, 2 canales, pico -4,5 dBFS), pero las pistas que reproduce la app
  siguen siendo los mismos MP3 de 160 kbps: el codec sigue en la cadena igual
  que en la grabacion anterior.

### Hop de 192 frames: probado y descartado

Con solape del 87,5 % (hop 192, 4,4 ms) el rizado se iria a 229,7 Hz, mas
lejos del rango donde mas molesta. Se midio y no compensa:

| motor | linea 57,3 | 114,8 | 229,7 | ataques +20 % | ataques -20 % | coste |
|---|---:|---:|---:|---:|---:|---:|
| viejo (hop 768) | 26,6 | 9,9 | 8,1 | - | - | 1,1 % |
| nuevo (hop 384) | 9,0 | 8,2 | 8,0 | 1,83 | 1,91 | 1,8 % |
| hop 192 | 8,7 | 8,8 | 9,1 | 1,89 | 1,98 | 3,7 % |

Dobla el coste para 0,06 de contraste de ataques y no baja ninguna de las tres
lineas. Se queda el solape del 75 %.
- Para cerrarlo por oido se preparo un kit controlado (`tools/audio_scan.py`
  quedo en el repo como analizador): el mismo trozo de 20 s renderizado a 1,0x,
  +20 % y -20 % con el motor nuevo y con el viejo, todo a igual ganancia.
  Medido en ese par: el pico de rizado a +20 % baja 9,4 dB (de +1,8 a -7,6 dB),
  sin cambiar nivel, brillo ni ataques. Kit: https://gofile.io/d/BMZnz0Y1
  (HTTP 200, md5 616e3fa2...).
- **Lo que queda ya no es rizado.** Con el motor nuevo la modulacion a la
  frecuencia de hop esta por debajo de la de la propia musica, el tono no se
  mueve (0 cents) y no se anaden agudos. La aspereza que quede a +-20 % en
  pistas densas es el limite del WSOLA en el dominio del tiempo (empalmes cada
  8,7 ms y fase de cada parcial saltando en cada empalme) mas los artefactos del
  MP3 de 160 kbps de origen. Para bajarla de ahi hace falta un vocoder de fase
  con bloqueo de fase por pico (familia de elastique), que es el experimento
  2.3 y no un ajuste de constantes. La fase 3 del plan es otra cosa: los
  biquads del EQ y el filtro.
- **Pendiente:** la escucha del kit y la decision sobre el experimento 2.3.

### Version 1.2 - grabacion interna arreglada (BUG-14)

La segunda opinion sobre el motor fue prudente y coincidio en lo medido, pero
puso el dedo en la llaga de otra cosa: para escuchar y comparar hay que grabar,
y grabar era justo lo que fallaba. Se arreglo primero.

- `RecService` ponia el servicio en primer plano **despues** de pedir el
  proyector y sin tipo `mediaProjection`; en Android 14 eso no arranca el
  servicio y la app se cierra. Ahora va al reves, con el tipo declarado, y con
  un `MediaProjection.Callback` registrado antes de usarlo (Android 14 tambien
  lo exige).
- `stopCapture` es idempotente: puede llegar del boton, de `onDestroy` o del
  callback del sistema sin cerrar el WAV dos veces.
- El archivo se llama `neuromix-v<version>-<fecha>.wav`. Dos builds llamados
  1.1 fue exactamente lo que impidio saber que motor habia en una grabacion.
- Version subida a 1.2 (versionCode 3). Suite en verde, sin cambios en el motor.

### Primera grabacion hecha por la propia app (1.2, dispositiva real)

El usuario instalo la 1.2 y grabo directamente desde REC. El archivo
`neuromix-v1.2-20261202-120613.wav` es la salida del mezclador, sin pantalla ni
video de por medio:

- 299,54 s, 44,1 kHz, 16 bits, estereo real; pico -3,0 dBFS (ni recorte);
  intro en silencio digital exacto, asi que no entra microfono.
- Sin un corte dentro de la musica. Los dos unicos huecos: 20,16 s antes de
  pulsar play y 1,69 s entre pistas.
- Un tema con el fader movido: el tempo medido por autocorrelacion de flujo
  espectral da **121,4 BPM** (0 %), **145,6 BPM** (+19,9 %) y **96,9 BPM**
  (-20,2 %). Justo los extremos.
- Key lock en esos tres tramos, croma contra el tramo a 0 %: **1,000 / 0,976 /
  0,969, giro de 0 semitonos**. Ni un cent de transposicion.
- Rizado del motor en 4-12 kHz, por tramo: 57,34 Hz entre 4,2 y 11,1 dB y
  114,84 Hz entre 2,1 y 10,1 dB, sin relacion con el tempo (los valores altos
  salen igual a 0 %). En el motor viejo la linea de 57,34 Hz daba 26 dB fijos.
- Nivel estable dentro de 1,4 dB entre 0 %, +20 % y -20 %: el estirado no toca
  la ganancia. Cero clics en los tres tramos.

Es la primera vez que la cadena de medida no tiene codec de video: lo que mide
esto es el motor y la fuente MP3, nada mas. Con esto BUG-14 queda cerrado en
dispositivo.

### Version 1.3 - prototipo de vocoder de fase, medido y descartado por ahora

Antes de meter ~300 lineas de vocoder de fase en Java se hizo el prototipo en
Python (`tools/pv_probe.py`: ventana 2048, salto de sintesis segun el tempo,
bloqueo de fase por pico tipo Laroche-Dolson, reinicio de fase en los ataques)
y se midio lo mismo que al WSOLA sobre el mismo fragmento de 20 s.

| motor | rms | brillo | graves | ataques | riz 57,3 | riz 114,8 | desvio por tercio |
|---|---|---|---|---|---|---|---|
| original 1,00 | -20,5 | -41,7 | -7,6 | 1,81 | 11,1 | 5,4 | - |
| WSOLA 1,20 | -20,7 | -42,2 | -7,6 | 1,96 | 6,9 | 7,8 | media -0,01 (max +8,0, min -1,1) |
| vocoder 1,20 | -25,5 | -42,9 | -5,4 | 2,03 | 5,6 | 8,1 | media -4,8 (max +9,6, min -14,3) |
| WSOLA 0,80 | -20,7 | -42,3 | -7,4 | 1,94 | 6,9 | 9,8 | media -0,06 (max +7,0, min -1,0) |
| vocoder 0,80 | -22,9 | -42,0 | -7,7 | 1,92 | 7,8 | 8,1 | media -2,1 (max +8,7, min -17,6) |

Conclusion: el prototipo de vocoder **pierde 4,8 dB de media a 1,2x y hasta
14 dB en algunos tercios de octava** (cancion de parciales al solapar), y el
WSOLA se queda a 0,01 dB de la media del original. Un vocoder bien afinado no
tiene por que perder eso, pero afinarlo es otro proyecto: hay que decidir
ventana y salto por banda, sembrar la fase en los ataques sin borrar el ataque,
y aun asi cuesta mas CPU. No compensa para una diferencia que la escucha
describio como sutil. El experimento 2.3 queda aparcado con esta medida delante.

> Ojo: los numeros de esta tabla salieron con dos fallos en el prototipo (fase
> en unidades equivocadas y borde sin suelo de normalizacion). Valen como
> historia, no como medida. La medida buena esta en la seccion siguiente.

### Version 1.3 - el prototipo de vocoder tenia dos fallos (corregidos)

Al revisarlo para decidir si se portaba a Java aparecieron dos errores que
hacian que el vocoder pareciera mucho peor de lo que es:

1. **Fase en unidades equivocadas.** `expected` es el avance de fase por hop de
   *analisis*, no una frecuencia; al multiplicarlo por el hop de sintesis se
   giraba cada bin de mas. Ahora el avance se escala con `hs / HA`. Prueba de
   que quedo bien: pasando la senal a step = 1,00 la reconstruccion es exacta
   (correlacion 1,000 con el original, mismo rms).
2. **Borde sin suelo.** La ventana de Hann vale cero en los extremos y la
   division por `norm` amplificaba el error: picos de +48 dB en la primera y
   ultima muestra que, al normalizar el WAV, hundian el fichero entero 11 dB.
   Ahora `norm` tiene suelo de 1e-3 y los picos quedan en −0,8 dB como mucho.

Con el prototipo arreglado se midio otra vez sobre **dos pistas reales** (las
que subio el usuario para las pruebas), 10 s del tramo mas percusivo de cada
una, todo al mismo nivel (−20 dBFS):

| pista / motor | rms | pico | ataques | desvio por tercio de octava |
|---|---|---|---|---|
| 0942 original | −20,0 | −14,2 | 2,26 | — |
| 0942 WSOLA 0,80 | −20,0 | −13,9 | 2,36 | media −0,40 (min −0,98, max +0,17) |
| 0942 vocoder 0,80 | −20,0 | −11,4 | 2,37 | media −0,92 (min −3,15, max +2,51) |
| 0942 WSOLA 1,20 | −20,0 | −14,0 | 2,22 | media −0,27 (min −0,78, max +0,95) |
| 0942 vocoder 1,20 | −20,0 | −11,7 | 2,35 | media −1,36 (min −4,50, max +0,96) |
| 0731 original | −20,0 | −9,6 | 2,71 | — |
| 0731 WSOLA 0,80 | −20,0 | −9,2 | 1,93 | media −0,11 (min −0,85, max +0,61) |
| 0731 vocoder 0,80 | −20,0 | −8,4 | 1,93 | media −1,60 (min −8,65, max +1,96) |
| 0731 WSOLA 1,20 | −20,0 | −9,4 | 2,57 | media −0,01 (min −0,59, max +0,75) |
| 0731 vocoder 1,20 | −20,0 | −7,8 | 2,97 | media −1,51 (min −8,94, max +5,52) |

El vocoder ya no pierde 4,8 dB: pierde entre 0,9 y 1,6 dB de media, pero en la
pista percusiva se come **hasta 9 dB en un tercio de octava** (parciales que se
cancelan al solapar). El WSOLA se queda dentro de 0,4 dB en las dos.

Para decidir sin numeros se genera `tools/listen_kit.py`: corta el tramo, lo
pasa por el motor Java de verdad (`.nmx` + `RealMusicProbe`) y escribe
original / WSOLA / vocoder a ±20 %, todo al mismo nivel, con 20 ms de fundido.
El kit de estas dos pistas esta en `build/kit2` (13,7 MB).

### Version 1.3 - pista que no carga (BUG-16)

- Reintento de apertura del `MediaPlayer` (3 intentos, 250 y 500 ms) con
  `mp != player` para no gastar intentos con errores de un reproductor viejo.
  Al fallar, si el motor propio ya tiene el PCM, el deck cambia a el y suena.
- Aviso legible en vez del codigo `what/extra`; el codigo real va al registro.
- `SessionLog` nuevo: `files/logs/session.log`, rotado a 256 KB, y "EXPORTAR
  LOGS" lo añade al volcado. Sin ADB, el logcat era invisible.
- El reintento suelta solo el `MediaPlayer`; antes un `release()` completo
  borraba PCM, motor y cue, que es justo lo que no se debe perder.
- Version 1.3 (versionCode 4). Motor intacto: misma suite en verde.

### Version 1.4 - el PCM se normaliza a 44,1 kHz (BUG-17)

El motor abre un unico `AudioTrack` a 44100 Hz y `PcmTrack` avanzaba un frame
de la fuente por frame de salida. La cache, en cambio, se escribia a la
frecuencia nativa del decodificador (48 kHz en casi todo lo que viene de
video). Resultado: a tempo 0 la pista sonaba 8,8 % mas lenta y 1,5 semitonos
mas grave. El BPM salia bien porque `AudioAnalyzer` decodifica por su cuenta a
la frecuencia nativa; por eso el numero del deck cuadraba y el oido no.

- `Resample`: remuestreo polifasico a 44,1 kHz, sinc con ventana de Kaiser
  (60 dB), 2048 fases y 64/96/144 taps segun la entrada (48/96/192 kHz).
  Ruta rapida para los taps interiores y copia literal cuando ya son 44,1.
- `PcmDecoder` escribe siempre la cache a 44,1 kHz y lo pone en la cabecera;
  crea el remuestreador con el primer bloque de salida, no al anunciar el
  formato, para no caer en un 44,1 por defecto si el codec no lo anuncia.
- Prefijo de cache `pcm2-`: las caches de la 1.3 a 48 kHz se ignoran y la
  pista se vuelve a decodificar (una vez, con su barra de progreso).
- `ResampleTest` en la suite: duracion, nivel, continua, canales y rechazo de
  lo que queda por encima de la Nyquist de salida.

Medido con 30 s de una pista real a 48 kHz (la de 145,6 BPM), pasada por el
motor Java de verdad:

| version | duracion de 30 s de fuente | correlacion con el original a 44,1 |
|---|---|---|
| 1.3 (sin remuestrear) | 32,67 s | -0,01 (esta estirada) |
| 1.4 | 30,00 s | 0,98 (limitada por el filtro de la referencia) |

Espectro de la salida contra el PCM de 48 kHz original: dentro de +-0,4 dB de
100 Hz a 16 kHz. Un tono de 23,5 kHz en la entrada queda en -75 dBFS (antes
se plegaba a 18 kHz con -28 dB). Version 1.4 (versionCode 5).

### Version 1.4 - confirmado con una grabacion real

El usuario grabo la app con la 1.4 (214,09 s) sobre el MP3 original
("Algo mejor que hacer", 201,13 s, 48 kHz). La pista arranca 9,50 s dentro de
la grabacion y el desfase aguanta igual hasta el final: velocidad 1,00000.
Ocho tramos comparados muestra a muestra:

| comprobacion | resultado |
|---|---|
| correlacion de forma de onda | 0,995-0,997 |
| croma (tono) | 1,000 |
| nivel | 3,0 dB por debajo, constante en todo el tema |

Ese -3 dB es la ganancia del deck, no coloracion: si el remuestreo coloreara,
el desvio cambiaria entre graves y agudos y entre tramos, y no lo hace.
BUG-17 queda cerrado en dispositivo.

### Experimento 2.3 - cerrado: el vocoder no gana

> Nombre: esto es el experimento 2.3 (calidad del estirado de la fase 2). La
> fase 3 del motor son los biquads del EQ y el filtro, y no se ha tocado.

Escucha del kit (10 clips, mismo nivel) por el usuario:

- A 0,8x, 02 (WSOLA) y 03 (vocoder) suenan casi iguales.
- A 1,2x, 04 (WSOLA) suena mejor que 05 (vocoder).

Sumado a la medida (WSOLA dentro de 0,4 dB del original; vocoder 0,9-1,6 dB
de media y hasta 9 dB en un tercio de octava), no hay motivo para portar el
vocoder a Java. Experimento 2.3 cerrado con la medida y la escucha delante. El
ruido de empalme del WSOLA se queda como limite conocido de la tecnica; no se
persigue mas. El prototipo `tools/pv_probe.py` se queda como referencia, sin
entrar en la app.

### Documentacion: roadmap unico y aclaracion de fases

Se mezclaban tres numeraciones de fase (motor 0-4, `PLAN_AUTOMIX` 1-6 y las
fases de UI del README), y eso hizo que el cierre del vocoder se anotara como
"fase 3" cuando la fase 3 del plan son los biquads del EQ.

- Nuevo `replica/ROADMAP.md`: unica fuente de verdad del estado del motor, que
  falta por fase, que prueba cada una y el orden propuesto.
- El cierre del vocoder pasa a llamarse **experimento 2.3** en este archivo; la
  fase 3 (biquads) queda como pendiente y es lo siguiente.
- BUG-18: en modo motor el EQ, el filtro y el reverb no hacen nada, porque los
  `AudioEffect` cuelgan de la sesion del `MediaPlayer`. Es el motivo para hacer
  la fase 3 ya.
- BUG-19 (no es bug): los 3,0 dB de menos en la grabacion son la curva de
  energia constante del crossfader en el centro (`cos 45 = 0,7071`), no el
  remuestreo.
- `replica/ROADMAP.md`: corregido que audio focus y wake lock ya existen
  (`AudioSession`) y anotado el EQ muerto en modo motor.
- `AGENTS.md` apunta al roadmap para que ningun agente vuelva a inventarse la
  numeracion.

### Version 1.5 - Fase 3 cerrada: EQ, filtro y reverb dentro del motor

BUG-18 venia de la fase 1: con el motor propio encendido, el audio sale del
`AudioTrack` de `MixEngine` y el `MediaPlayer` esta en pausa, asi que los
`AudioEffect` de su sesion (`Equalizer`, `BassBoost`, `PresetReverb`) no
procesaban nada. Los tres botones de FX no sonaban: no hacian nada.

Lo que se escribio:

- `Biquad.java`: forma directa I con coeficientes RBJ (low shelf, high shelf,
  peaking, LP/HP de 12 dB/oct con Q). Estado por canal, `identity()` para el
  camino neutro y guarda de estabilidad: si un coeficiente sale del circulo
  unidad, el filtro vuelve a identidad en vez de dispararse.
- `DeckFx.java`: EQ de 3 bandas (estante 120 Hz, campana 1 kHz, estante 8 kHz),
  `BASS` (+8 dB en 100 Hz), preset del boton `EQ` (clasico +4/-3/+4, isolator
  +6/-6/+6), filtro LP con barrido 18 kHz -> 180 Hz y Q segun la resonancia de
  Ajustes, y reverb. Parametros volatiles y `generation`: los coeficientes se
  recalculan al principio del bloque solo si cambio algo.
- `SchroederReverb.java`: 4 combs (29,7 / 37,1 / 41,1 / 43,7 ms) + 2 allpass
  (5,0 / 1,7 ms), realimentacion 0,73, amortiguacion en el lazo y rampa de
  30 ms al encender/apagar para no chasquear.
- `PcmTrack.render`: ahora genera a un bufer crudo, aplica la cadena y despues
  la ganancia del deck (el fader tambien baja la cola del reverb). `seekMs` y
  `rewind` limpian filtros y cola.
- `DeckView`: `setEqBand`, `setFilter`, `setReverb`, `setFx`, `setEqTypeIndex` y
  `setFilterResonance` mueven la cadena real; al cargar PCM se copia el estado
  con `pushFx()`. Los `AudioEffect` de Android se quedan como plan B para
  cuando el deck cae al `MediaPlayer`.
- `AutomixController`: `resetTransitionFx()` al empezar y al acabar cada
  transicion, y tambien al detener. Antes el deck que salia se recargaba con el
  EQ/filtro/reverb de la transicion puestos.

Medida (`FxChainTest`, 27 casos, JVM):

- Cadena neutra: salida identica a la entrada bit a bit (ruido, 4096 frames).
- Bandas: +6 dB en graves a 30 Hz (±0,6), +6 dB en medios a 1 kHz (±0,5),
  -6 dB en agudos a 16 kHz (±0,8), sin tocar las otras bandas.
- Filtro cerrado (fuerza 1000, Q alta): 5 kHz por debajo de -18 dB y los 100 Hz
  intactos (realza menos de 3 dB por la resonancia, como un filtro de DJ).
- BASS: +8 dB a 30 Hz y nada a 4 kHz. Preset clasico e isolator en su curva.
- Reverb: deja cola, no se dispara, `reset()` la deja en silencio exacto y la
  senal mojada difiere de la seca.
- Parametros extremos (todo a tope, reverb, filtro cerrado): todo finito y
  acotado, sin NaN ni desbocarse.

Suite completa en verde: 35 casos de Automix, 27 de FX y el resto de tests JVM,
33 comprobaciones de artefactos/paridad, 100/100.

Limite honesto: sin ADB no se puede oir si cruje al mover el mando ni medir la
latencia percibida. Queda **sin verificar en dispositivo** hasta que el usuario
pruebe los tres botones con una pista sonando.

## Fase 3 verificada de oido y ajustes de la 1.6 (02/12)

La fase 3 se cerro el 01/12 con la cadena escrita y la suite en verde, pero sin
oirla. El usuario probo los tres botones en su movil (POCO X6 Pro 5G, ADB
inalambrico) y no notaba el BASS. Esta campana sirvio para medirlo, arreglarlo
y cerrar la fase de oido.

- Diagnostico por logcat: `DeckFx` gano una traza opcional (`TRACE`, tag
  `NeuroMixFx`) con RMS de entrada, salida, post-reverb y por banda. Con FX
  neutro `in == out == post` al decimo de dB; con BASS ON, +5/+6 dB reales.
  La traza queda apagada en el build de release.
- **Por que el BASS no se oia:** el movil estaba sacando por altavoz
  (`dumpsys media.audio_flinger`: `AUDIO_DEVICE_OUT_SPEAKER`) y el estante
  estaba en 100-120 Hz, por debajo de lo que ese altavoz reproduce. Ahora el
  boton hace un pico de +10 dB en 150 Hz (Q 0,75) mas un estante de +6 dB en
  80 Hz para cascos y equipo.
- **Reverb:** la cola moria en ~0,3 s porque el feedback (0,78) no daba para
  mas, asi que la rampa de apagado no se oia. Sube a 0,80 en marcha y a 0,93
  durante la cola, con la mezcla desvaneciendose a cero en 1,4 s. Medido en
  JVM tras apagar: -25 dB a 100 ms, -38 dB a 500 ms, -48 dB a 900 ms.
- Prueba con pista sintetica propia (ruido rosa + tonos de 60/100/180/1000 Hz,
  `nmx-test.wav`) para separar el FX del contenido y descartar distorsion: sin
  recorte duro, el `softClip` de salida solo actua por encima de 0,85.
- Verificacion de oido del usuario, con cascos y altavoz, en tres rondas:
  BASS con cuerpo claro, EQ aclara, REVERB deja cola; los tres juntos limpios,
  sin distorsion ni underruns.

Bugs encontrados y cerrados en la misma campana:

- **BUG-20:** OutOfMemoryError con pistas largas que no van a 44,1 kHz. El
  bufer de `Resample` se quedaba con la pista entera porque al principio la
  ventana del sinc colgaba por la izquierda y `emit` cortaba sin avanzar.
  Ahora se trata como ceros y `push` parte la entrada en trozos de 4096
  frames. `ResampleTest` pasa a 17 casos con un test de bufer acotado.
- **BUG-21:** el panel REC se quedaba en "INICIAR REC" con el servicio
  grabando; `syncRecState()` va en cada tick antes del guard. Ademas la
  cabecera del WAV se refresca cada 2 s y se parchea al cerrar.
- **BUG-22:** pulsar play antes de terminar el decode dejaba la pista sonando
  por el `MediaPlayer` (FX del sistema). Al acabar el decode se migra al motor
  con posicion, key lock, FX, tempo y ganancia.

Suites y builds de la 1.6 (versionCode 7):

| Prueba | Resultado |
|---|---|
| `AutomixLogicTest` | 35 casos |
| `MidiBleCodecTest` | 16 casos |
| `MixMathTest` | 24 casos |
| `PcmTrackTest` | 45 casos |
| `ResampleTest` | 17 casos |
| `TimeStretchTest` | 31 casos |
| `StretchQualityTest` | OK |
| `FxChainTest` | 30 casos |
| `contract_checks.py` | 33 comprobaciones |
| `parity.py` | 100/100 |

Artefactos: `neuromix-ia.apk`, `neuromix-ia-release.apk`,
`neuromix-ia-motores.apk` y `neuromix-ia-motores-release.apk` (en este
clean-room `motors/` no existe, asi que los dos ultimos son el APK simple).

- `neuromix-ia.apk` md5 `c4f33294...` -> https://gofile.io/d/rzV2AMEp
- `neuromix-ia-motores.apk` md5 `be5e0aac...` -> https://gofile.io/d/RMYDYX4D
- `neuromix-fuentes.zip` md5 `bbc25abf...` -> https://gofile.io/d/1wYBgoBh
- Los tres responden HTTP 200.

### 1.6 - BUG-23: el corte de ~0,1 s al relevar el MediaPlayer

- **BUG-23:** al migrar del `MediaPlayer` al motor se oia un corte seco. La
  migracion pausaba el reproductor a la vez que arrancaba el motor, y el motor
  no suena hasta pasado el bufer de salida: en medio quedaba silencio. En las
  transiciones aparecia a los ~6 s porque es cuando acaba de decodificar la
  pista entrante que se carga al arrancar la transicion.
- **Arreglo:** `handoverPlayerToEngine()` cruza las dos ganancias en seno y
  coseno y arranca el motor en la posicion que se esta oyendo, con las dos
  latencias: la del motor medida con `AudioTrack.getTimestamp` y la del
  `MediaPlayer` con `MediaPlayer.getTimestamp` (80 ms por defecto si el equipo
  no la da). Mientras dura el cruce, `applyGain` no pisa las dos curvas.
  `MixEngine.prime()` mantiene el `AudioTrack` lleno de silencio para que el
  arranque en frio no deje hueco.
- Log nuevo: `deck A migrado a motor en 4.819 s (motor 58 ms, player 132 ms)`.

Artefactos de esta revision (sin cambiar versionCode, encima de la 1.6):

- `neuromix-ia.apk` md5 `0e128f82...` -> https://gofile.io/d/y1YA3cr1
- `neuromix-ia-motores.apk` md5 `141a86d2...` -> https://gofile.io/d/OVg7u0Tl
- `neuromix-fuentes.zip` md5 `b82296a8...` -> https://gofile.io/d/tRIPqadS
- Los tres responden HTTP 200. Verificado de oido y por logcat en la revision 1.7
  (ver abajo): el usuario ya no oye el corte.

### 1.7 - BUG-23 cerrado por la via estructural (y nucleo DJ incluido)

- **Version:** 1.7, `versionCode` 8.
- **BUG-23, segunda capa.** El relevo corto seguia dependiendo de que el motor
  estuviera caliente en el momento del cambio. Ahora el Automix deja
  **decodificada en PCM** la pista siguiente 60 s antes del final
  (`Library.peek()` + `PcmDecoder.warm()`), de modo que el deck entrante
  arranca ya por el motor y no hay relevo que cruzar:
  - `PcmDecoder.decode()` sale en cuanto `readMeta()` ve la cache completa, con
    guarda `BUSY`/`DECODING` por fichero para no decodificar dos veces lo mismo.
  - `startDecode()` es sincrono cuando la cache ya existe (rama cache-hit llama
    a `onDecoded`), asi que cargar la pista no deja una ventana de `MediaPlayer`.
  - `DeckView.pcmReady()` + `AutomixController.Host.incomingReady()` evitan
    recargar el otro deck si ya tiene una pista distinta con PCM listo.
  - El calentado se dispara cuando `dur - pos <= max(40, startBeforeEnd + 60)`
    y se recuerda en `warmedLabel` para no repetirlo.
- **Relevo, cuando si toca** (pista no cacheada): el motor arranca con ganancia
  cero y espera a que el primer sample sea **audible de verdad**, medido con
  `AudioTrack.getTimestamp()` (`MixEngine.audibleFrame()`), no con la cabeza de
  reproduccion. Si hay rejilla se alinea al siguiente beat y el cruce dura
  ~12 ms (3 pasos de 4 ms, seno/coseno). La posicion de arranque se corrige con
  las dos latencias (motor y `MediaPlayer`, 80 ms de reserva).
- **Nucleo DJ opcional incluido.** Se commitea el paquete `com.neuromix.dj`
  (16 clases: `DjSession`, `PlanRunner`, `RulePlanner`, `PlanCodec`, `Json`,
  `Library` de fichas, `Camelot`, `Cue`, `SetPlan`...) y sus adaptadores
  `com.neuromix.ai.DjRuntime/DjCatalog/DjHostAdapter`. Es el cerebro que
  ejecuta planes en JSON por compas; **por defecto esta inerte**: solo actua si
  existe `files/dj/plan.json` o si se arranca con `dj_autoplan`. Sin plan, el
  Automix de siempre manda. Compila y arranca, pero **no esta verificado en
  dispositivo** mas alla del arranque.
- **Verificado en el movil (POCO X6 Pro 5G):** el usuario confirma de oido que
  **ya no hay corte** ni al cargar una pista nueva desde CLASSIC ni en la
  transicion del Automix. Logcat en las dos direcciones:
  `automix.beginTransition` -> `deck.play id=A/B prepared=true src=engine`, sin
  ninguna linea `relevo` ni `migrado a motor`.
- **Suites:** `AutomixLogicTest` 40/40 (incluye F01 calentado y F02 entrante
  listo), `FxChainTest` 30/30, resto 33/33, paridad 100/100.

Artefactos de la 1.7 (versionCode 8), HTTP 200 comprobado:

- `neuromix-ia.apk` md5 `44a8a420...` -> https://gofile.io/d/lfy2ncox
- `neuromix-ia-motores.apk` md5 `532c3dfc...` -> https://gofile.io/d/57GWWLIw
- `neuromix-fuentes.zip` md5 `aadf3a92...` -> https://gofile.io/d/f5Tl7Lzi

**Pendiente en el móvil:** instalar la 1.7 y confirmar que arranca con el núcleo
DJ inerte (sin `files/dj/plan.json`). BUG-23 en sí ya estaba verificado de oído
en el APK anterior; esta revisión solo añade el núcleo y sube versión.





### 1.8 - fuera el nucleo de Nexo, dentro el plus propio (03/12)

- **Version:** 1.8, `versionCode` 9.
- **Fuera `com.neuromix.dj`:** las 17 clases del nucleo y los 3 adaptadores
  (`DjRuntime`, `DjCatalog`, `DjHostAdapter`). Era la integracion con **Nexo**;
  NeuroMix no tiene cerebro propio, asi que sin `files/dj/plan.json` solo
  metia coste en el ticker. Copia intacta en `..\nexo-integracion\` (19 .java)
  para la otra app.
- **Ganchos quitados:** `DjRuntime` en `MainActivity`, `RulePlanner` y su rama
  `autoplan`, `AutomixController.beginPlannedTransition/setAutoTrigger`, los
  campos `autoTrigger`, `plannedDurationMs` y `pinnedIncoming`, el puente
  `deckAt/allTracks/trackById/loadTrackInto` y `AudioAnalyzer.cachedDurationSec`.
  El automix vuelve a su ruta unica (tick -> beginTransition -> cola).
- **Se queda, como plus sobre djay:**
  - **Camelot en el deck:** `Camelot.fromKey("A min") -> "8A"`; la linea del
    deck pasa a `-03:12 · 128.0 BPM · 8A · +0%`.
  - **Mapa de secciones en la onda:** `Sections` agrupa la energia por compas
    de 8 en 8 y etiqueta INTRO / GROOVE / BUILD / DROP / BREAK / OUTRO. La onda
    pinta una banda de color arriba y la seccion actual sale al principio de la
    linea de BPM.
  - **Cache:** la pasada profunda guarda `_bars` (un digito por compas) y
    `_deep` junto al BPM; `Library.load` la reengancha con
    `AudioAnalyzer.attachDeep`, asi que al reiniciar no se vuelve a decodificar.
  - **Hilo propio:** `deepExecutor` de un solo hilo, separado del de analisis,
    para que el BPM rapido y el PCM del deck no esperen.
- **build.ps1 -Debuggable:** variante de pruebas con `android:debuggable` para
  poder usar `run-as` al leer la cache PCM.
- **Suites:** `SectionsTest` nuevo (clasificacion + Camelot, 35 casos);
  `AutomixLogicTest` 40/40, `FxChainTest` 30/30, resto 33/33, paridad 100/100.
- **No verificado en dispositivo:** el `8A` en el deck y la banda de secciones
  hay que verlos en el movil; ADB seguia caido al cerrar la revision.

Artefactos de la 1.8 (versionCode 9), subidos y con HTTP 200:

- `neuromix-ia.apk` md5 `04edcbf6e7c9d82e5910f6185b3625bc`
  -> https://gofile.io/d/Sc6Mz2H2
- `neuromix-ia-motores.apk` md5 `c1097159da4d219d4ee11b2b2865ea75`
  -> https://gofile.io/d/8xk1kHv6
- `neuromix-fuentes.zip` (107 entradas de `git ls-files`) -> https://gofile.io/d/0uJLhqal
  El md5 del zip va en el mensaje del commit: si se escribe aqui, el propio zip
  cambia y el md5 deja de valer.

---

## 1.9 — buscador y filtros de biblioteca (versionCode 10)

Cierra el punto 3 de "lo que duele": BPM y tonalidad ya se calculaban al
analizar, faltaba la UI.

- `LibraryFilter` (clase pura, sin Android): `textMatch` pliega mayusculas y
  tildes (`corazon` encuentra `Corazón`), `bpmMatch` con tolerancia relativa
  (±4 / 8 / 16 % y un epsilon para el borde exacto) y `bpmLabel`.
- `Camelot.compatible(a, b)`: misma clave, relativa (mismo numero, otra letra) y
  vecinas ±1 con la rueda cerrada (12 <-> 1). `Camelot.number` para leer el
  numero; el texto se normaliza a mayusculas para aceptar `8a`.
- `Library`: `setViewFilter(query, reference, bpmStep, matchKey)`, `hasFilter()`
  y `matches()`; `sorted()` filtra antes de ordenar. La referencia es la pista
  del deck A o, si esta vacio, la de B.
- `MainActivity`: buscador `EditText` con `TextWatcher` (refresco por tecla, sin
  boton) y una fila propia de chips (`BPM`, `MATCH`, `TODO`, `FAV`, `RECIENTES`)
  dentro de un `HorizontalScrollView`; en la fila de acciones quedaban fuera de
  pantalla. `BPM` cicla apagado -> ±4 % -> ±8 % -> ±16 %; `MATCH` muestra la
  clave de referencia (`MATCH 7B`) y se ilumina al activarse. Si no hay
  referencia con BPM/tonalidad, los dos se apagan solos en vez de dejar la lista
  vacia.
- Las pistas sin analizar quedarian fuera de cualquier filtro de BPM/tono, asi
  que con un filtro puesto se analizan de fondo (`queueAnalysis` sobre el
  `executor`, un solo hilo, sin toasts) y la cabecera muestra `analizando N`. Si
  un archivo no se puede leer no se reintenta en bucle.
- Lista: cabecera `N de M canciones`, vacio `Nada coincide con la busqueda o el
  filtro` y la tonalidad de cada fila en Camelot (`KEY 7B`), igual que el deck.

Suites: `LibraryFilterTest` nuevo (38 casos: texto, tildes, bordes de BPM y
rueda Camelot), `SectionsTest` 35/35, `FxChainTest` 30/30, `AutomixLogicTest`
40/40, `contract_checks` 33/33 y paridad 100/100.

Verificado en emulador API 33 (no en el movil: ADB sigue sin dispositivo):

- Biblioteca con buscador y chips en pantalla; buscar `dri` deja `1 de 7`.
- `BPM ±4 %` con Drift (129,2) de referencia deja `1 de 5`; `±16 %` deja `2 de
  5` (entra Pulse, 123). El texto del chip cambia a `BPM ±4 %` / `BPM ±16 %`.
- La cabecera pasa por `analizando 3` y baja mientras corre el analisis de fondo.
- La 1.8, vista por fin en pantalla: linea del deck
  `GROOVE · -01:40 · 123.0 BPM · 7A · +0%` (volcado de `uiautomator`) y banda de
  secciones en la onda con el color exacto de GROOVE, `rgb(58,153,119)`, medido
  con `tools/colorhist.ps1`.
- **Sin verificar:** el toque real en `MATCH`. En esa sesion el deck no llego a
  cargar pista (MediaPlayer `-38` con WAV PCM 16 bits en el emulador, fallo del
  entorno); la rueda va cubierta por `LibraryFilterTest`.

Herramientas nuevas de verificacion (fuera del APK): `tools/colorhist.ps1`
(cuenta colores de una region de una captura) y `tools/sectionscan.ps1` (busca
los colores de seccion en la onda).

Artefactos de la 1.9 (versionCode 10), subidos y con HTTP 200:

- `neuromix-ia.apk` md5 `d67a2a82632048a982bf532310841534`
  -> https://gofile.io/d/NPBGAGAW
- `neuromix-ia-motores.apk` md5 `111bee4025f15d72c82bd2ccc99675ed`
  -> https://gofile.io/d/9fCczdz0
- `neuromix-fuentes.zip` (111 entradas de `git ls-files`): el md5 y el enlace
  van en el mensaje del commit. Si se escriben aqui, el propio zip cambia y el
  md5 deja de valer.


## 1.9.1 - biblioteca sin filas muertas (versionCode 11)

Probando la 1.9 en el movil real aparecieron dos filas sin nombre ni BPM. Al
tocarlas, el deck fallaba con `ENOENT`: eran pistas guardadas cuyo archivo ya no
estaba en el movil.

- `Library.remove(Track)`: saca la pista de canciones, cola e historial y avisa.
- `Library.load`: un nombre guardado en blanco cae al URI en vez de dejar la fila
  muda.
- `MainActivity.pruneMissingTracks()`: barrido de arranque en segundo plano que
  abre cada URI; las que responden `FileNotFoundException` se quitan y se guarda
  la biblioteca. Solo `FileNotFoundException` cuenta: permisos, codecs raros o
  archivos ocupados no borran nada.
- `DeckView.Host.onTrackMissing` + `MainActivity.dropIfGone`: si un deck no abre
  una pista, se comprueba el archivo y se quita en ese momento.

Verificado en movil real 2311DRK48G (Android 16, 1220x2712) con la 1.9.1
instalada encima de la 1.9:

- Al arrancar, la biblioteca pasa de 15 a 13 canciones y la cola de 10 a 9; las
  dos filas fantasma desaparecen.
- Tras la limpieza los decks siguen cargando (`decode A ok=true sec=243`) y los
  filtros responden.
- Buscador: `corazon` deja `2 de 13` (Corazón Herido y Junto a Tu Corazón).
- Filtros con referencia de 83 BPM / 7A: `MATCH 7A` deja `6 de 13` (5x7A + 1x7B);
  `BPM ±4 %` deja `1 de 13`, `±8 %` deja `2 de 13`, `±16 %` deja `3 de 13`;
  apagado vuelve a `13 Canciones`.
- **No verificado:** el borrado inmediato al tocar una pista muerta (haría
  falta borrar un archivo con la app abierta); el barrido de arranque ya cubre
  el mismo caso.

Suites en verde: MidiBle 16, MixMath 24, PcmTrack 45, Resample 17, TimeStretch
31, FxChain 30, Sections 35, LibraryFilter 38, AutomixLogic 40, contract 33/33 y
paridad 100/100.

Artefactos de la 1.9.1 (versionCode 11), subidos y con HTTP 200:

- `neuromix-ia.apk` md5 `83236402da63b3ae7590acc667c1ea99`
  -> https://gofile.io/d/R0MFMV01
- `neuromix-ia-motores.apk` md5 `0d52137333dc29c39766498830acda49`
  -> https://gofile.io/d/Y3kQ3GBg
- `neuromix-fuentes.zip` (111 archivos de `git ls-files`): el md5 y el enlace
  van en el mensaje del commit. Si se escriben aqui, el propio zip cambia y el
  md5 deja de valer.

## Documentación consolidada en tres archivos (03/12)

El estado estaba repartido en once `.md` y varios se contradecían (por ejemplo
`pending-features.md` seguía diciendo que no había buscador ni filtros). Se
quedan tres documentos de proyecto, sin perder contenido:

| Documento | Qué contiene |
|---|---|
| `replica/ROADMAP.md` | estado del motor, plan con casillas, ajustes inertes, verificación en dispositivo |
| `replica/build-log.md` | historia de versiones + anexos A (bugs), B (arquitectura), C (plan de pruebas), D (mapa del Automix) |
| `replica/djay-referencia.md` | comparativa técnica, gap visual, recon map y método de paridad |

Absorbidos y borrados: `bugs.md`, `architecture.md`, `test-plan.md`,
`recon.md`, `COMPARATIVA_DJAY.md`, `GAP_DJAY.md`, `parity.md`,
`pending-features.md`, `AUTOMIX_MAP.md` y `PLAN_AUTOMIX.md` (recuperables desde
git). Las skills `replica-*` llevan una nota para no volver a crear ficheros
sueltos. De paso se reparó la doble codificación UTF-8 del build-log, que se
arrastraba desde las primeras versiones (`transiciÃ³n` → `transición`).

`AGENTS.md` y `README.md` se quedan: son reglas y entrada del proyecto, no
estado.

Artefacto regenerado desde este commit: `neuromix-fuentes.zip`
-> https://gofile.io/d/yA7Thl58 (el md5 va en el mensaje del commit, por lo
mismo de siempre: escribirlo dentro cambia el zip).

---

## 2.0 — Fase 4: rejilla de beats, quantize, hot cues y loops (versionCode 12)

La fase que separa un reproductor de un deck. Todo se apoya en la posición
**audible**, no en la del búfer: `audibleSec()` ya existía para el Automix y
ahora también decide beat jump, cues, loops y sync. Antes de esto, un salto con
el motor propio caía hasta 40–60 ms antes de donde sonaba.

**Lo que se añadió**

- `BeatGrid` (Java puro): tempo + fase del primer beat, `quantize`,
  `secAtBeat`/`beatAt`, `jump`, `barAt`. 46 casos en `BeatGridTest`.
- `AudioAnalyzer`: el `Result` lleva `grid` y `beatOffset`; la caché pasa a
  `analysis_v2_*` y guarda `_beat` (float). Al leer de caché se reconstruyen
  rejilla, beats sintéticos y fase; `attachDeep` copia la rejilla aunque el
  resultado no venga de la pasada profunda.
- Fila nueva en `DeckView`: `−N · tamaño · +N · Q`. El tamaño (1/2/4/8/16) se
  cicla con el botón central. El quantize se enciende con un toque y la
  división (1/4, 1/2, 1 beat o 1 compás) se cambia manteniendo pulsado.
  Persistido en `neuromix_settings` (`beat_jump_size`, `beat_quantize`,
  `beat_quant_div_q`). `SET`, cues y bordes del loop cuantizan con esa división.
- Hot cues: `HotCues` (8 pads, `encode`/`decode`), 28 casos en `HotCuesTest`.
  Toque en un pad vacío guarda (cuantizado), en uno ocupado salta, mantener
  pulsado borra. Se guardan por URI en `neuromix_hotcues` y se recargan al
  cargar la pista.
- Loops por muestra: `PcmTrack.render()` trocea el bloque al llegar a
  `loopEnd` y continúa desde `loopStart`; `Wsola.render(out, offset, count,
  step)` permite leer desde un desplazamiento; `MixEngine.setLoop/clearLoop/
  hasLoop`. En `DeckView`, fila `IN · OUT · tamaño · LOOP`, auto-loop de
  1–32 beats desde el playhead, y persistencia de `loop_beats`. Con
  `MediaPlayer` (motor apagado) queda un plan B de polling a 20 ms.
- Un salto que deja el playhead fuera del loop traslada el bucle con él, como
  el reloop de djay.
- La onda pinta la zona del loop (tinte + dos líneas) y una marca por hot cue
  fijado; la rejilla de compases usa la fase del primer beat.
- `AutomixController.Host.audibleSec` y `syncBeats` por rejilla; `onSyncDeck`
  tenía la dirección invertida (ahora el otro deck es la referencia).

**Verificado en emulador API 33** (`Pulse 124`, 123 BPM, 100 s):

- Loop de 4 beats: `loop deck=A auto beats=4 in=0.0 out=1.95`; tras 4 s
  sonando, el playhead seguía dentro (`from=1.678`).
- Beat jump con loop activo: `beatjump … from=5.02 to=6.731` y el bucle se
  movió con el salto; el siguiente salto salió de dentro del nuevo bucle.
- Quantize apagado: `from=23.02 to=24.97` = exactamente 4 beats (1,951 s).
- Loop manual: `in=24.924` … `out=26.828` (4 beats).
- Quantize 1 compás: cue guardado en `10.144 s`, que es `0,389 + 5 × 1,951`
  (fase del primer beat + 5 compases exactos).
- La banda del loop en la onda aparece en `x 96–168` para el rango
  10,1–25,7 % y desaparece al apagar el loop (diff de píxeles).
- El estado `Q OFF` sobrevivió a cerrar y reabrir la app; el botón se puede
  leer por uiautomator (`Q 4B`, `Q 1`).
- En el emulador, `MediaPlayer` no abre el WAV de prueba (`what=-38`) y el deck
  cae al motor propio, que es justo el camino con loops por muestra.

**Verificado en móvil real** (Android 16, ADB inalámbrico), con Corazón Herido
(140,625 BPM) y Adoro (78,125 BPM):

- Rejilla: `deck.grid id=A src=analisis bpm=140.625 first=0.099` y luego
  `first=0.086` con la pasada profunda; Adoro `first=0.419` (antes se quedaba en
  `first=0.0`). El arreglo fue no aceptar caché sin rejilla y lanzar la pasada
  rápida primero, con `ensureDeep` detrás.
- Beat jump Q1 y Q4B con fases exactas sobre la rejilla; el long-press de `Q`
  cambia la división y sobrevive al reinicio.
- Hot cue cuantizado: `saved=6.563 q=true step=4.0 grid=0.419 raw=7.861`,
  o sea `0,419 + 8 beats × 0,768`.
- Loop auto de 4 beats: `loop deck=A auto beats=4 in=6.563 out=9.635`, la UI
  pasa a `LOOP ON`, el playhead da la vuelta y el tiempo restante retrocede.
- Loop manual: `loop deck=A in=0.182`, beat jumps Q2 hasta `4.108`, `OUT` →
  `loop deck=A in=0.182 out=4.108 active=true` (8 beats exactos).
- 8 hot cues por deck guardados y persistentes; recarga de pista al 2.º intento
  (`what=-38 intento 1/3` → `abierta al intento 2`).

**BUG nuevo y corregido en esta prueba (SYNC).** Con A=Corazón Herido (140,625)
y B=112,5 BPM, pulsar SYNC en B dejaba `deck.tempo id=B mul=1.25` seguido de
`mul=1.0`: el deck acababa en `+0%`. `onSyncDeck` ya fijaba el 125 % y después
`AutomixController.syncBeats` recalculaba `ratio = currentBpm(from) /
currentBpm(to)` con el BPM **ya corregido**, así que le salía ≈1,0 y lo revertía.
Ahora el porcentaje se calcula contra `baseBpm(to)` (y `phaseLock`/`tempoRamp`
hacen lo mismo); la corrección de fase usa el intervalo de beat de la pista
destino, no el ya acelerado. Cubierto por el caso `syncIsIdempotent` de
`AutomixLogicTest` (43 casos). En el móvil: B se queda en `+25%` (140,6 BPM) y la
fase baja de `0,399` a `0,001` beats (`seek=0.2125`) sin perder el tempo.

**No verificado:** el cruce del loop de oído (que no chasquee en la costura);
loop roll y loops guardados 1–8, que van con §3.4; los ajustes `adv_loop_*`,
`gen_cue` y `gen_loop`, que siguen inertes.

Suites en verde: MidiBle 16, MixMath 24, PcmTrack 54, Resample 17, TimeStretch
31, FxChain 30, Sections 35, BeatGrid 46, HotCues 28, LibraryFilter 38,
AutomixLogic 43, contract 33/33 y paridad 100/100.

Artefactos de la 2.0 (versionCode 12), subidos y con HTTP 200:

- `neuromix-ia.apk` md5 `85785b79c4a5f659f062590afbb1c5ef`
  -> https://gofile.io/d/soWblTB3
- `neuromix-ia-motores.apk` md5 `1bfa474a8df29b96462f97cc47eabdc0`
  -> https://gofile.io/d/jOeAhy2r
- `neuromix-fuentes.zip` (106 archivos, 135 entradas, generado desde `bbbd1d1`)
  md5 `a6aa194453056cd8cee543559fd72e1e`
  -> https://gofile.io/d/4SV3kI5K

---


## 2.1 — Fase 5: mono real, limitador y margen de salida (versionCode 13)

El master tenía tres ajustes de mentira. `Salida mono` solo guardaba el flag;
`Limitador` era `Math.min(0.9f, …)` sobre la ganancia del deck, o sea bajaba
todo a 0,9 de forma permanente y no domaba picos; y el margen de salida se
perdía al final del mismo cálculo.

**Lo que se añadió**

- `MixMath.toMono()`: media de L y R por frame sobre la mezcla ya sumada, así
  vale para uno o para los dos decks. Un frame `(L+R)/2` nunca pasa del mayor de
  los dos, de modo que el downmix no sube el pico que dejó el limitador.
- `MixMath.Limiter`: ataque instantáneo, umbral 0,98 y liberación exponencial de
  ~120 ms. Expone la reducción del último bloque (`reductionDb()`) y el pico de
  entrada (`peak()`); nunca es un compresor, solo baja lo justo cuando la suma de
  los decks, el margen o un boost del Automix se pasan de 0,98.
- `MixEngine`: el bus master procesa en este orden margen → limitador → mono, con
  `setMono`/`setLimiter`/`setOutputMargin` y log cada ~256 bloques:
  `engine.out mono= limiter= margin= peak= gr=`.
- `DeckView`: `targetGain()` deja de recortar a 0,9 y de meter el margen; el
  margen se empuja al motor y, en el camino `MediaPlayer` (que no tiene bus
  master), se aplica al volumen con tope 1 (`playerGain()`), también durante el
  relevo.
- Las etiquetas de `Limitador de Audio` y `Gain Automático` se pintaban con el
  default de `settingsToggle` (OFF) aunque el valor real fuera ON, y el primer
  toque las apagaba sin querer. Ahora se pintan con su valor guardado.
- `MixMathTest` pasa de 24 a 38 casos: downmix, umbral, reducción real,
  silencio y recuperación tras 0,5 s.

**Verificado en móvil real** (Android 16, ADB inalámbrico), con Corazón Herido:

- Mono: captura REC de la propia app (WAV 44,1 kHz estéreo) con `SALIDA MONO:
  ON` → 200 000 frames comparados, `maxDiff L-R = 0` y pico 32767. En el motor,
  `engine.out mono=true`.
- Limitador: +6 dB de margen y limitador ON → `engine.out margin=2.0
  peak=0.980 gr=-3.2dB`; el pico se queda en el umbral sin recorte duro.
- Margen: con el limitador OFF, +6 dB da `peak≈1.144` y «ninguno» `0.601` en el
  mismo pasaje, o sea el doble. Los siete índices llegan al motor
  (`margin=2.0/1.4/1.0/0.5/0.35/0.25/0.06`) y el pico cambia con cada uno; en la
  captura WAV con +6 dB el pico ya llega a 32767.
- Los tres ajustes se releen de `neuromix_settings` al reiniciar (`deck.out …
  limiter=true`, `mono=false`, `marginIdx=2 margin=1.0` tras forzar parada).

**No verificado:** el bombeo del limitador en drops continuos, que necesita
oído; y el +3/+6 dB por `MediaPlayer`, donde Android recorta a 1 (el boost real
solo existe por el motor, que es el camino normal).

Suites en verde: MidiBle 16, MixMath 38, PcmTrack 54, Resample 17, TimeStretch
31, FxChain 30, Sections 35, BeatGrid 46, HotCues 28, LibraryFilter 38,
AutomixLogic 43, contract 33/33 y paridad 100/100.

Artefactos de la 2.1 (versionCode 13), subidos y con HTTP 200:

- `neuromix-ia.apk` md5 `f04e495b53ff11bafea8ff186195c0d0`
  -> https://gofile.io/d/Ub0z3EmZ
- `neuromix-ia-motores.apk` md5 `b66d082e4041985ed49a851dda587de0`
  -> https://gofile.io/d/bRx0pgAo
- `neuromix-fuentes.zip` (111 archivos, 142 entradas, generado desde `c96bad3`)
  md5 `5417d43e136d1a2927f6a8b3cc44f96d`
  -> https://gofile.io/d/fXNCWdEs

Copia de los dos APK dentro del repo: `dist/2.1/` (mismos md5). Gofile caduca
los archivos gratuitos por inactividad, así que esta es la copia que sobrevive.
El código ya estaba en git; lo que faltaba era poder **compilarlo** sin Windows:
`./build.sh` y `./e2e/run_all.sh` son el equivalente bash de los `.ps1`, buscan
el SDK en `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `~/Android/Sdk` y
`~/Library/Android/sdk`, y se probaron en Git Bash. Los `.sh` van con `eol=lf`
en `.gitattributes` para que el clon en Linux no traiga CRLF.

---

## Anexo A — Registro de bugs

Solo se listan incidencias reproducidas. Las sospechas sin reproducir van al
final, en “A comprobar”.

### BUG-01 — `DETENER` a mitad de transición dejaba dos decks sonando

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

### BUG-02 — Layout visual lejos de djay (capturas del 30/11)

- **Severidad:** S2 (la consola no se parece al original y el crossfader queda fuera de pantalla).
- **Evidencia:** capturas del usuario (NeuroMix en verde vs. djay de referencia).
- **Fix (30/11):** `showMode()` monta los dos decks en una sola fila con `halfWidth()`
  en STARTER/CLASSIC; `DeckView.setCompact()` oculta carga/tempo/volumen y deja
  plato + transporte, con toque en el plato para cargar. `trackRow()` pasa a fila
  tipo canción (carátula con iniciales, título, BPM/duración, ⋮ con acciones);
  `showMode()` llama a `ensurePanels()` si aún no están construidos.
- **Estado:** corregido en código, compilado y firmado. **Sin prueba en dispositivo real.**

### BUG-03 — Cuerpo negro en AUTOMIX / BIBLIOTECA / FX / REC / AJUSTES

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

### BUG-04 — STARTER/CLASSIC con los decks en altura 0 tras el P0 visual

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

### BUG-05 — Crash al cambiar de modo (AUTOMIX → CLASSIC → STARTER y otras)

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

### BUG-06 — El Automix se paraba al terminar una canción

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

### A comprobar (no reportados como bugs)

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

### Resumen

- Reproducidos: 2 (S1, S2), corregidos: 2, abiertos S1: 0, abiertos S2: 0.
- Pruebas JVM: 31/31. Checks estáticos: 31/31. Paridad de features: 100/100.

### BUG-07 - Crash al tocar "Tipo de ecualizador", "Resonancia del filtro" y "Margen de salida"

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

### BUG-08 - Faltaba key lock: el tempo cambiaba el tono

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

### BUG-09 - `build.ps1 -WithMotors` reventaba si no existe `motors/`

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

### BUG-10 - El PCM decodificado sonaba a ruido blanco (big-endian vs little-endian)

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

### BUG-11 - La pista arrancaba sola al cargarla (y se "terminaba" en cadena)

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

### BUG-12 - El key lock dejaba un escalón al cambiar de tempo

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

### BUG-13 - El key lock dejaba un timbre metalico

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

### BUG-14 - Grabar la pantalla cerraba la app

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

### BUG-15 - El key lock dejaba un rizado metalico a la frecuencia de hop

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

### BUG-16 - Una pista no carga y el deck se queda mudo (aviso `(38/0)`)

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

### BUG-17 - A tempo 0 % la pista suena mas lenta y mas grave que el original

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

### BUG-18 - En modo motor, el EQ, el filtro y el reverb no hacen nada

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

### BUG-19 - La app suena 3,0 dB por debajo del original (no es un bug)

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

### BUG-20 - Crash con pistas largas que no van a 44,1 kHz (OutOfMemoryError)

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

### BUG-21 - El panel REC decía "INICIAR REC" con la grabación en marcha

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

### BUG-22 - Play durante la decodificación sonaba con el camino del MediaPlayer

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

### BUG-23 - Corte de ~0,1 s al pasar del MediaPlayer al motor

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


## Anexo B — Arquitectura y mapa de clases

Entrada: `replica/djay-referencia.md` + `replica/features.csv`.
Stack ya decidido por el proyecto: **Java 8 + Android Views programáticas +
MediaPlayer/AudioAnalyzer + SharedPreferences**. No se cambia para encajar en
un stack web; el clone necesita las funciones, no la arquitectura del original.

### 1. Stack

| capa | elección | por qué |
| --- | --- | --- |
| app | Java puro, `minSdk 24`, `targetSdk 35` | ya existe, sin Gradle ni Compose |
| UI | `LinearLayout`/`ScrollView`/`SeekBar` programáticos | consistente con lo construido |
| audio | `MediaPlayer` + `PlaybackParams` | motor propio intacto |
| análisis | `AudioAnalyzer` (`MediaCodec` → PCM) | on-device, sin servidores |
| tema | `Palette` (Monet API 31+ con fallback) | Material You dinámico |
| persistencia | `SharedPreferences` (`neuromix_library`) | suficiente para URIs + cola |
| build | `build.ps1` + `aapt2`/`d8`/`apksigner` | reproducible, ya validado |
| backend | **ninguno** | no hay cuentas, nube ni pagos; todo es local |

Una sola "base de datos": el archivo de preferencias. No hay microservicios.

### 2. Esquema (equivalente local)

No hay SQL en producción. `replica/schema.sql` documenta el modelo equivalente
por si algún día se exporta; la autorización es trivial: todos los datos son
del propio usuario en el dispositivo.

Reglas duras ya implementadas:
- URIs con `FLAG_GRANT_PERSISTABLE_URI_PERMISSION` tomadas en `onActivityResult`.
- `Track.equals()` por `uri.toString()` evita duplicados.
- `Library.next(excludeA, excludeB)` impide repetir la pista sonante.
- `history` acotado a 100 entradas; `recent` a 20.

### 3. API / contratos internos

No hay rutas HTTP ni endpoints privados. Los "contratos" son las interfaces
Java entre capas:

| contrato | qué hace | quién lo llama | entrada | salida | flujo |
| --- | --- | --- | --- | --- | --- |
| `DeckView.Host` | actividad, handler, paleta, cross, permisos | `DeckView` | — | servicios de Activity | S01/S03/S04 |
| `AutomixController.Host` | posición, BPM, energía, cross, load/play/pause | `AutomixController` | id A/B | estado y acciones | F01/F02/F03 |
| `Library.Listener` | notifica cambios de biblioteca/cola | `Library` | — | `onChange()` | F03 |
| `ACTION_OPEN_DOCUMENT` | selección de audio del usuario | `MainActivity` | `audio/*`, multiple | URIs | F01/F03 |
| `MidiControl.Host` | nota/CC MIDI → acción de deck | `MidiControl` | note, cc, valor | PLAY, SYNC, cross, tempo | S10 |

Sin webhooks, sin jobs remotos, sin APIs de terceros.

### 4. Lo que muerde

- **Permisos URI:** pueden caducar si el proveedor no concede persistencia;
  `ensureDecks()` debe degradar a "agrega pistas" sin crashear.
- **Concurrencia:** `AudioAnalyzer` corre en `executor` de un solo hilo; los
  resultados de UI se aplican con `handler.post`.
- **Timing:** `tick()` cada 80 ms compara `positionSec` contra
  `durationSec - startBeforeEnd`; si el análisis aún no está listo se usa
  `MediaPlayer.getDuration()`.
- **Ganancia:** `applyGain()` multiplica `userVolume * mixGain * autoGain`; los
  estilos deben restaurar `autoGain = 1f` al terminar.
- **Grabación (Fase 3):** sin `FOREGROUND_SERVICE` aún; hay que decidir si se
  graba solo mientras la app está visible o se añade el servicio.
- **MIDI:** `android.media.midi` depende del hardware; en Android 12+ hace falta
  `BLUETOOTH_CONNECT` para ver controladores BT. Sin dispositivo, la UI sigue
  siendo la única entrada.
- **Sin dispositivo de prueba:** toda validación es compilación + lógica.

### 5. Orden de construcción

1. **Vertical slice (hecho):** S01 + S05 + F01 → dos pistas, ANALIZAR,
   INICIAR, transición, `Última acción:`.
2. **Must (hecho):** decks, transporte, tempo, cross, sync, estilos,
   start/end, biblioteca/cola.
3. **Should (hecho):** S08 FX/Pads, S09 REC (parcial), S10 ajustes.
4. **Could (hecho parcial):** curvas de crossfader, rango de tempo y MIDI genérico;
   siguen pendientes estilos extra y duración máxima.
5. **Fixes:** los que salgan de `replica-test` / `replica-diff`.

Next step: `/replica-design`.


## Anexo C — Plan de pruebas

Adaptación del plan de `replica-test` a una app Android sin backend. No hay
servidor local, Playwright ni cuentas: la automatización cubre la **lógica del
Automix en JVM** (`e2e/AutomixLogicTest.java`) y los **contratos/artefactos**
(`e2e/contract_checks.py`). Lo demás queda como checklist manual en dispositivo.

Ejecución:

```powershell
.\e2e\run_all.ps1
```

### F01 — Iniciar Automix desde cero

- **F01-H1** (happy): BIBLIOTECA → agregar 2 canciones → AUTOMIX → `INICIAR`.
  Esperado: suena el deck A (o B si aleatorio), `UP NEXT` muestra la otra pista,
  `Última acción: AUTOMIX INICIADO · deck X`. **Automatizado** (arranque, tick).
- **F01-E1** (edge): 0 pistas en biblioteca → `INICIAR`. Esperado: mensaje
  “Agrega al menos 2 pistas…”, sin crash.
- **F01-E2** (edge): 1 sola pista → `INICIAR`. Esperado: mensaje, sin crash.
- **F01-E3** (edge): títulos con acentos, emoji y >80 caracteres → se listan,
  se guardan y no rompen la lista (scroll horizontal).
- **F01-E4** (edge): mover/borrar el archivo original (URI expirada) → error
  controlado, no cierre de la app.
- **F01-E5** (edge): doble toque rápido en `INICIAR` → estado coherente
  (inicia/detiene), sin dos timers activos.
- **F01-E6** (edge): enviar la app a segundo plano durante la transición →
  el `Handler` sigue, biblioteca se guarda en `onPause`.
- **F01-N1** (negative): denegar permiso de `ACTION_OPEN_DOCUMENT` → vuelve al
  modo anterior sin crash.

### F02 — Disparar transición manual

- **F02-H1**: cargar y analizar A y B → `TRANSICIÓN`. Esperado: cross A→B,
  `Deck B al mando`, pista A al historial. **Automatizado** (6 aserciones).
- **F02-E1**: un deck sin analizar → mensaje “Carga y analiza dos pistas”.
- **F02-E2**: crossfader en 0 o 100 → transición parte del extremo y termina
  en el opuesto. **Automatizado** (cross final = 100).
- **F02-E3**: estilo `FRENO` → baja el tempo del saliente y lo restaura al final.
- **F02-E4**: pulsar `DETENER` a mitad de transición → solo suena un deck y el
  cross vuelve al lado saliente. **Automatizado** (BUG-01, corregido).
- **F02-E5**: cambiar estilo durante la transición → no rompe; aplica en la
  siguiente.
- **F02-E6**: `REPETIR OFF` → tras la transición el automix se detiene.
  **Automatizado**.
- **F02-E7**: estilo `ALEATORIO` → elige uno de los nueve estilos reales y lo
  anuncia; nunca anuncia “ALEATORIO” como estilo efectivo. **Automatizado**.
- **F02-E8**: estilo `BACKSPIN` → baja el tempo del saliente a mitad y lo restaura
  al terminar. **Automatizado**.

### F03 — Preparar la siguiente pista (Up Next)

- **F03-H1**: `+COLA`, arrastrar dentro de `UP NEXT`, ver tarjeta en AUTOMIX
  y el mini-player fijo abajo.
- **F03-E1**: cola vacía → `prepareIncoming()` conserva la pista cargada.
- **F03-E2**: `ALEATORIO` elige la pista que ya suena → `next(excludeA,
  excludeB)` la evita.
- **F03-E3**: `REPETIR ON` encadena; `OFF` para tras una transición.
- **F03-E4**: reiniciar la app → biblioteca, cola, favoritos e historial
  vuelven desde `neuromix_library`.
- **F03-E5**: arrastrar un tema al extremo de la cola → se reordena sin índices
  negativos y se persiste.
- **F03-H2**: chips `TODO/FAV/RECIENTES` y menú `⋮` → filtran y ejecutan
  ANALIZAR/ALEATORIO/REPETIR/LIMPIAR sin saturar la pantalla.

### F04 — SYNC BPM, DROP, pads y rango

- **F04-H1**: `ANALIZAR` → `SYNC BPM` → `DROP`. Esperado: BPM de B igual al de
  A, salto al drop en ambos decks.
- **F04-E1**: BPM no fiable → “No se detectó BPM fiable.”
- **F04-E2**: rango `60–140`,sync 180 % → se limita a 140 %. **Automatizado**.
- **F04-E3**: `AUTO-SYNC OFF` → no toca el tempo. **Automatizado**.
- **F04-E4**: pad: primer toque guarda posición, segundo salta, mantener
  pulsado borra.
- **F04-E5**: cambiar `TEMPO:` mientras suena → SeekBar se re-mapea y conserva
  el porcentaje anterior.

### F05 — FX / Pads, REC y ajustes

- **F05-H1**: `BASS/EQ/REVERB` ON/OFF por deck; `REC` iniciar → aceptar captura
  → WAV en `Music/` + registro con marca de tiempo → `COPIAR LOG`; `AJUSTES`
  cambiar curva, rango y tope de canción.
- **F05-E1**: dispositivo sin `AudioEffect` → audio sigue sonando, sin crash.
- **F05-E4**: rechazar el permiso de `MediaProjection` → cae a registro de
  sesión, sin crash y con aviso.
- **F05-E5**: API < 29 → `REC` usa solo registro (sin botón de captura).
- **F05-E6**: detener la grabación con la app en segundo plano → el
  `ForegroundService` cierra la cabecera WAV y libera `AudioRecord`.
- **F05-E2**: `LIMPIAR HIST.` con historial vacío → no crash.
- **F05-E3**: curva `CORTE` con cross al 50 % → un deck enmudece al otro.
- **F05-N1**: portapapeles bloqueado por el sistema → mensaje, sin crash.

### F06 — Control MIDI genérico

- **F06-H1**: conectar controlador USB/BT → `MIDI conectado: …`; nota 44 →
  PLAY, CC1 → cross, CC74 → tempo.
- **F06-E1**: sin dispositivo → “Sin dispositivos MIDI…”; la pantalla táctil
  sigue funcionando.
- **F06-E2**: Android 12+ sin `BLUETOOTH_CONNECT` → solicitud de permiso; al
  concederlo se conecta.
- **F06-E3**: desconectar el controlador en caliente → “MIDI desconectado”.
- **F06-N1**: dispositivo con 0 puertos de salida → mensaje, sin crash.

### Checklist manual (requiere dispositivo)

- [ ] Instalar `neuromix-ia.apk` y conceder acceso a archivos de audio.
- [ ] Ver acentos Monet reales cambiando el wallpaper (fondo grafito fijo; ojo:
      `recreate()` corta la reproducción; ver “a comprobar” en `replica/build-log.md`).
- [ ] Comprobar safe area con notch y barra de gestos en BIBLIOTECA/AUTOMIX.
- [ ] Confirmar ANALIZAR sobre una pista real y precisión del BPM.
- [ ] Grabar una transición real con `REC` y reproducir el WAV resultante.
- [ ] Escuchar `BASS/EQ/REVERB` en un dispositivo que los soporte.
- [ ] Probar MIDI con un controlador genérico (USB OTG y Bluetooth).
- [ ] Rotar pantalla / volumes / notificaciones durante una transición.

### Resultado de la automatización

| Suite | Casos | Pass | Fail |
| --- | --- | --- | --- |
| `AutomixLogicTest` (JVM) | 22 | 22 | 0 |
| `contract_checks.py` (estático) | 31 | 31 | 0 |
| Paridad `parity.py` | 29 features | 100 % | — |

Cobertura manual: F01-E1..E6, F02-E1/E3/E5, F03-H1/H2/E1/E4/E5, F04-H1/E1/E4/E5,
F05-H1/E1/E2/E3/E4/E5/E6/N1 y F06 completo. Sin dispositivo no se marcan como pasados.


## Anexo D — Mapa del Automix original

Analizado desde `djay.ver.5.6.8.build.66492.apk` (solo lectura de manifiesto,
strings localizadas y símbolos; **no se copiaron recursos ni código**).

### 1. Cómo está montada la UI original

La interfaz no son layouts Android: es Qt Quick/QML compilado. Los nombres de
los QML que aparecen en los símbolos de `libdjayApp.so` describen la estructura:

| Zona | QML observado | Equivalente en NeuroMix |
|---|---|---|
| Modo Automix | `Mobile/ViewMode/ViewMode_automix.qml`, `..._portrait.qml`, `Desktop/ViewModes/Automix.qml` | Chip **AUTOMIX** (modo inicial) en `MainActivity` |
| Barra de decks | `Desktop/Bars/DecksBar/DecksBar_automix.qml` | Panel superior de decks / actions |
| Transporte | `Desktop/DeckDependent/Transport/Transport_automix.qml` | `PLAY`, `CUE`, `SYNC`, `DROP` en `DeckView` |
| Display | `Desktop/DeckDependent/Display/DisplayAutomix.qml` | `autoStatus` + `lastAction` |
| Cue Automix | `Desktop/DeckDependent/AutomixCueSection.qml` | Marcas inicio/fin en `WaveformView` |
| Onda con rangos | `UIElements/DJElements/OverviewWaveformWithAutomixRanges.qml` | `WaveformView.setMarkers()` |
| Opciones | `Popups/AutomixOptionsPopup.qml`, `Settings/AutomixOptionsView.qml` | Panel **AUTOMIX** con botones ciclo |
| Biblioteca | `MediaLibrary/UserAutomixView.qml` | (fase 2) cola / biblioteca |

Clases nativas detectadas: `ARAutomixController`, `ARAutomixMediaDelegate`,
`ARAutoLoadNextSongController`, `ARSongStructure` (`GetAnalyzedAutomixIO`,
`FindInputOutputRange`, `ValidateAutomixRange`), `DJAutomaticAutomixCrossfadeFX`,
`TransitionSettings` y los `DJ*CrossfadeFX` (EQ, Filter, Echo, Neural Mix,
Riser, Brake, Dissolve...).

### 2. Controles y acciones (de `Localizable.strings`)

#### Preferencias de transición
- `transitionStyleLabel` → **Transición**: Fade, Backspin, Echo, Brake, Random,
  Reverse, EQ, Filter, Automatic, Neural Mix, Dissolve, Riser.
- `transitionDurationLabel` → **Duración**: Automatic o Manual, en **segundos**
  o **compases** (`bars`).
- `transitionStartLabel1/2` → empezar la transición N **segundos antes del final**.
- `transitionUseStartEndPoints` → usar puntos de inicio/fin personalizados o
  elegidos automáticamente (`ARSongStructure`).
- `transitionAutoSync` → **Auto-Sync BPM**.
- `transitionTempoAdjustLabel` → Off / Sync / Sync + Tempo Blend / Automatic.
- `automixStartPoint` / `automixEndPoint` / `automixStartEnd` → **Start / End**.
- `automixMaxSongDuration` → tiempo máximo de reproducción.

#### Cola y reproducción
- `automixShuffle` (aleatorio), `automixRepeat` (repetir).
- `automixTriggerHeading` → **Song Range**.
- `Start Automix` / `Stop Automix`.
- `viewModeOneDeckAutomix` → vista de un deck para Automix.
- `AutomixViewModeHintTitle` → sugerencia de entrada al modo.
- `deckToolAutomixStartEnd` → herramienta de inicio/fin en cada deck.
- `automixWithExternalMixerModeCenterCrossfadeTitle` → el crossfader debe estar
  centrado con mixer externo.

#### Curva del crossfader
`crossfaderCurveLabel`: Lineal, Estándar (mid-linear), Corte, Energía constante,
Inmerso.

### 3. Traducción a nuestro código (sin binarios de terceros)

| Original | NeuroMix |
|---|---|
| `ARSongStructure.GetAnalyzedAutomixIO` | `AudioAnalyzer` + `analysis.dropSec` / `envelope` como puntos start/end aproximados |
| `ARAutomixController` | `AutomixController` (nuevo) con `start/stop/tick/beginTransition` |
| `DJAutomaticAutomixCrossfadeFX` | animación de crossfader con curva `smoothstep` |
| `DJ*CrossfadeFX` | estilos propios: FUNDIDO, EQ, FILTRO, ECO, DISUELVE, CRESCENDO, FRENO, BACKSPIN, REVERSE, ALEATORIO (MediaPlayer sin PCM invertido: reverse = scrubbing) |
| `transitionAutoSync` | `setTempo(incoming, target/base*100)` limitado al rango elegido (70–130 por defecto) |
| `transitionTempoAdjust` | modos OFF / SYNC / SYNC+FUSIÓN / AUTO |
| `transitionDuration` | automático = `60000/BPM * beats`; manual = segundos o compases |
| `automixMaxSongDuration` | botón `MAX CANCIÓN`: sin límite / 3 / 4 / 5 / 6 min, persistido |
| `viewModeOneDeckAutomix` | AUTOMIX dedicado: Now Playing + Up Next; decks colapsados tras `ABRIR DECKS` |
| `transitionStartLabel` | disparo cuando `position >= min(duración - offset, tope)` |
| crossfader curve | `applyGain()` con `cos/sin` (energía constante) |
| `OverviewWaveformWithAutomixRanges` | marcas de inicio/fin/transición en `WaveformView` |
| `Start/Stop Automix` | botón **INICIAR / DETENER** en el panel AUTOMIX |

### 4. Lógica que replicamos

1. Elegir deck activo según crossfader.
2. El deck entrante se lleva a su punto de inicio y se sincroniza si procede.
3. Se compensa su ganancia con `energía_activa / energía_entrante`.
4. Al llegar a `duración - offset`, arranca la transición:
   - crossfader con curva según estilo,
   - ganancias modeladas (EQ/Filtro/Eco/Crescendo/Freno),
   - tempo del entrante ajustado al BPM objetivo.
5. Al terminar, se intercambian los decks; el saliente vuelve a su inicio.
6. `repeat` encadena; `stop` detiene y limpia ganancias.

Todo esto está implementado en Java puro con Views programáticas. No se usa
ningún `.so`, `.dex`, `resources.arsc` ni lógica del APK analizado.

