# Build log â NeuroMix IA

| Screen | Fecha | Estado | Falta / difÃ­cil |
| --- | --- | --- | --- |
| S01 AUTOMIX (modo dedicado) | 2026-11-29 | done | Now Playing + Up Next; decks tras `ABRIR DECKS` |
| S02 BIBLIOTECA / UP NEXT | 2026-11-29 | done | Chips de filtro, menÃº `â®`, drag real en la cola y mini-player fijo |
| S03 STARTER | 2026-11-29 | done | â |
| S04 CLASSIC | 2026-11-29 | done | Onda por energÃ­a, rejilla de compases y carÃ¡tula generada |
| S05 Mesa / crossfader | 2026-11-29 | done | Curva configurable aÃ±adida en Fase 3 |
| S06 ASISTENTE IA | 2026-11-29 | done | Estados breves; detalle en REC |
| S07 Opciones de transiciÃ³n | 2026-11-29 | done | 10 estilos + tope de canciÃ³n persistido |
| S08 FX / Pads | 2026-11-29 | done | Efectos nativos pueden no estar disponibles en algunos dispositivos |
| S09 REC | 2026-11-29 | done | WAV real con `MediaProjection` en API 29+; solo registro en versiones anteriores |
| S10 Ajustes | 2026-11-29 | done | Fases 4 y 6: tempo, curva, MIDI y tope de canciÃ³n persistidos |

| S01âS10 (revisiÃ³n visual 30/11) | 2026-11-30 | done | Decks lado a lado en STARTER/CLASSIC (crossfader siempre visible), filas de canciÃ³n estilo djay con carÃ¡tula/BPM/duraciÃ³n/â®, mini-player fijo y paneles reconstruidos con guardia `ensurePanels()`. |
| P0 visual vs djay (30/11) | 2026-11-30 | done | Plato con artista/tÃ­tulo/tiempo restante, BPM decimal + `% pitch`, SYNC/SET por deck, onda coloreada con nÃºmeros de compÃ¡s, pestaÃ±as `1 \| Mix \| 2` y franja `FX Â· FUNDIDO Â· CROSSFADER Â· FX` con `MEZCLAR AHORA`. Verificado por OCR y `dumpsys` en mÃ³vil. |
| P1 biblioteca/ajustes (30/11) | 2026-11-30 | done | PestaÃ±as `Listas / Canciones / Biblioteca / Cola / Historia`, artista + KEY por fila, contador `N Canciones Â· duraciÃ³n Â· en cola`, selector `ORDEN: Predeterminado/TÃ­tulo/BPM/Recientes` persistido, y bloque `SONIDO Â· Mi djay` con Volumen Principal, Pre-Cueing y Salida Split (aproximaciÃ³n de ganancia: Android tiene una sola salida). Verificado por OCR en mÃ³vil. |
| P2 ajustes completos (30/11) | 2026-11-30 | done | Secciones `General / Sonido / Automix / Biblioteca / Avanzado / MIDI` sin "Mi djay" (es cuenta), con selectores en ciclo y toggles persistentes, Volumen Principal/Pre-Cue/Split, MIDI conectable. Mapeado por OCR contra djay real. Verificado en mÃ³vil. |
| BPM guardado (30/11) | 2026-11-30 | done | Al analizar pistas, el BPM se guarda en `SharedPreferences` con clave `saved_bpm`. No se reinicia al limpiar cola ni al cerrar la app. Verificado en compilaciÃ³n + dispositivo real. |
| BUG-05 crash de modos (30/11) | 2026-11-30 | fixed | `detach(deckA/deckB)` antes de re-add en `showMode()`. 6 secuencias verificadas vivas, 0 excepciones. |
| BUG-06 Automix parado al fin de pista (30/11) | 2026-11-30 | fixed | `beginTransition()` sin exigir `decksReady()` (la transiciÃ³n no se perdÃ­a si el anÃ¡lisis tardaba); `AutomixController.onTrackEnded()` recarga y arranca la siguiente pista (o detiene si no hay cola); `DeckView` con `prepared/pendingPlay/pendingSeek` para no perder `play()`/`seek()` durante `prepareAsync()`. 9 checks F06 en JVM. Pendiente de verificaciÃ³n en dispositivo. |
| Comparativa djay 5.6.8 (01/12) | 2026-12-01 | done | Análisis del APK (solo símbolos y arquitectura, sin copiar nada): motor `libdjayApp` (82,8 MB) con secuenciador y reloj de beats, élastique de zplane, FX de Sugar Bytes Turnado, modelos TFLite de BPM/cortes y separador de stems. Documento `replica/COMPARATIVA_DJAY.md` con tablas función por función y ajuste por ajuste, más roadmap P0/P1/P2. |
| Key lock real (01/12) | 2026-12-01 | done | `applyTempo()` pasa de vari-speed a time-stretch: `setSpeed(mul)` + `setPitch(1.0)`. Botón `KEY ON/OFF` por deck y ajuste `snd_keylock`. Pendiente de escuchar en dispositivo. |
| BUG-07 crash de ajustes (01/12) | 2026-12-01 | fixed | `snd_eq`, `snd_filter` y `snd_output_margin` se guardaban con `putInt` y se leían con `getString`. Ahora todo va por índice (`getInt`), con `setEqTypeIndex` y `setOutputMarginIndex`. |

