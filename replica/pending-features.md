# Features pendientes (sin implementar aún)

Estos settings/botones **guardan su valor** en `SharedPreferences` (no crashean)
pero aún no tienen función real porque la feature subyacente no existe.
Se conectarán cuando se implemente la feature correspondiente.

## General — Carga de canciones
- `gen_start_play` — Iniciar reproducción al cargar
- `gen_reset_eq` — Restablecer EQ, FX, tempo al cargar
- `gen_reset_neural` — Restablecer controles de Neural Mix
- `gen_protect_disk` — Proteger disco activo
- `gen_cue` — Ir a Cue Point al cargar
- `gen_loop` — Activar loop al cargar

## General — Modo del Sync
- `gen_sync_type` — Tipo de sincronización (Golpes+BPM / Solo BPM)
- `gen_sync_interval` — Intervalo de sincronización (1/4 tiempos)
- `gen_keep_sync` — Mantener sync tras pausa/scratch/salto de cue
- `gen_sync_on_load` — Mantener sync al cargar la canción
- `gen_reset_tempo` — Restablecer tempo al desactivar sync

## General — Control de tempo
- `gen_tempo_range` — Rango de tempo (4/6/8/10/16/25/50/75%) — parcialmente cableado (tempoRangeIndex)
- `gen_invert_slider` — ✅ CABLEADO (Invertir slider)

## General — Reproducir/Pausa
- `gen_play_delay` — ✅ CABLEADO (Retraso de reproducción)
- `gen_pause_delay` — ✅ CABLEADO (Retraso de pausa)

## General — Crossfader FX
- `gen_xfade_autoplay` — Reproducción automática al mover el crossfader
- `gen_xfade_sync` — Modo de sincronización (Desactivado/Sync/Sync+Mezcla)

## Sonido — Mixer
- `snd_xfade_curve` — ✅ CABLEADO (Crossfader curva)
- `snd_line_curve` — ✅ CABLEADO (Linefader curva)
- `snd_eq` — ✅ CABLEADO (Tipo de ecualizador)
- `snd_filter` — ✅ CABLEADO (Resonancia del filtro)
- `snd_fx_route` — ✅ CABLEADO (Ruta FX)

## Sonido — Volumen
- `snd_autogain` — ✅ CABLEADO (Gain Automático)
- `snd_unlink_gain` — ✅ CABLEADO (Desvincular ganancia)

## Sonido — Salida de Audio
- `snd_mono` — ✅ CABLEADO (Salida mono)
- `snd_limiter` — ✅ CABLEADO (Limitador de Audio)
- `snd_output_margin` — ✅ CABLEADO (Margen de salida)

## Automix — Mix
- `am_transition` — ✅ CABLEADO (Transición)
- `am_duration_mode` — ✅ CABLEADO (Duración)
- `am_duration_bars` — Duración (barras) — guardado pero no aplicado al controller
- `am_tempo` — ✅ CABLEADO (Ajustar tempo)

## Automix — Área de reproducción
- `am_max_time` — ✅ CABLEADO (Tiempo máximo)
- Punto de inicio / Punto final — automáticos, sin setting UI
- Usar punto de inicio y punto final si están disponibles — sin setting UI

## Automix — Reproducción
- `am_shuffle` — ✅ CABLEADO (Usar orden aleatorio)
- `am_repeat` — ✅ CABLEADO (Repetir)

## Biblioteca — Análisis BPM
- `lib_bpm_range` — Rango de análisis BPM
- `lib_tempo_change` — Detección de cambio de tempo

## Biblioteca — Tonalidad
- `lib_key_match` — Match de tonalidad (Difuso/Exacto)
- `lib_key_format` — Formato de clave (C maj, etc.)
- `lib_key_sort` — Ordenar por (Similitud, etc.)
- `lib_key_colors` — Mostrar teclas en diferentes colores

## Biblioteca — Queue
- `lib_queue_remove_played` — Eliminar canciones de la Queue cuando se reproduzcan

## Avanzado — Cue Points y Bucles
- `adv_autoplay_cue` — Auto-play al activar el cue point
- `adv_save_loop` — Guardar bucle activo al establecer cue point
- `adv_fix_start_cue` — Fijar el Start CUE al comienzo del bucle
- `adv_disable_loop_on_jump` — Desactivar el bucle al saltar fuera del bucle
- `adv_loop_quantize` — Siempre cuantiza los bucles al beat

## Avanzado — Grabando
- `adv_rec_format` — Formato de grabación (AAC/WAV)

## Avanzado — Pre-Cueing
- `adv_precue_auto` — Selección automática de pre-cueing

## Dispositivos MIDI
- `midi_cut_mode` — Modo Cut del Crossfader
- `midi_invert` — ✅ CABLEADO (Invertir Crossfader)
- `midi_bt_connect` — Conectar controlador Bluetooth MIDI

## Infraestructura faltante (features completas por implementar)
- Cue Points (8-16 por deck, SET, saltar, loops)
- Loops (saved loops, beat-quantized)
- Grabación (ya existe RecService, falta cablear formato AAC/WAV)
- Pre-Cueing real (limitado por Android single output)
- Neural Mix (separación de stems — requiere modelos propietarios)
- Bluetooth MIDI (conexión de controladores)
- Búsqueda en carpeta aislada (MediaStore)
- Botón eliminar canción de biblioteca
- Delays de play/pausa con flechas ± y edición manual de compases/segundos
- Transiciones reales con crossfader FX (autoplay, modo sync)

## Notas
- Los settings sin infraestructura guardan su valor en `neuromix_settings`
  (SharedPreferences) para que, cuando se implemente la feature, el valor
  ya esté disponible.
- No crashean: los toggles usan `settingsToggle()` que solo persiste el boolean.
- Los `settingsOption()` sin onClick override solo persisten el índice.
- Para cablear uno nuevo: añadir onClick override que lea el valor y aplique
  la función, siguiendo el patrón de los ya cableados.