# Componentes — NeuroMix IA (Android Views)

Los roles vienen de `tokens.json` y se aplican en `Palette.java`. No se usa
ningún icono, fuente ni color del original.

## ActionButton (`MainActivity.action()`)
- variantes: normal (`line` + `text`), activo (`highlight` + `onAccent`)
- estados: default, selected, pressed, sin datos, en carga
- tokens: `bg line/highlight`, `text text/on-accent`, `radius sm`, `type sm`
- a11y: texto visible, target ≥ 32dp, `setContentDescription` pendiente en FX
- usado en: S01, S02, S06, S07

## DeckView
- variantes: `compact` (S01/S03), `classic` (S04)
- estados: sin pista, cargando, analizado, sonando, pausado, error de URI
- tokens: acento A/B en plato y onda, `surface-alt` fondo, `muted` metadata
- a11y: botones PLAY/CUE reales, SeekBar con progreso visible
- usado en: S01, S03, S04

## WaveformView + marcadores
- variantes: onda, head, rango start/end/transición
- estados: sin datos, analizado, reproduciendo
- tokens: acento del deck, `line` para relleno, `text` para head
- a11y: no táctil todavía; información duplicada en `autoStatus`
- usado en: S01, S04

## PlatterView
- variantes: A, B; gira con `positionSec`
- estados: quieto, girando
- tokens: `accent-a`/`accent-b`
- usado en: todos los decks

## SeekBar
- variantes: tempo 70–130 (0..60), beats 4–32 (0..28), cross 0–100, offset 0–15
- estados: idle, dragging, animado por Automix
- tokens: `accent` para el thumb, `line` para la pista
- a11y: rango numérico mostrado en un TextView adjacent
- usado en: S01, S05, S06

## StatusText
- variantes: `autoStatus`, `aiStatus`, `lastAction`
- estados: idle, progreso, listo, error, acción completada
- tokens: `text` / `muted`
- usado en: S01, S06

## TrackRow
- variantes: biblioteca, cola, historial
- estados: favorite/no favorite, en cola/fuera, analizado/sin analizar
- tokens: `text`, `muted`, `accent` para ♥
- usado en: S02

## UpNextCard
- variantes: vacío, con siguiente + N en cola
- estados: sin pistas, cola cargada, transición en curso
- tokens: `highlight` heading, `text` detalle
- usado en: S01

## Pendiente (Fase 3/4)
FX Pad, REC button y SettingsRow: mismos roles, con `danger` para borrar y
`success` para grabación activa. Sin recursos del original.
