# Plan por fases — Automix perfecto (NeuroMix)

## Objetivo
Hacer que el Automix funcione como el de djay: transiciones suaves, sincronización real de BPM y beat, compatibilidad armónica, y preparación automática de la siguiente pista.

## Estado actual (lo que ya funciona)
- ✅ Reproducción básica (play/pause/seek)
- ✅ Análisis de BPM (FFT + detección de picos)
- ✅ Onda de audio (envelope visual)
- ✅ Automix con transiciones (crossfade, EQ, filtro, eco, disuelve, crescendo, freno, backspin, reverse)
- ✅ Crossfader con curvas
- ✅ Tempo (pitch/speed)
- ✅ Puntos de inicio/final automáticos
- ✅ Preparación de pista entrante
- ✅ Shuffle / Repeat / Auto-sync
- ✅ Beat grid + onset/HPSS (FASE 1) y phase locking (FASE 5)
- ✅ Sync real a nivel de beat (FASE 2)
- ✅ Key detection (FASE 3)
- ✅ EQ 3 bandas / filtro / reverb reales en transición (FASE 4)
- ✅ Intro/outro + puntos start/end inteligentes (FASE 6)
- ✅ Caché de análisis + ticker 120 ms (FASE 7)
- ✅ Recuperación al final de pista (BUG-06): si la transición no llegó a
  dispararse, el deck recarga y arranca la siguiente pista solo.

## Lo que falta para "perfecto"
- ⏳ Verificación en dispositivo real de las 7 fases + BUG-06 (sin emulador:
  VT-x off; se valida por ADB Wi-Fi + dumpsys + OCR cuando hay dispositivo).

## Limitaciones REALMENTE imposibles en Android (no incluidas)
- ❌ Pre-cueing real (salida a auriculares separada) — Android no soporta múltiples salidas de audio simultáneas.
- ❌ Latencia ultrabaja (< 10ms) — Android tiene latencia inherente (20-50ms).
- **Estas NO son fundamentales para el automix.** El automix no necesita pre-cueing ni latencia ultrabaja.

---

## FASE 1: Beat grid + detección de onset (prioridad máxima)
**Objetivo**: Detectar beats individuales en cada pista, no solo el BPM global.

### Tareas
1. Implementar detección de onset (golpes) en `AudioAnalyzer.java`:
   - Usar spectral flux (diferencia de energía entre frames).
   - Detectar picos locales en el flux.
   - Calcular intervalos entre onsets → estimar beat grid.
2. Guardar beat grid en `Track.analysis` (array de tiempos de beat).
3. Calcular BPM a partir del beat grid (más preciso que FFT global).
4. Calcular "fase" del beat (posición dentro del compás).

### Archivos a modificar
- `AudioAnalyzer.java`: añadir `onsetDetect()`, `beatGrid()`, `bpmFromBeats()`.
- `Track.java`: añadir `List<Double> beats`, `double beatPhase`.
- `DeckView.java`: usar beat grid para sync.

### Verificación
- Test unitario: `AutomixLogicTest` con beat grid sintético.
- Verificar en dispositivo real que el BPM es más preciso.

### Pedazo: 1 (solo AudioAnalyzer + Track)

---

## FASE 2: Sync real (sincronización de dos pistas)
**Objetivo**: Sincronizar dos pistas automáticamente a nivel de beat.

### Tareas
1. Implementar `syncBeats(from, to)` en `AutomixController`:
   - Calcular offset de fase entre los dos beat grids.
   - Ajustar tempo del deck entrante para que los beats coincidan.
   - Ajustar posición de reproducción para alinear el primer beat.
2. Implementar phase locking: mantener los beats sincronizados durante la transición.
3. Añadir "SYNC" button funcional en `DeckView` (ya existe, pero solo ajusta tempo).

### Archivos a modificar
- `AutomixController.java`: añadir `syncBeats()`, `phaseLock()`.
- `DeckView.java`: conectar SYNC button a `syncBeats()`.

### Verificación
- Test: dos pistas con BPM diferente → sync las alinea.
- Verificar en dispositivo real que los beats coinciden.

