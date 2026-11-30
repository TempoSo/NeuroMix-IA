# Paridad — NeuroMix IA vs djay (referencia)

Fecha: 2026-11-29. Datos: `features.csv`, `test-plan.md`, `bugs.md`.

## Resultado

| Métrica | Valor | Comentario |
| --- | --- | --- |
| **Feature score** | **100 / 100** | `python parity.py replica/features.csv` |
| Must-haves | **11 / 11** | ninguno bloquea |
| Should | 11 yes | REC con WAV real en API 29+ |
| Could | 5 yes | estilos extra, tope de canción, drag, onda y carátula |
| Layout score | **no medido** | sin capturas del original ni dispositivo para generar las del clon |
| Pruebas JVM | 22 / 22 | `AutomixLogicTest` |
| Checks estáticos | 31 / 31 | `contract_checks.py` |
| Bugs abiertos S1/S2 | 0 / 0 | BUG-01 (S2) corregido |

Todas las áreas puntúan 100 %: decks, analysis, transport, mixer, automix,
library, theme, ux, fx, recording, settings y control.

## Qué se cerró en esta ronda

1. **[should] REC con mixdown real**: `RecService` captura solo el UID de la app
   con `MediaProjection` + `AudioPlaybackCaptureConfiguration` y escribe WAV.
   API < 29 cae a registro de sesión con marca de tiempo.
2. **[could] Backspin / Reverse / Random**: diez estilos reales. Backspin hace
   vaivén de tempo, Reverse hace scrubbing hacia atrás (MediaPlayer no invierte
   PCM) y Aleatorio elige uno de los nueve estilos por transición.
3. **[could] Duración máxima de canción**: sin límite / 3 / 4 / 5 / 6 min, en
   AJUSTES y persistido en `SharedPreferences`.
4. **Rediseño visual**: fondo grafito neutro con acentos Monet dosificados,
   safe area, AUTOMIX dedicado con Now Playing, mini-player en BIBLIOTECA,
   chips + menú de overflow y drag real en la cola.
5. **CLASSIC**: onda coloreada por energía/transitorios, rejilla de compases,
   marcador de drop y carátula generada en el plato.

## Diferencias de comportamiento

| Flujo | Original | Clone | Decisión |
| --- | --- | --- | --- |
| F01 carga musical | catálogo/Beatport/nube | archivos locales del usuario con URI persistente | **mantener** (contenido licenciado fuera de alcance) |
| F01 tema visual | Qt/QML propio | Android Views + grafito y acentos Monet | **mantener** (misma función, sistema propio) |
| F02 estilos | backspin/reverse/random incluidos | 10 estilos propios (reverse = scrubbing) | **mantener** (sin PCM invertido en MediaPlayer) |
| F02 DETENER a media transición | — | antes dejaba dos decks sonando; corregido en BUG-01 | **arreglado** |
| F03 reordenar cola | arrastrar | arrastrar (drag real) | **paridad** |
| F04 tempo | rango fijo | 4 rangos configurables y persistentes | **mejora propia** |
| F04 Neural Mix | modelos/procesado propietario | BASS/EQ/REVERB públicos de Android | **mantener** (sin fuente ni API pública) |
| F05 REC | exporta audio | WAV del UID de la app + registro copiable | **paridad funcional** |
| F06 MIDI | mapas de controladores específicos | mapa genérico de notas/CC | **mantener** (sin hardware de prueba) |
| F06 bt | emparejamiento propio del fabricante | `android.media.midi` + `BLUETOOTH_CONNECT` | **mantener** |

## Veredicto

**shippable** por la regla del skill: must-haves 11/11, score 100 ≥ 80 y
ningún S1/S2 abierto. Aviso honesto: la paridad es de **función y lógica**, no
de audio real, MIDI real ni precisión de BPM: no hay dispositivo aquí.

No se persiguió paridad de píxeles: el color y la forma del original son su
trade dress y se cambian a propósito. Tampoco se copiaron assets, dex, `.so`,
QML ni textos.

## Top five para la próxima ronda

1. Corrida `replica-test` en dispositivo con pistas y controlador MIDI reales.
2. Validar el WAV grabado y el consentimiento de `MediaProjection` en API 29+.
3. Comprobar AudioEffect (BASS/EQ/REVERB) en varios fabricantes.
4. Medir el acierto de BPM con pistas conocidas.
5. Ajustar la rejilla de compases si el análisis detecta desfases.
