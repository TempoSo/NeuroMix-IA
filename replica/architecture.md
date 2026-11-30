# Arquitectura: NeuroMix IA (adaptación clean-room)

Entrada: `replica/recon.md` + `replica/features.csv`.
Stack ya decidido por el proyecto: **Java 8 + Android Views programáticas +
MediaPlayer/AudioAnalyzer + SharedPreferences**. No se cambia para encajar en
un stack web; el clone necesita las funciones, no la arquitectura del original.

## 1. Stack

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

## 2. Esquema (equivalente local)

No hay SQL en producción. `replica/schema.sql` documenta el modelo equivalente
por si algún día se exporta; la autorización es trivial: todos los datos son
del propio usuario en el dispositivo.

Reglas duras ya implementadas:
- URIs con `FLAG_GRANT_PERSISTABLE_URI_PERMISSION` tomadas en `onActivityResult`.
- `Track.equals()` por `uri.toString()` evita duplicados.
- `Library.next(excludeA, excludeB)` impide repetir la pista sonante.
- `history` acotado a 100 entradas; `recent` a 20.

## 3. API / contratos internos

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

## 4. Lo que muerde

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

## 5. Orden de construcción

1. **Vertical slice (hecho):** S01 + S05 + F01 → dos pistas, ANALIZAR,
   INICIAR, transición, `Última acción:`.
2. **Must (hecho):** decks, transporte, tempo, cross, sync, estilos,
   start/end, biblioteca/cola.
3. **Should (hecho):** S08 FX/Pads, S09 REC (parcial), S10 ajustes.
4. **Could (hecho parcial):** curvas de crossfader, rango de tempo y MIDI genérico;
   siguen pendientes estilos extra y duración máxima.
5. **Fixes:** los que salgan de `replica-test` / `replica-diff`.

Next step: `/replica-design`.