### Pedazo: 2 (solo AutomixController + DeckView)

---

## FASE 3: Key detection (tonalidad)
**Objetivo**: Detectar la tonalidad de cada pista para compatibilidad armónica.

### Tareas
1. Implementar cromagrama (12 tonos) en `AudioAnalyzer.java`:
   - FFT → mapear frecuencias a 12 clases de pitch (chroma).
   - Sumar energía por clase de pitch.
   - Normalizar y comparar con plantillas de tonalidad (mayor/menor).
2. Guardar tonalidad en `Track.analysis.key` (ej: "C maj", "A min").
3. Implementar compatibilidad armónica en `AutomixController`:
   - Preferir pistas con tonalidad compatible (ciclo de quintas).
   - Ajustar pitch/tempo si es necesario (pitch shifting).

### Archivos a modificar
- `AudioAnalyzer.java`: añadir `chroma()`, `detectKey()`.
- `Track.java`: usar `key` existente.
- `AutomixController.java`: añadir `keyCompatible()`, `preferCompatibleTrack()`.

### Verificación
- Test: pista en C maj → detecta "C maj".
- Verificar en dispositivo real con pistas conocidas.

### Pedazo: 3 (solo AudioAnalyzer + Track + AutomixController)

---

## FASE 4: Transiciones reales (EQ, filtro, reverb)
**Objetivo**: Hacer que los estilos de transición usen EQ de 3 bandas, filtro real y reverb.

### Tareas
1. Implementar EQ de 3 bandas en `DeckView.java`:
   - Usar `Equalizer` de Android con bandas low/mid/high.
   - Ajustar ganancia por banda durante la transición.
2. Implementar filtro real (low-pass/high-pass) usando `BassBoost` + `Virtualizer` o `PresetReverb`.
3. Implementar reverb real usando `PresetReverb`.
4. Conectar estilos de transición a estos efectos:
   - FUNDIDO: crossfade simple.
   - EQ: baja el ecualizador del deck saliente.
   - FILTRO: corte progresivo del saliente.
   - ECO: reverb + crossfade.
   - etc.

### Archivos a modificar
- `DeckView.java`: añadir `setEqBand()`, `setFilter()`, `setReverb()`.
- `AutomixController.java`: conectar estilos a efectos reales.

### Verificación
- Test: transición con estilo EQ → se escucha el cambio de ecualizador.
- Verificar en dispositivo real.

### Pedazo: 4 (solo DeckView + AutomixController)

---

## FASE 5: Phase locking (mantener sync durante la transición)
**Objetivo**: Mantener los beats sincronizados durante toda la transición.

### Tareas
1. Implementar phase locking en `AutomixController`:
   - Durante la transición, ajustar el tempo del deck entrante para que los beats coincidan.
   - Usar el beat grid para calcular el offset de fase.
   - Corregir el tempo en tiempo real (no solo al inicio).
2. Implementar "tempo ramp": cambio gradual del tempo del deck saliente al entrante.

### Archivos a modificar
- `AutomixController.java`: añadir `phaseLock()`, `tempoRamp()`.
- `DeckView.java`: conectar tempo a phase locking.

### Verificación
- Test: dos pistas con BPM diferente → sync las mantiene sincronizadas.
- Verificar en dispositivo real.

### Pedazo: 5 (solo AutomixController + DeckView)

---

## FASE 6: Puntos de inicio/final inteligentes
**Objetivo**: Detectar automáticamente los mejores puntos de inicio y final para la transición.

### Tareas
1. Implementar detección de intro/outro en `AudioAnalyzer.java`:
   - Detectar silencio al inicio (punto de inicio).
   - Detectar silencio al final (punto de final).
   - Detectar cambios de energía (breakdowns, drops).
2. Usar estos puntos en `AutomixController` para `startPoint()` y `endPoint()`.
3. Permitir ajuste manual (slider) además del automático.

### Archivos a modificar
- `AudioAnalyzer.java`: añadir `detectIntro()`, `detectOutro()`, `detectBreakdown()`.
- `AutomixController.java`: usar puntos inteligentes.

