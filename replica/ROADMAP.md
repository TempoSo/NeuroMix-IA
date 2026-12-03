# Roadmap único de NeuroMix

**Este archivo es la única fuente de verdad del estado.** Los demás documentos
cuentan la historia o el detalle:

- `replica/build-log.md` — qué se hizo y qué se midió, en orden.
- `replica/bugs.md` — fallos, causa y si están verificados en dispositivo.
- `replica/COMPARATIVA_DJAY.md` — qué hace djay y qué no hacemos nosotros.
- `replica/pending-features.md` — ajustes que existen en la UI y no hacen nada.

Regla: si algo cambia de estado, se cambia **aquí primero** y luego se cuenta en
el build-log.

---

## 1. Por qué nos liamos con los números de fase

Hay tres numeraciones distintas y ninguna estaba centralizada:

| Esquema | Dónde nació | Qué numera |
|---|---|---|
| **Motor 0–4** | `COMPARATIVA_DJAY.md` §8.10–8.13 y el plan de motor | la cadena de audio |
| **PLAN_AUTOMIX 1–6** | `PLAN_AUTOMIX.md` | análisis musical: beatgrid, sync, tonalidad, transiciones |
| **Fases de UI** | `README.md` | pantallas de la app |

**Desde la 1.0, "fase N" a secas significa motor.** Si es del plan de Automix o de
UI, se dice explícitamente ("Automix fase 2", "UI fase 4").

Aviso de nomenclatura: el commit `4c058f6` dice "fase 3 cerrada" y se refiere al
**vocoder de fase (experimento 2.3)**. La **fase 3 del plan (biquads)** se hizo
después, en la 1.5. Ya está corregido en `build-log.md`.

---

## 2. Motor: estado real

