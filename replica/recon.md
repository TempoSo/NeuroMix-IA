# Recon map: djay (Android) → NeuroMix IA

Scope: flujo DJ completo que ya existe (Automix + biblioteca/cola) más lo que
falta para cerrar el APK (FX/Pads, REC y pantalla de ajustes).
For: uso personal, app propia `com.neuromix.ai` (clean-room).
Date: 2026-11-29

## Sources

| # | source | URL | notes |
| --- | --- | --- | --- |
| 1 | store listing (djay free) | https://play.google.com/store/apps/details?id=com.algoriddim.djay_free | descripción pública, capturas, versión 5.6.8 |
| 2 | sitio del fabricante | https://www.algoriddim.com/djay-android | posicionamiento y características públicas |
| 3 | APK de referencia (entregado por el usuario) | local: `djay.ver.5.6.8.build.66492.apk` | solo manifiesto, strings localizadas y símbolos ya leídos antes de adoptar esta skill; **no se vuelve a descompilar** |
| 4 | mapa propio ya escrito | `AUTOMIX_MAP.md` | traducción de comportamiento a código propio |

> Nota de alcance: las skills de este pack no leen código privado, ni saltan
> paywalls ni copian assets. Todo lo que sigue es observación de comportamiento
> y diseño propio.

## Core loop

Cargar música, analizarla en el dispositivo y dejar que el Automix encadene pistas
con transiciones sincronizadas, con una cola que decides tú.

## Screens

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

## Flows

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

## Components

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

## Inferred data model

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
       evidence: S07 y AUTOMIX_MAP.md
       confidence: high
```

Relationships: `Library 1-n Track`; `Track 1-1 AnalysisResult`;
`AutomixController 1-2 DeckView`; `DeckView 1-1 Track`.

## Feature matrix

See `features.csv`. Must: 11, should: 9, could: 5, skip: 5.

## Out of scope (cannot or should not be cloned)

- Catálogo musical, Beatport/Apple Music y cualquier contenido licenciado.
- Efectos Neural Mix y modelos propietarios del original (sin source ni API pública).
- Premium, licencias, compras in-app y saltos de paywall.
- Red social, nube, perfiles y datos que pertenecen al fabricante.
- Logo, Tipografía, textos y recursos visuales del original: se reemplazan por propios.
- Controladores MIDI específicos y sus mapas propietarios; solo se acepta un
  mapa genérico de notas/CC con `android.media.midi` (sin dispositivo de prueba).

## Size

Screens 10 (10 implementadas, REC parcial), flows 6, entities 5.
Hard parts: análisis de audio en `MediaCodec`, transiciones con tempo/gain,
persistencia de URIs, grabación sin Service de primer plano, curvas de crossfader.
Size: **M** (el core ya existe; falta cerrar FX/REC/ajustes y pulir).

Next step: `/replica-architect`.
