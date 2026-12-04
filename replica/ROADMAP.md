# Roadmap único de NeuroMix

**Este archivo es la única fuente de verdad del estado y del plan.** Solo hay
otros dos documentos de proyecto:

- `replica/build-log.md` — historia: qué se hizo, qué se midió y anexos técnicos
  (registro de bugs, mapa de clases y plan de pruebas).
- `replica/djay-referencia.md` — qué hace djay, gap visual y cómo se mide la
  paridad.

Regla: si algo cambia de estado, se cambia **aquí primero** y luego se cuenta en
el build-log.

---

## 1. Por qué nos liamos con los números de fase

Hay tres numeraciones distintas y ninguna estaba centralizada:

| Esquema | Qué numera |
|---|---|
| **Motor 0–5** | la cadena de audio (decodificar, mezclar, tempo, FX, reloj, master) |
| **Automix** | análisis musical: beatgrid, sync, tonalidad, transiciones (cerrado) |
| **Fases de UI** | pantallas de la app |

**Desde la 1.0, "fase N" a secas significa motor.** Si es del Automix o de UI, se
dice explícitamente ("Automix", "UI").

Aviso de nomenclatura: el commit `4c058f6` dice "fase 3 cerrada" y se refiere al
**vocoder de fase (experimento 2.3)**. La **fase 3 del plan (biquads)** se hizo
después, en la 1.5.

---

## 2. Motor: estado real