### Verificación
- Test: pista con intro de 4 beats → startPoint = 4 beats.
- Verificar en dispositivo real.

### Pedazo: 6 (solo AudioAnalyzer + AutomixController)

---

## FASE 7: Análisis en tiempo real optimizado
**Objetivo**: Reducir el uso de CPU durante el análisis.

### Tareas
1. Optimizar FFT (usar radix-2, reducir tamaño de buffer).
2. Usar threads dedicados para análisis (ya tenemos ExecutorService).
3. Cachear resultados de análisis en SharedPreferences.
4. Reducir la frecuencia de actualización de la onda (de 60fps a 30fps).

### Archivos a modificar
- `AudioAnalyzer.java`: optimizar FFT.
- `MainActivity.java`: reducir frecuencia de ticker.

### Verificación
- Medir uso de CPU antes/después.
- Verificar que el análisis sigue siendo preciso.

### Pedazo: 7 (solo AudioAnalyzer + MainActivity)

---

## Resumen: 7 fases, 7 pedazos

| Fase | Nombre | Archivos | Prioridad | Dificultad |
|---|---|---|---|---|
| 1 | Beat grid + onset | AudioAnalyzer, Track, DeckView | 🔴 Máxima | Media |
| 2 | Sync real | AutomixController, DeckView | 🔴 Máxima | Media |
| 3 | Key detection | AudioAnalyzer, Track, AutomixController | 🟠 Alta | Media |
| 4 | Transiciones reales | DeckView, AutomixController | 🟠 Alta | Alta |
| 5 | Phase locking | AutomixController, DeckView | 🟡 Media | Media |
| 6 | Puntos inteligentes | AudioAnalyzer, AutomixController | 🟡 Media | Baja |
| 7 | Análisis optimizado | AudioAnalyzer, MainActivity | 🟢 Baja | Baja |

## Orden de implementación recomendado
1. **FASE 1** → base para todo.
2. **FASE 2** → sync real (usa beat grid de FASE 1).
3. **FASE 4** → transiciones reales (usa sync de FASE 2).
4. **FASE 3** → key detection (independiente, puede ir en paralelo).
5. **FASE 5** → phase locking (usa sync de FASE 2).
6. **FASE 6** → puntos inteligentes (usa onset de FASE 1).
7. **FASE 7** → optimización (último, no bloquea nada).

## Archivos clave
- `AudioAnalyzer.java` — análisis de audio (BPM, beats, key, intro/outro)
- `AutomixController.java` — lógica del automix
- `DeckView.java` — decks (EQ, filtro, reverb, sync)
- `Track.java` — datos de la pista (BPM, beats, key, etc.)
- `MainActivity.java` — UI y conexión entre componentes

## Tests
- `e2e/AutomixLogicTest.java` — tests de lógica del automix
- `e2e/contract_checks.py` — tests de contratos

## Referencia: Mixxx (mixxxdj/mixxx)
- Mixxx es un software de DJ open source (GPL v2) para Windows/Linux/macOS, escrito en C++/Qt.
- **NO podemos copiar código directamente** (GPL v2), pero podemos usar sus algoritmos como referencia.
- Mixxx usa plugins VAMP para:
  - **Beat detection**: Queen Mary Tempo/Beat Tracker, SoundTouch Beats.
  - **Key detection**: Queen Mary Key Detector, KeyFinder.
  - **Silence detection**: Intro/outro detection.
- Estos algoritmos están bien documentados y son la base de djay también.
- **Esto aligera el trabajo** porque ya sabemos qué algoritmos usar y cómo funcionan.

## Notas
- Todo debe ser Java puro + Android APIs.
- No usar librerías externas de audio (solo Android SDK).
- Mantener la compatibilidad con API 24+.
- El automix debe funcionar con MediaPlayer (no requiere motores de djay).
- Cada fase es un pedazo independiente que se puede implementar y verificar por separado.
- Usar Mixxx como referencia de algoritmos, NO copiar código.