| Fase | Qué es | Estado | Qué lo prueba |
|---|---|---|---|
| **0** | Decodificar a PCM: `MediaExtractor` + `MediaCodec` → caché `NMX1` a 44,1 kHz | **hecho** (1.1, 1.4) | `PcmTrackTest` 45 casos, `ResampleTest` 16 |
| **1** | Un `AudioTrack` y un hilo de audio: mezcla, ganancia y crossfader por muestra | **hecho** (1.1) | `MixMathTest` 24 casos |
| **2** | Tempo con `step` + remuestreo; key lock propio con WSOLA | **hecho** (1.1, 1.2) | `TimeStretchTest` 31 casos |
| **2.1** | Calidad del estirado: ventana larga y protección de ataques | **hecho** (1.2.1) | medida espectral + kit de escucha |
| **2.2** | Rizado a la frecuencia de hop: solape del 75 % | **hecho** (1.2.2) | medida en música real |
| **2.3** | Vocoder de fase como sustituto del WSOLA | **cerrado, no se porta** | kit 01–05 + 1–1,6 dB peor de media |
| **3** | **Biquads propios: EQ de 3 bandas, filtro y reverb** | **hecho** (1.5, verificado de oído en la 1.6) | `FxChainTest` 30 casos |
| **4** | **Reloj de beats único: loops y cues por muestra** | **PENDIENTE** | — |
| **4.1** | **Núcleo DJ de planes en JSON** (`com.neuromix.dj`): fachada, validador, ejecutor por compás | **fuera de NeuroMix** (1.8): era la integración con Nexo y se movió a `..\nexo-integracion\` | ninguna: la app no lo usa |

Fase 2.3 cerrada con la escucha del usuario delante: a 0,8× WSOLA y vocoder casi
iguales, a 1,2× el WSOLA suena mejor, y la medida ya decía que el vocoder pierde
hasta 9 dB en un tercio de octava. El prototipo `tools/pv_probe.py` queda como
referencia, fuera de la app.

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
  línea de BPM. Se calcula una vez en segundo plano (hilo aparte), se guarda en
  caché (`_bars`/`_deep`) y vuelve al reiniciar sin decodificar de nuevo.
  `SectionsTest` cubre la clasificación y `Camelot.fromKey`.

**1.9 — buscador y filtros de biblioteca.** Era el punto 3 de "lo que duele" y
solo faltaba UI: BPM y tonalidad ya se calculaban al analizar la pista.

- **Buscador** por título o artista, sin mayúsculas ni tildes (`corazon`
  encuentra `Corazón`). `LibraryFilter.textMatch` pliega el texto y la lista se
  refresca en cada tecla (`TextWatcher`), sin botón de buscar.
- **Filtro por BPM** contra la pista que está cargada: `±4 %`, `±8 %`, `±16 %`
  y apagado, ciclando con el chip `BPM`. Cuando está puesto, el chip se ilumina.
- **Match armónico** con la rueda Camelot: misma clave, relativa (`8A` con `8B`)
  o vecinas (`±1`, con `12` pegado a `1`). El chip `MATCH` muestra la clave de
  referencia (`MATCH 7B`) y se ilumina al activarse.
- La referencia es la pista del deck A (o la de B si A está vacío). Si no hay
  referencia con BPM/tonalidad, los filtros se apagan solos en vez de dejar la
  lista vacía.
- La cabecera pasa a `N de M canciones` y la lista vacía dice `Nada coincide con
  la búsqueda o el filtro`. Si hay pistas sin analizar con un filtro puesto, se
  analizan de fondo (`analizando N` en la cabecera) y la lista se ajusta sola.
- La tonalidad de cada fila se lee en Camelot (`KEY 7B`), igual que en el deck.
- Reglas en clase pura `LibraryFilter` (sin Android) para poder probarlas en JVM:
  `LibraryFilterTest` cubre texto, tildes, tolerancias y bordes de BPM, y la
  rueda Camelot (38 casos).

**1.9.1 — biblioteca sin filas muertas.** Probando la 1.9 en el móvil real
salieron dos filas sin nombre ni BPM que al tocarlas fallaban con `ENOENT`: eran
pistas guardadas cuyo archivo ya no estaba (se borró o se movió). djay tampoco
deja entradas muertas, así que:

- Al arrancar, un barrido en segundo plano abre cada URI y quita de la
  biblioteca (y de la cola/historial) las que responden "no encontrado"; avisa
  con un toast (`Quitadas N pistas que ya no están en el móvil`).
- Si un deck no puede abrir una pista y el archivo ya no existe, se quita en
  ese momento. Solo se da por perdida con `FileNotFoundException`: un permiso,
  un códec raro o un archivo ocupado no borran nada.
- Un nombre guardado en blanco cae al propio URI en vez de dejar la fila muda.

---

## 3. Lo que duele ahora, por orden

### 1. Fase 3 — biquads (hecha en la 1.5, ajustada y verificada en la 1.6)

**Por qué hacía falta:** el motor propio viene **encendido por defecto** desde la
1.1, y el EQ, el filtro y el reverb estaban enganchados a la sesión del
`MediaPlayer` (`DeckView.applyFx`). En modo motor el `MediaPlayer` está en pausa,
así que **los tres botones no hacían nada**. No es que sonaran mal: no sonaban.
Era BUG-18.

Qué se escribió:

- `Biquad`: forma directa I, coeficientes RBJ (low shelf, high shelf, peaking,
  LP/HP de 12 dB/oct con Q), estado por canal y guarda de estabilidad (si los
  coeficientes se salen del círculo unidad, vuelve a identidad).
- `DeckFx`: EQ de 3 bandas (estante 120 Hz, campana 1 kHz, estante 8 kHz),
  botón `BASS` (pico +10 dB en 150 Hz con Q 0,75 **más** estante +6 dB en
  80 Hz), preset del botón `EQ` (clásico +4/−3/+4 y isolator +6/−6/+6), filtro
  LP con barrido 18 kHz → 180 Hz y Q según la resonancia de Ajustes, y reverb.
  El BASS nació como estante a 100–120 Hz y no se oía en el altavoz del móvil,
  que no baja de ~200 Hz: de ahí el pico a 150 Hz.
- `SchroederReverb`: 4 combs (29,7 / 37,1 / 41,1 / 43,7 ms) + 2 allpass
  (5,0 / 1,7 ms), feedback 0,80 y mezcla 42 %. Al apagar no corta: deja
  recircular la cola 1,4 s con feedback 0,93 y desvanece la mezcla hasta cero.
- Todo va dentro de `PcmTrack.render`: se genera a un búfer crudo, se procesa
  con FX y después se aplica la ganancia del deck. A EQ plano y sin filtro ni
  reverb la cadena es **identidad exacta** (bit a bit).
- `seekMs` y `rewind` limpian el estado de los filtros y la cola del reverb.
- El Automix resetea EQ, filtro y reverb al empezar y al acabar cada transición
  (antes se quedaban puestos y el deck recargado sonaba filtrado).
- Los `AudioEffect` de Android siguen ahí como plan B cuando el deck cae al
  `MediaPlayer`.

Qué lo prueba la suite: `FxChainTest` mide la respuesta con senos (cada banda
en su frecuencia, filtro cerrado, preset, BASS), comprueba la identidad exacta
a cadena neutra, que la cola del reverb sigue sonando a 0,5 s y se cierra sola
a 1,4 s, que `reset()` la limpia y que con parámetros extremos todo sigue
finito y acotado.

Verificado en el móvil (1.5 → 1.6) con ADB, logcat y grabaciones del usuario:

- Traza `NeuroMixFx` con FX neutro: `in == out == post`, la cadena no toca la
  señal. BASS medido +5/−6 dB de RMS real, EQ +2/−3 dB, reverb 0,4–0,8 dB por
  encima de la señal seca.
- Escucha del usuario con cascos y altavoz, en 1.6: **BASS con cuerpo claro**
  (pico a 150 Hz), **EQ aclara** y **REVERB deja cola** que ya no corta de
  golpe. Los tres juntos suenan limpios, sin distorsión ni underruns.
- Cola del reverb medida en JVM tras apagar: −25 dB a 100 ms, −38 dB a 500 ms,
  −48 dB a 900 ms y silencio a 1,4 s.
- BUG-20 (OOM con pistas largas a 48 kHz) encontrado en esta campaña de
  pruebas y arreglado: ver `bugs.md`. Reproducido ya en el móvil con el APK 1.6
  y un WAV de 3 min a 48 kHz: remuestrea, suena y el tiempo avanza sin crash
  (PSS 76–89 MB).

### 2. Fase 4 — reloj de beats, loops y cues

Necesita la fase 3 hecha para que la transición de un loop no cambie el color.
Es lo que más separa a un DJ de verdad de una app que reproduce: loops al beat,
hot cues múltiples (4–8 por deck), beat jump y quantize.

### 3. Independiente del motor (barato y visible)

- **VU meters** por canal y master: con el motor propio la señal está en
  `MixEngine`, así que se calcula sin `Visualizer`.
- **Salida mono** y **limitador real**: ahora son "imposible con MediaPlayer" y
  "un clamp a 0,9"; con el motor se hacen de verdad (fase 5).
- **Buscador de biblioteca**, filtros por BPM/tonalidad, match armónico: **hecho**
  en la 1.9 (`LibraryFilter`, chips `BPM` y `MATCH`).
- **Sync por beatgrid** (Automix fase 2 / motor fase 5): hoy cuadra por reloj de
  UI; con el reloj de la fase 4 pasa a ser por muestra.

---

## 4. Estado de verificación en dispositivo

| Qué | Estado |
|---|---|
| Mezcla, tempo, key lock, grabación | **verificado** con grabaciones del usuario |
| BUG-17 (48 kHz a 44,1 kHz) | **verificado**: velocidad 1,00000, correlación 0,995–0,997 |
| BUG-16 (reintento de carga) | **verificado** (1.5): varias pistas seguidas cargan y suenan |
| Fase 3 (EQ, filtro, reverb) | **verificado de oído** (1.6): BASS con cuerpo, EQ y cola de reverb; los tres juntos limpios |
| BUG-23 (corte al relevar MediaPlayer → motor) | **verificado de oído y por logcat** (1.7): relevo corto de ~12 ms alineado al beat + caché del tema siguiente calentada 60 s antes, así que la transición va motor→motor sin relevo (`deck.play … src=engine`, sin `migrado a motor`) |
| Núcleo DJ opcional (`com.neuromix.dj`) | **fuera de la app** (1.8): movido a `..\nexo-integracion\`; ningún ajuste de la UI lo necesita |
| Camelot + mapa de secciones (1.8) | **verificado en emulador API 33** (1.9): la línea del deck sale `GROOVE · -01:40 · 123.0 BPM · 7A · +0%` y la banda de secciones pinta el verde de GROOVE (rgb 58,153,119) sobre la onda |
| Buscador y filtros BPM/MATCH (1.9) | **verificado en móvil real** 2311DRK48G (Android 16) con la 1.9.1: `corazon` deja `2 de 13` (Corazón Herido y Junto a Tu Corazón); `MATCH 7A` deja `6 de 13` (5×7A + 1×7B); `BPM ±4 %` → `1 de 13`, `±8 %` → `2 de 13`, `±16 %` → `3 de 13` sobre una referencia de 83 BPM; apagado → `13 Canciones`. El `-38` de MediaPlayer del emulador es transitorio en el móvil: la pista abre al 2.º intento |
| Barrido de pistas muertas (1.9.1) | **verificado en móvil real**: la biblioteca bajó de 15 a 13 canciones al arrancar (2 filas fantasma con `ENOENT`), la cola de 10 a 9, y los decks y filtros siguen cargando después. El borrado al tocar una pista muerta queda **no verificado** (haría falta borrar un archivo con la app abierta) |
| Fase 4 | no existe todavía |

Sin ADB, todo lo que no sea medible por archivo (crujidos, latencia, respuesta
al tacto) queda marcado como **no verificado** hasta que el usuario lo pruebe.

---

## 5. Reglas del proyecto que no cambian

- Clean-room: se replica comportamiento observable, nunca se copia código,
  recursos ni binarios de djay. Nada de `.so`, ni élastique (zplane) ni Turnado
  (Sugar Bytes).
- Java puro, sin Gradle, sin Compose, sin Kotlin, sin NDK.
- Cada fase se cierra con: suite en verde, APK compilado, medido, subido y
  anotado aquí.
