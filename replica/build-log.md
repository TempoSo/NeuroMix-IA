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