## Notas

- Todo escrito desde cero en Java puro; sin cÃ³digo, assets ni textos del original.
- `features.csv` actualizado: must 11/11 yes, should 11/11 yes,
  could 5/5 yes; paridad de features 100/100.
- Fase 4: `DeckView.setTempoRange`, `AutomixController.setTempoRange`,
  `MidiControl` (API pÃºblica `android.media.midi`) y `neuromix_settings`.
- Fase 5: tema grafito, insets (notch/gestos), mini-player, biblioteca con
  chips/overflow y drag, onda por energÃ­a, rejilla y carÃ¡tula generada.
- Fase 6: `RecService` (captura del UID al WAV), estilos BACKSPIN / REVERSE /
  ALEATORIO y tope de canciÃ³n de 3/4/5/6 min persistido.
- Sin dispositivo de prueba: validaciÃ³n = javac + firma + zipalign + arnÃ©s JVM.
  MIDI, AudioEffect, BPM real y la captura WAV quedan sujetos al hardware real.
- Bug corregido: `stop()` a mitad de transiciÃ³n dejaba dos decks sonando
  (BUG-01, S2). RegresiÃ³n cubierta por `e2e/AutomixLogicTest.java`.
- QA visual (reporte descrito, sin imagen): los decks completos ya solo se
  montan en STARTER/CLASSIC; FX/REC/AJUSTES muestran su panel + mini-player y
  `ABRIR DECKS COMPLETOS`. PÃ¡rrafos con `matchWidth()` y sin ellipsize para
  que nada se corte; botones con mÃ¡s padding; `addPanel()` da altura mÃ­nima a
  AUTOMIX/BIBLIOTECA. `setDropMark` recibe segundos y la onda normaliza el rango.
- Suite: 31/31 casos JVM, 31/31 checks estÃ¡ticos, paridad 100 %.

- Auditoría del APK de djay 5.6.8 con apktool 3.0.3 + jadx 1.5.7 + radare2 6.2.6
  en sandbox fuera del repo: 3.317 clases Java (44 propias), 33.396 símbolos
  nativos (32.424 demanglados), 444 unidades QML AOT. Se documenta en
  `COMPARATIVA_DJAY.md` §8 con tabla de 24 huecos verificados.
- `AudioSession.java` + `AudioRelay.java`: foco de audio, wake lock, pausa al
  desenchufar auriculares y notificación `MediaStyle` con pausa/parar. Cuatro
  features nuevas en `features.csv` (30 -> 34), paridad sigue 100/100.
- `build.ps1`: `-WithMotors` sin `motors/` ya no rompe (BUG-09). Suite: 31/31 JVM,
  33/33 checks, paridad 100/100.

- Huecos de "pegamento" cerrados con cuatro clases nuevas, cada una con su
  equivalente en djay (ver `COMPARATIVA_DJAY.md` §8.9):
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
- `pending-features.md`: corregido que audio focus y wake lock ya existen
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