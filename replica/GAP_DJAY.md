# Gap visual y estructural — NeuroMix IA vs djay

Fecha: 30/11/2026. Método: capturas reales leídas con OCR de Windows +
descripción detallada del usuario + volcado de jerarquía de NeuroMix por adb.
djay dibuja en `SurfaceView`, así que no hay jerarquía Android que extraer.
**No se copia código ni recursos del original**: solo se comparan estructura,
etiquetas y comportamiento observable.

> `features.csv` marca 100 % de paridad **funcional**, pero no mide paridad
> visual ni estructural. Este documento cubre exactamente lo que falta ahí.

## Verificación en vivo (segunda pasada, 30/11)

djay ya no crashea. Capturas reales con OCR **con coordenadas** (mejoré
`tools/ocr.ps1` para leer `OcrWord.BoundingRect`). Mapa medido:

| Pantalla | Textos y posiciones reales (px sobre 1220×2712) |
| --- | --- |
| Principal | `Tap to load` A (300,401), `Tap to load` B (668,401), logo (799,1442), `MIXER v` (541,2269) |
| Menú | se abre con tap (600,150): `x` (593,182), `Acceso a PRO.` (96,871), `Más de 1000 loops…` (99,926), `REC`/`Configuración` (190,1142), `Más información` (786,928) |
| Ajustes | `configuración` (164,173), `Mi djay` (219,374), `Volumen Principal` (60,555), `Pre-Cueing` (63,796), `Salida Split` (61,918), secciones `General` (170,1285), `Sonido` (169,1428), `Automix` (168,1574), `Biblioteca` (171,1716), `Avanzado` (168,1860), `Dispositivos MIDI` (171,2006), `Ayuda Online` (168,2292), `Foro` (171,2438), `Escuela djay` (171,2580) |
| Automix | `Transición Automático` (96,557) / `Manual` (498,783), `Duración` (63,693) + `2 barras` (536,891), `Ajustar tempo Automático` (97,1136), `Área de reproducción` (60,1293), `Punto de inicio` (63,1418), `Punto final` (63,1613) con `Manual` (498,1701), `Usar punto de inicio y punto final…` (63,1814), `Tiempo máximo de reproducción` (61,1910), `Usar orden aleatorio` (63,2150), `Repetir` (63,2246) |
| Mixer expandido | `FX Crossfader FX` (195,918), `X Fundido` (243,1098), `Filter` (327,1236), `Mezcla de tempo` (195,1605), `Mezclar ahora` (518,1763), `2 barras` (537,1880), `R PRO` (876,1370) |

Correcciones a la pasada anterior: la X del paywall está en **(69,177)**,
arriba *izquierda* (no derecha), y el menú se abre en **(600,150)**, arriba
*centro*. También: djay tenía `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE`,
`WRITE_EXTERNAL_STORAGE` y `POST_NOTIFICATIONS` **denegados**; los concedí por
adb, aun así la biblioteca no abrió (sin archivos de audio / modo limitado).
El paywall PRO aparece al arrancar y se cierra con esa X.

---

## 1. Navegación y esqueleto

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Un único botón circular para abrir menú modal con tarjetas STARTER / CLASSIC / AUTOMIX + banner PRO + accesos REC / Configuración / MIDI / brillo | Fila horizontal de 7 chips (STARTER, CLASSIC, AUTOMIX, BIBLIOTECA, FX, REC, AJUSTES), sin menú modal | Estructura de navegación distinta. Falta menú de acceso rápido y control de brillo. |
| Sin barra de navegación de Android (inmersivo) | Barra de 3 botones visible | Activar `SYSTEM_UI_FLAG_IMMERSIVE_STICKY` para acercarse. |
| Título de sección centrado ("Automix", "Configuración", "Canciones") | Cabecera fija "NEUROMIX // IA LOCAL" + chip de contexto | Aceptable como identidad propia, pero la jerarquía visual es más plana. |

## 2. Vista de decks / consola

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Dos platos **grandes** lado a lado que dominan la pantalla; encima artista + título + tiempo restante (`-02:23`) | Plato de 84 px en modo compacto, letra A/B, texto "sin pista" debajo | Plato demasiado pequeño y sin metadatos de pista cargada. |
| Pestañas `1 | Mix | 2` bajo los platos (Mix activo en azul) | No existen; los modos STARTER/CLASSIC son pantallas separadas | Falta alternar deck único / mezcla dentro de la misma vista. |
| Botones `SYNC` y `SET` por deck | `SYNC BPM` global en ASISTENTE IA; no hay `SET` | Falta marcar punto cue/loop por deck y SYNC por deck. |
| BPM con decimal y pitch (`130.0`, `65.0  -22.6%`) | `BPM --`, botones `-`/`+` sin lectura numérica del pitch | Mostrar BPM con un decimal y % de pitch en tiempo real. |
| Forma de onda **multicolor** con números de compás (51, 52) y marcas rojas | Onda gris de energía, rejilla en el código pero no visible en CLASSIC | Colorear por transitorio y pintar números de compás. |
| `FX` accesible desde la consola | FX es una pestaña separada | Atajo a FX desde el deck. |
| Barra inferior `MIXER v` con crossfader | Bloque `MESA · CROSSFADER` a media pantalla | Mover el mixer a una franja inferior fija, estilo consola. |

