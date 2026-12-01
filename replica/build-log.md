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
| Comparativa djay 5.6.8 (01/12) | 2026-12-01 | done | An�lisis del APK (solo s�mbolos y arquitectura, sin copiar nada): motor `libdjayApp` (82,8 MB) con secuenciador y reloj de beats, �lastique de zplane, FX de Sugar Bytes Turnado, modelos TFLite de BPM/cortes y separador de stems. Documento `replica/COMPARATIVA_DJAY.md` con tablas funci�n por funci�n y ajuste por ajuste, m�s roadmap P0/P1/P2. |
| Key lock real (01/12) | 2026-12-01 | done | `applyTempo()` pasa de vari-speed a time-stretch: `setSpeed(mul)` + `setPitch(1.0)`. Bot�n `KEY ON/OFF` por deck y ajuste `snd_keylock`. Pendiente de escuchar en dispositivo. |
| BUG-07 crash de ajustes (01/12) | 2026-12-01 | fixed | `snd_eq`, `snd_filter` y `snd_output_margin` se guardaban con `putInt` y se le�an con `getString`. Ahora todo va por �ndice (`getInt`), con `setEqTypeIndex` y `setOutputMarginIndex`. |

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