| Fase | Qué es | Estado | Qué lo prueba |
|---|---|---|---|
| **0** | Decodificar a PCM: `MediaExtractor` + `MediaCodec` → caché `NMX1` a 44,1 kHz | **hecho** (1.1, 1.4) | `PcmTrackTest` 45 casos, `ResampleTest` 17 |
| **1** | Un `AudioTrack` y un hilo de audio: mezcla, ganancia y crossfader por muestra | **hecho** (1.1) | `MixMathTest` 24 casos |
| **2** | Tempo con `step` + remuestreo; key lock propio con WSOLA | **hecho** (1.1, 1.2) | `TimeStretchTest` 31 casos |
| **2.1** | Calidad del estirado: ventana larga y protección de ataques | **hecho** (1.2.1) | medida espectral + kit de escucha |
| **2.2** | Rizado a la frecuencia de hop: solape del 75 % | **hecho** (1.2.2) | medida en música real |
| **2.3** | Vocoder de fase como sustituto del WSOLA | **cerrado, no se porta** | kit 01–05 + 1–1,6 dB peor de media |
| **3** | Biquads propios: EQ de 3 bandas, filtro y reverb | **hecho** (1.5, verificado de oído en la 1.6) | `FxChainTest` 30 casos |
| **4** | Reloj de beats único: loops y cues por muestra | **hecho y verificado en móvil real** (2.0) | `BeatGridTest` 46, `HotCuesTest` 28 |
| **5** | Master: mono real, limitador y margen de salida | **hecho y verificado en móvil real** (2.1) | `MixMathTest` 38 + captura WAV |
| **4.1** | Núcleo DJ de planes en JSON (`com.neuromix.dj`) | **fuera de NeuroMix** (1.8): movido a `..\nexo-integracion\` | la app no lo usa |

**Respuesta corta:** el motor tiene las fases 0–5. Lo que queda es el repaso de
paridad barata (§3.3) y la seria (§3.4).

Fase 2.3 cerrada con la escucha del usuario delante: a 0,8× WSOLA y vocoder casi
iguales, a 1,2× el WSOLA suena mejor, y la medida ya decía que el vocoder pierde
hasta 9 dB en un tercio de octava. El prototipo `tools/pv_probe.py` queda como
referencia, fuera de la app.

### Últimas versiones

**1.8 — fuera el núcleo de planes, dentro el plus propio.** El paquete
`com.neuromix.dj` (19 clases entre núcleo y adaptadores) era la integración con
**Nexo**, el cerebro externo. NeuroMix no tiene cerebro propio: sin nadie que
escriba `files/dj/plan.json` solo añadía coste (tick con escaneo de catálogo,
`state.json` cada 2 s y sondeo cada 500 ms). Se movió entero a
`..\nexo-integracion\` y se quitaron sus ganchos (`DjRuntime`, `RulePlanner`,
`beginPlannedTransition`, `autoTrigger`, `plannedDurationMs`, `pinnedIncoming`).

Lo que sí es de la réplica se quedó, como plus sobre djay:

- **Tonalidad Camelot en el deck**: `analysis.key` ("A min") se muestra como `8A`
  junto al BPM, que es como lo lee un DJ. Tabla cerrada, sin CPU.
- **Mapa de secciones en la onda**: la pasada profunda mide energía por compás y
  la agrupa de 8 en 8 (INTRO / GROOVE / BUILD / DROP / BREAK / OUTRO); se pinta
  como banda de color en la parte alta de la onda y la sección actual sale en la
  línea de BPM. Se calcula una vez en segundo plano, se guarda en caché
  (`_bars`/`_deep`) y vuelve al reiniciar sin decodificar de nuevo.

**1.9 — buscador y filtros de biblioteca.** BPM y tonalidad ya se calculaban al
analizar la pista; faltaba la UI.

- Buscador por título o artista, sin mayúsculas ni tildes (`corazon` encuentra
  `Corazón`), refrescando por tecla.
- Filtro por BPM contra la pista cargada: `±4 %`, `±8 %`, `±16 %` y apagado.
- Match armónico con la rueda Camelot (misma clave, relativa y vecinas ±1).
- Cabecera `N de M canciones`, vacío `Nada coincide con la búsqueda o el filtro`
  y análisis de fondo (`analizando N`) para las pistas sin datos.
- Reglas en clase pura `LibraryFilter`: `LibraryFilterTest` cubre texto, tildes,
  tolerancias, bordes de BPM y la rueda Camelot (38 casos).

**1.9.1 — biblioteca sin filas muertas.** Había pistas guardadas cuyo archivo ya
no existía (`ENOENT`). Ahora:

- Al arrancar, un barrido abre cada URI y quita las que responden "no
  encontrado"; avisa con un toast.
- Si un deck no puede abrir una pista y el archivo ya no existe, se quita en ese
  momento. Solo `FileNotFoundException` cuenta: permisos, códecs raros o
  archivos ocupados no borran nada.
- Un nombre guardado en blanco cae al propio URI.

---

## 3. Plan de trabajo (casillas)

### 3.1 Fase 4 — reloj de beats, loops y cues (hecha en 2.0)

Necesita la fase 3 hecha para que la transición de un loop no cambie el color.
Es lo que más separa a un DJ de verdad de una app que reproduce.

- [x] `BeatGrid` puro: BPM + fase del primer beat + compás (`nearestBeat`,
      `barAt`, `beatsBetween`). 46 casos en `BeatGridTest`.
- [x] Guardar `beatOffset` en el análisis y en la caché (clave v2), sin
      redecodificar.
- [x] Quantize 1/4, 1/2, 1 beat y 1 compás: toque corto enciende/apaga, toque
      largo cambia la división. Persistido en `neuromix_settings`.
- [x] Beat jump ±1 / 2 / 4 / 8 / 16 beats, con o sin quantize.
- [x] 8 hot cues por deck, persistidos por pista (URI + muestra), con pads;
      toque en vacío guarda, en ocupado salta, mantener pulsado borra.
      28 casos en `HotCuesTest`.
- [x] Loops in/out por muestra en `PcmTrack.render()` (trocea el bloque y salta
      a `loopStart`), auto-loop 1/2/4/8/16/32 beats y pintado de la zona en la
      onda. El polling a 20 ms queda solo como plan B para `MediaPlayer`.
      **Falta:** loop roll y loops guardados 1–8 (van con §3.4).
- [x] Sync por rejilla (fase, no solo BPM); `AutomixController` entra por
      `audibleSec()`.
- [ ] Ajustes que se activan con esto: `adv_loop_quantize`, `adv_loop_save`,
      `adv_loop_start`, `adv_loop_exit`, `gen_cue`, `gen_loop`,
      `adv_cue_autoplay`. Siguen guardando su valor; se enganchan en §3.3/§3.4.
- [x] Verificación en móvil real con Corazón Herido (140,625 BPM · 7A) y Adoro
      (78,125 BPM) + logcat. Beat jump Q1/Q4B con fases exactas, quantize
      persistido tras reinicio, 8 hot cues por deck persistentes, reintento de
      carga (`intento 1/3` → `abierta al intento 2`), loop auto de 4 beats
      (`in=6.563 out=9.635`, el playhead da la vuelta) y loop manual IN/OUT de
      8 beats exactos (`in=0.182 out=4.108`). En emulador API 33 se había
      probado antes con `Pulse 124` (cue en compás `10.144 s`, loop `1.951 s`).
      El fallo de SYNC encontrado aquí (el tempo volvía a `+0%`) está corregido
      y cubierto por `AutomixLogicTest`.

**Dos decisiones que no se reabren sin un motivo medido:**

- **No hace falta un `BeatClock`/`AudioSequencerClock` propio.** `MixEngine` ya
  tiene un solo `AudioTrack` y un solo hilo de audio: el reloj único existe. Lo
  que falla es que las decisiones musicales (beat jump, sync, entrada del
  Automix) leen `positionSec()`, que es el búfer escrito, no `audibleSec()`, que
  es lo que sale por el altavoz. La fase 4 se hace consultando `audibleSec()`;
  tocar el núcleo del motor no aporta nada aquí.
- **Primer beat: filtrar antes de detectar.** El primer onset suele ser un
  platillo. Para la rejilla se busca el primer pico de energía por debajo de
  ~150 Hz dentro de la ventana del primer compás; si no hay, se cae al primer
  onset y el usuario siempre puede corregirlo a mano (§3.4).

### 3.2 Fase 5 — master (hecha en 2.1)

- [x] Salida mono real: `MixMath.toMono()` promedia L/R sobre la mezcla ya
      sumada en `MixEngine`. Antes solo se guardaba el flag: el ajuste no hacía
      nada.
- [x] Limitador real (`MixMath.Limiter`): ataque instantáneo (ninguna muestra
      pasa de 0,98 mientras el pico exista) y liberación exponencial de ~120 ms.
      Sustituye al clamp de ganancia del deck a 0,9, que bajaba todo el volumen
      en vez de domar el pico.
- [x] Margen de salida aplicado una sola vez como master (post-suma,
      pre-limitador): +6, +3, ninguno, -6, -9, -12 y -24 dB cambian el nivel
      medido. En el camino `MediaPlayer` (sin bus master) el margen va en el
      volumen, con tope 1: el boost solo se oye por el motor, que es el camino
      normal.
- [x] Orden del master: margen → limitador → mono. El downmix nunca sube el
      pico respecto de lo que dejó el limitador. Log de diagnóstico cada ~256
      bloques: `engine.out mono= limiter= margin= peak= gr=`.
- [x] 14 casos nuevos en `MixMathTest`: downmix, umbral, reducción, silencio y
      recuperación.
- [x] Verificación en móvil real: captura REC en WAV 44,1 kHz estéreo con mono
      ON → `maxDiff L-R = 0` durante 200 000 frames; limitador con +6 dB →
      `peak=0.980 gr=-3.2dB` sin recorte duro; con limitador OFF el mismo
      margen da `peak≈1.144` y sin margen `0.601`, o sea el doble. Los siete
      valores del margen llegan al motor (`2.0/1.4/1.0/0.5/0.35/0.25/0.06`).
      Las etiquetas de Limitador y Gain Automático ya no se desincronizan del
      valor real al abrir Ajustes.
- [ ] Escucha del usuario: que el limitador no bombee en drops continuos.
      **No verificado** de oído.
- [ ] Limitador con look-ahead real (hoy el ataque es instantáneo). Solo si la
      escucha detecta distorsión en transientes.

### 3.3 Paridad barata (P0) — se puede hacer ya

- [ ] VU meters por canal y master (la señal ya está en `MixEngine`).
- [ ] Audio focus (duck, transitorio, pausa) + wake lock + auriculares fuera.
- [ ] Ajustes que hoy solo se guardan: `gen_start_play`, `gen_reset_eq`,
      `gen_reset_tempo`, `gen_sync_type`, `gen_sync_interval`, `gen_keep_sync`,
      `gen_sync_on_load`.
- [ ] Crossfader de 5 curvas (el motor solo tiene 3).
- [ ] Grabación en MP3/OGG además de WAV.

### 3.4 Paridad seria (P1/P2)

- [ ] Beatgrid editable a mano + offset por pista.
- [ ] Detección de cambio de tempo dentro de la pista.
- [ ] MIDI learn y perfiles (hoy el mapa es fijo).
- [ ] Tema claro/oscuro y multi-idioma (`Palette` ya está centralizada).
- [ ] Scratch, slip mode y loops guardados 1–8 + bounce.
- [ ] Cadena de FX propia más allá de EQ/filtro/reverb: filtro paso banda,
      delay con LFO y realimentación, tape stop, stutter y beat repeat. La base
      (`Biquad`, `SchroederReverb`, `MixEngine`) ya está; se escriben desde cero,
      sin portar el pseudo-código de terceros.

### 3.5 Ajustes que existen y solo guardan su valor

No crashean, pero tampoco hacen nada todavía. Si uno pasa a funcionar, se borra
de aquí y se anota en el build-log.

| Grupo | Ajustes |
|---|---|
| Carga | `gen_start_play`, `gen_reset_eq`, `gen_reset_neural`, `gen_protect_disk`, `gen_cue`, `gen_loop` |
| Sync | `gen_sync_type`, `gen_sync_interval`, `gen_keep_sync`, `gen_sync_on_load`, `gen_reset_tempo` |
| Crossfader FX | `gen_xfade_autoplay`, `gen_xfade_sync` y las curvas Echo/Filter/Tremolo/Sweep/Riser/Neural Mix |
| Sonido | `snd_xfade_curve` (5 curvas, motor 3), `snd_unlink_gain`, `snd_mono` |
| Automix | `am_duration_bars`, `am_transition` 10–13 (colapsan a aleatorio) |
| Biblioteca | `lib_bpm_range`, `lib_tempo_change`, `lib_key_match`, `lib_key_format`, `lib_sort`, `lib_key_colors` |
| Avanzado | `adv_cue_autoplay`, `adv_loop_save`, `adv_loop_start`, `adv_loop_exit`, `adv_loop_quantize`, `adv_rec_format`, `adv_precue_auto` |
| MIDI | `midi_cut`, emparejamiento Bluetooth desde la app |

### 3.6 Laboratorio posterior (aparte, no cuenta)

Nada de aquí entra en las fases 4 y 5, ni retrasa su cierre, ni cuenta para la
paridad. Se prueba cuando la app esté terminada y publicada, en una rama
aparte, y solo se adopta si mejora una medida, no una impresión.

**Beat tracking con red neuronal, sin el runtime de TFLite.**

TFLite como librería no entra: es un `.so` nativo más un AAR de Gradle, y este
proyecto es Java puro sin Gradle y sin NDK. La idea de fondo sí se puede
probar sin romper nada:

- [ ] Modelo pequeño y abierto (CNN de beat/downbeat) con los pesos en un
      `.bin` dentro de `assets/`, e inferencia escrita en Java: conv1d + ReLU +
      pooling + dense. Con 128 frames son decenas de milisegundos.
- [ ] Preproceso: 22,05 kHz, paso alto a 150 Hz, envolvente RMS por hop.
- [ ] Banco de prueba propio: 20–30 pistas con BPM y primer beat anotados a
      mano, incluidas las que hoy fallan.
- [ ] Medir tres cosas contra el analizador actual: acierto exacto, error de
      octava (×2 / ÷2) y error de fase del primer beat. Hoy el análisis tarda
      ~1,1 s por minuto de audio; el sustituto no debe pasar de ahí.
- [ ] Adoptar solo si baja el error de octava sin empeorar el tiempo.

**Reglas del experimento:** pesos con licencia redistribuible (BSD, MIT o CC0),
nada de Essentia (AGPL), nada de modelos ni audio de djay, y nada de entrenar
con audio que no se pueda redistribuir (GTZAN no vale). Si no convence, el
trabajo queda como documento y la app no cambia.

Si en el laboratorio se concluye que hace falta el runtime real, sería un
cuarto build aparte (`-WithTflite`) y habría que cambiar a propósito la regla
de "Java puro", no por accidente.

### 3.7 Lo que nunca habrá (licencias, no se copia)

- ❌ Neural Mix / separación de stems licenciada.
- ❌ élastique Pro (zplane) y el time-stretch de djay.
- ❌ Sugar Bytes Turnado.
- ❌ DeepBeatTracker y el detector de cortes de djay (sus modelos del APK). El
  experimento propio con un modelo abierto va aparte, en §3.6.
- ❌ Contenido licenciado, paywalls PRO, nube/perfiles del fabricante y sus
  recursos gráficos.

---

## 4. Estado de verificación en dispositivo

| Qué | Estado |
|---|---|
| Mezcla, tempo, key lock, grabación | **verificado** con grabaciones del usuario |
| BUG-17 (48 kHz a 44,1 kHz) | **verificado**: velocidad 1,00000, correlación 0,995–0,997 |
| BUG-16 (reintento de carga) | **verificado** (1.5): varias pistas seguidas cargan y suenan |
| BUG-20 (OOM con pistas largas) | **verificado** (1.6): WAV de 3 min a 48 kHz, PSS 76–89 MB |
| Fase 3 (EQ, filtro, reverb) | **verificado de oído** (1.6): BASS con cuerpo, EQ y cola de reverb; los tres juntos limpios |
| BUG-23 (corte al relevar MediaPlayer → motor) | **verificado de oído y por logcat** (1.7): transición motor→motor sin relevo (`deck.play … src=engine`) |
| Núcleo DJ opcional (`com.neuromix.dj`) | **fuera de la app** (1.8) |
| Camelot + mapa de secciones (1.8) | **verificado en emulador API 33** (1.9): línea del deck `GROOVE · -01:40 · 123.0 BPM · 7A · +0%` y banda de secciones con el verde de GROOVE (rgb 58,153,119) |
| Buscador y filtros BPM/MATCH (1.9) | **verificado en móvil real** 2311DRK48G (Android 16) con la 1.9.1: `corazon` → `2 de 13`; `MATCH 7A` → `6 de 13`; `BPM ±4 %` → `1 de 13`, `±8 %` → `2 de 13`, `±16 %` → `3 de 13` (referencia 83 BPM); apagado → `13 Canciones`. El `-38` del emulador es transitorio en el móvil: abre al 2.º intento |
| Barrido de pistas muertas (1.9.1) | **verificado en móvil real**: 15 → 13 canciones y cola 10 → 9 al arrancar; decks y filtros siguen bien. El borrado al tocar una pista muerta queda **no verificado** |
| Fase 4 (beatgrid, quantize, beat jump, hot cues, loops) | **verificado en móvil real** (2.0) con Corazón Herido (140,625 BPM) y Adoro (78,125 BPM): rejilla con `first=0.086` / `0.419`, beat jump Q1 y Q4B exactos, quantize de 4 beats (`saved=6.563` = 0,419 + 8 beats), loop auto `in=6.563 out=9.635` y loop manual `in=0.182 out=4.108`, 8 hot cues persistentes y recarga al 2.º intento. SYNC verificado tras el fix: B pasa a `+25%` (140,6 BPM) y la fase baja de `0,399` a `0,001` beats sin perder el tempo. En emulador API 33 (2.0, `Pulse 124`): cue en compás `10.144 s`, loop `1.951 s` y banda del loop en `x 96–168` |
| Fase 5 (mono, limitador, margen de salida) | **verificado en móvil real** (2.1) con Corazón Herido: mono real medido en una captura REC (`maxDiff L-R = 0` en 200 000 frames), limitador con +6 dB → `peak=0.980 gr=-3.2dB` y, con el limitador OFF, el mismo margen da `peak≈1.144` frente a `0.601` sin margen. Los siete valores del margen llegan al motor y cambian el pico medido. El bombeo del limitador queda **no verificado** hasta la escucha |

Sin ADB, todo lo que no sea medible por archivo (crujidos, latencia, respuesta
al tacto) queda marcado como **no verificado** hasta que el usuario lo pruebe.

---

## 5. Límites reales de la plataforma

- **Pre-cueing real** (auriculares separados) no existe en Android: no hay dos
  salidas simultáneas. La UI puede mostrarlo, pero no hay bus de cue.
- **Latencia ultrabaja (< 10 ms)** no es alcanzable: el sistema va en 20–50 ms.
- **Salida split** necesita hardware compatible; se queda como ajuste guardado.
- Nada de esto bloquea el Automix ni la mezcla normal.

---

## 6. Reglas del proyecto que no cambian

- Clean-room: se replica comportamiento observable, nunca se copia código,
  recursos ni binarios de djay. Nada de `.so`, ni élastique (zplane) ni Turnado
  (Sugar Bytes).
- Java puro, sin Gradle, sin Compose, sin Kotlin, sin NDK.
- Cada fase se cierra con: suite en verde, APK compilado, medido, subido y
  anotado aquí.