## 3. Biblioteca

| djay | NeuroMix | Gap |
| --- | --- | --- |
| Pestañas inferiores: `Listas | Canciones | Biblioteca | Cola | Historia` (Canciones en naranja) | Chips superiores TODO / FAV / RECIENTES | Falta separar **Cola** e **Historia** como secciones propias con navegación inferior. |
| Cabecera `190 Canciones`, `7 h 30 min`, selector `Predeterminado` | Sin contador, sin duración total, sin orden configurable | Añadir resumen y selector de orden. |
| Fila: carátula, título, artista, `130 BPM`, tonalidad (`Ab 01:23`), duración, `⋮` | Fila: carátula con iniciales, título, `BPM · duración`, `⋮` | Ya se acercó; falta **artista** y **tonalidad** (el modelo `Track` no guarda key). |

## 4. Automix

djay (captura 432148) tiene bastante más configuración estructural:

- `Detener Automix` como botón principal azul.
- **Transición**: `Automático` / `Manual` y duración `< 2 barras >`.
- **Ajustar tempo**: `Automático`.
- **Área de reproducción**: Punto de inicio y Punto final, cada uno `Automático`/`Manual`.
- Checkbox `Usar punto de inicio y punto final si están disponibles`.
- `Tiempo máximo de reproducción`, `Reproducción`, `Usar orden aleatorio`, `Repetir`.

NeuroMix cubre estilos de transición, beats, shuffle/repeat y tope de canción, pero:

- No hay selectores `Automático/Manual` por parámetro.
- No hay **puntos de inicio/final** configurables en la UI (el código sí tiene marcadores).
- La duración se elige en estilos propios, no en compases con `< >`.

## 5. Ajustes

| djay (432152) | NeuroMix | Gap |
| --- | --- | --- |
| `Mi djay` | — | Falta bloque de perfil local. |
| `Volumen Principal` con deslizador | — | Falta ganancia maestra. |
| `Pre-Cueing` y `Salida Split` (toggle con explicación) | — | Faltan ambas opciones de audio. |
| Secciones `General`, `Sonido`, `Automix`, `Biblioteca`, `Avanzado`, `Dispositivos MIDI`, `Ayuda Online`, `Foro`, `Escuela` | Ajustes en una sola lista plana: tempo, curva, MIDI, reset, Analizar todo | Falta agrupar en secciones y añadir ayuda. |

## 6. Identidad visual

- djay: acento **azul** para activos, **naranja** para Canciones, tarjetas de modo de colores. NeuroMix: acento verde Monet en todo → menos jerarquía de estado.
- Plato de djay con arte de portada; NeuroMix genera carátula con iniciales (propio, bien, pero más simple).
- Tipografía y espaciado de djay más densos; NeuroMix usa tarjetas con más padding.

---

## Backlog sugerido (para seguirle)

### P0 — impacto visual inmediato
1. `DeckView.java`: plato grande cuando hay pista, con artista/título/tiempo restante sobre el plato.
2. `DeckView.java`: BPM con decimal + `% pitch`; `SYNC` y `SET` por deck.
3. `WaveformView.java`: colores por energía + números de compás visibles.
4. `MainActivity.java`: pestañas `1 | Mix | 2` y franja `MIXER` inferior fija.

### P1 — estructura que falta
5. `Library.java` / `Track.java`: campo `key` (tonalidad) y artista; cabecera con nº canciones y duración total; selector de orden.
6. `MainActivity.java`: pestañas inferiores `Listas | Canciones | Biblioteca | Cola | Historia`.
7. Automix: selectores Automático/Manual y puntos inicio/final en la UI, duración en compases con `< >`.
8. Ajustes: Volumen Principal, Pre-Cueing, Salida Split y agrupación por secciones.

### P2 — pulido
9. Menú modal con tarjetas de modo + accesos rápidos + brillo.
10. Modo inmersivo (sin barra de 3 botones).
11. Acento por estado (azul activo / naranja biblioteca) sin perder Monet.

### Fuera de alcance (clean-room)
Contenido licenciado, Neural Mix, paywalls PRO, nube/perfiles del fabricante,
logo/tipografía/recursos originales.
