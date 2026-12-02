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
| **3** | **Biquads propios: EQ de 3 bandas, filtro y reverb** | **hecho** (1.5, sin verificar de oído) | `FxChainTest` 27 casos |
| **4** | **Reloj de beats único: loops y cues por muestra** | **PENDIENTE** | — |

Fase 2.3 cerrada con la escucha del usuario delante: a 0,8× WSOLA y vocoder casi
iguales, a 1,2× el WSOLA suena mejor, y la medida ya decía que el vocoder pierde
hasta 9 dB en un tercio de octava. El prototipo `tools/pv_probe.py` queda como
referencia, fuera de la app.

---

## 3. Lo que duele ahora, por orden

### 1. Fase 3 — biquads (hecha en la 1.5, pendiente de oído)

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
  botón `BASS` (estante +8 dB en 100 Hz), preset del botón `EQ` (clásico
  +4/−3/+4 y isolator +6/−6/+6), filtro LP con barrido 18 kHz → 180 Hz y Q
  según la resonancia de Ajustes, y reverb.
- `SchroederReverb`: 4 combs (29,7 / 37,1 / 41,1 / 43,7 ms) + 2 allpass
  (5,0 / 1,7 ms), mezcla 30 % y rampa de 30 ms para no chasquear.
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
a cadena neutra, la cola del reverb, que `reset()` la limpia y que con
parámetros extremos todo sigue finito y acotado.

Límite honesto: sin ADB no puedo oír si cruje al mover el mando. La verificación
de oído (tres botones con una pista sonando) la tiene que hacer el usuario.

### 2. Fase 4 — reloj de beats, loops y cues

Necesita la fase 3 hecha para que la transición de un loop no cambie el color.
Es lo que más separa a un DJ de verdad de una app que reproduce: loops al beat,
hot cues múltiples (4–8 por deck), beat jump y quantize.

### 3. Independiente del motor (barato y visible)

- **VU meters** por canal y master: con el motor propio la señal está en
  `MixEngine`, así que se calcula sin `Visualizer`.
- **Salida mono** y **limitador real**: ahora son "imposible con MediaPlayer" y
  "un clamp a 0,9"; con el motor se hacen de verdad (fase 5).
- **Buscador de biblioteca**, filtros por BPM/tonalidad, match armónico: los
  datos ya están calculados, falta la UI.
- **Sync por beatgrid** (Automix fase 2 / motor fase 5): hoy cuadra por reloj de
  UI; con el reloj de la fase 4 pasa a ser por muestra.

---

## 4. Estado de verificación en dispositivo

| Qué | Estado |
|---|---|
| Mezcla, tempo, key lock, grabación | **verificado** con grabaciones del usuario |
| BUG-17 (48 kHz a 44,1 kHz) | **verificado**: velocidad 1,00000, correlación 0,995–0,997 |
| BUG-16 (reintento de carga) | **verificado** (1.5): varias pistas seguidas cargan y suenan |
| Fase 3 (EQ, filtro, reverb) | **sin verificar de oído**: los tres botones con una pista sonando |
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
