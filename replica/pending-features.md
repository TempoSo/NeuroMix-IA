# Features pendientes (sin implementar aún)

Estado honesto: qué ajuste tiene función real y qué ajuste solo guarda su valor.
Los que solo guardan **no crashean**, pero tampoco hacen nada.

Referencia completa de qué hace cada uno en djay: `replica/COMPARATIVA_DJAY.md`.
Estado de las fases del motor: `replica/ROADMAP.md`.

---

## Cableado de verdad (funciona)

| Clave | Ajuste |
|---|---|
| `tempo_range` | Rango de tempo |
| `gen_invert_slider` | Invertir slider |
| `gen_play_delay` | Retraso de reproducción |
| `gen_pause_delay` | Retraso de pausa |
| `snd_line_curve` | Linefader curva |
| `snd_eq` | Tipo de ecualizador (parcial: no hay kill real; ya actúa en modo motor desde 1.5) |
| `snd_filter` | Resonancia del filtro (ya actúa en modo motor desde 1.5) |
| `snd_fx_route` | Ruta FX (guardado; los FX de Android no son pre/post) |
| `snd_autogain` | Gain Automático |
| `snd_limiter` | Limitador (es un clamp a 0.9, no un limitador real) |
| `snd_output_margin` | Margen de salida (solo los negativos tienen efecto) |
| `snd_keylock` | **Key lock: tempo cambia, tono no** (nuevo) |
| `am_transition` | Transición de Automix (10 estilos reales) |
| `am_duration_mode` | Duración de la transición |
| `am_tempo` | Ajustar tempo |
| `am_shuffle` | Orden aleatorio |
| `am_repeat` | Repetir |
| `am_max_time` | Tiempo máximo de reproducción |
| `lib_queue_remove` | Eliminar de la cola al reproducir |
| `midi_invert` | Invertir Crossfader |

---

## Guardado, sin efecto (falta la feature)

### General → Carga de canciones
- `gen_start_play` — Iniciar reproducción al cargar
- `gen_reset_eq` — Restablecer EQ, FX, tempo al cargar
- `gen_reset_neural` — Restablecer controles de Neural Mix (no hay stems)
- `gen_protect_disk` — Proteger disco activo
- `gen_cue` — Ir a Cue Point al cargar
- `gen_loop` — Activar loop al cargar (no hay loops)

### General → Modo del sync
- `gen_sync_type` — Tipo de sincronización (Golpes+BPM / Solo BPM)
- `gen_sync_interval` — Intervalo de sincronización (1 beat / 1 compás)
- `gen_keep_sync` — Mantener sync tras pausa, scratch o salto de cue
- `gen_sync_on_load` — Mantener sync al cargar la canción
- `gen_reset_tempo` — Restablecer tempo al desactivar sync

### General → Crossfader FX
- `gen_xfade_autoplay` — Reproducción automática al mover el crossfader
- `gen_xfade_sync` — Modo de sincronización del Crossfader FX
- Crossfader FX (Echo, Filter, Tremolo, Sweep, Riser, Neural Mix) — **no existe**

### Sonido
- `snd_xfade_curve` — el botón cicla 5 curvas, el motor solo tiene 3
- `snd_unlink_gain` — Desvincular ganancia (solo afecta al flag de UI)
- `snd_mono` — Salida mono: **imposible con `MediaPlayer`** (no permite downmix ni rutear L/R)

### Automix
- `am_duration_bars` — Duración en compases: solo cambia desde el panel Automix
- `am_transition` índices 10–13 — colapsan a ALEATORIO (el motor tiene 10 estilos, el desplegable ofrece 14)

### Biblioteca
- `lib_bpm_range` — Rango de BPM
- `lib_tempo_change` — Detección de cambio de tempo
- `lib_key_match` — Match de tonalidad (Exact / Fuzzy)
- `lib_key_format` — Formato de tonalidad
- `lib_sort` — Ordenar por
- `lib_key_colors` — Mostrar teclas en colores

### Avanzado
- `adv_cue_autoplay` — Auto-play al activar el cue point
- `adv_loop_save` — Guardar bucle activo al establecer cue (no hay loops)
- `adv_loop_start` — Fijar el Start CUE al comienzo del bucle (no hay loops)
- `adv_loop_exit` — Desactivar el bucle al saltar fuera (no hay loops)
- `adv_loop_quantize` — Siempre cuantiza los bucles al beat (no hay loops)
- `adv_rec_format` — Formato de grabación: **siempre WAV** 44,1 kHz / 16 bit / estéreo
- `adv_precue_auto` — Pre-Cueing automático: no hay bus de cue (Android no da 2 salidas)

### MIDI
- `midi_cut` — Modo Cut del Crossfader: el mapa es fijo y no lo consulta
- Bluetooth MIDI — no hay emparejamiento desde la app; depende del sistema

---

## Features que no existen y no son un ajuste

Estas son las que de verdad separan a NeuroMix de djay. Todas están en el roadmap
P0/P1/P2 de `replica/COMPARATIVA_DJAY.md`.

- **Loops** (auto, manual, grid, guardados 1–8, bounce)
- **Hot cues múltiples** (djay tiene 16 por deck; aquí 1)
- **Beat jump / slip mode / scratch**
- **Edición de BPM y beatgrid**
- **VU meters** por canal y master
- **Buscador de biblioteca** (no hay ningún `EditText`)
- **Borrar canción de la biblioteca**
- **Filtros y orden por BPM / tonalidad** (los datos ya se calculan, falta la UI)
- **Match armónico** por rueda de quintas
- **Fabrica de FX propia** (hoy son 3 toggles de sistema que en modo motor no
  actúan, BUG-18; los biquads son la fase 3 del motor)
- **MIDI learn y perfiles**
- **Tema claro y multi-idioma**

---

## Regla para este archivo

Si un ajuste pasa a tener función real, se mueve a la tabla de arriba y se borra de aquí.
Si aparece una feature nueva, se documenta aquí antes de decir que está hecha.
