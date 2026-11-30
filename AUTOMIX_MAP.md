# Mapa del Automix original → implementación propia

Analizado desde `djay.ver.5.6.8.build.66492.apk` (solo lectura de manifiesto,
strings localizadas y símbolos; **no se copiaron recursos ni código**).

## 1. Cómo está montada la UI original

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

## 2. Controles y acciones (de `Localizable.strings`)

### Preferencias de transición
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

### Cola y reproducción
- `automixShuffle` (aleatorio), `automixRepeat` (repetir).
- `automixTriggerHeading` → **Song Range**.
- `Start Automix` / `Stop Automix`.
- `viewModeOneDeckAutomix` → vista de un deck para Automix.
- `AutomixViewModeHintTitle` → sugerencia de entrada al modo.
- `deckToolAutomixStartEnd` → herramienta de inicio/fin en cada deck.
- `automixWithExternalMixerModeCenterCrossfadeTitle` → el crossfader debe estar
  centrado con mixer externo.

### Curva del crossfader
`crossfaderCurveLabel`: Lineal, Estándar (mid-linear), Corte, Energía constante,
Inmerso.

## 3. Traducción a nuestro código (sin binarios de terceros)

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

## 4. Lógica que replicamos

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
