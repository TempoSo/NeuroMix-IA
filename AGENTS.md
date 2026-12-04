# NeuroMix — Instrucciones para agentes (Claude, Codex, OpenCode, Cursor)

## Proyecto
- Clon clean-room de djay (com.algoriddim.djay_free). Solo replicamos comportamiento/aspecto observable.
- Java puro + Android Views programáticas. SIN Gradle, Compose, Kotlin.
- Estado de las fases y qué toca después: `replica/ROADMAP.md` (única fuente de verdad). Si algo cambia de estado, se actualiza ahí primero.
- Documentación: solo tres documentos de proyecto. `replica/ROADMAP.md` (estado y plan), `replica/build-log.md` (historia y anexos: bugs, arquitectura, pruebas, Automix) y `replica/djay-referencia.md` (comparativa, gap y paridad). No crear `.md` nuevos de estado.
- Compilación: `.\build.ps1` (limpio) y `.\build.ps1 -WithMotors -OutName neuromix-ia-motores` (misma build, nombre aparte).
- Suite: `.\e2e\run_all.ps1` (suites JVM + `contract_checks` 33/33 + paridad 100/100).

## Reglas inamovibles
- NUNCA copiar código, recursos ni binarios del APK original de djay.
- NUNCA añadir `.so`, `.dex` ni librerías de terceros (`motors/` ya no existe).
- Siempre verificar con `dumpsys -t 40 activity top` en dispositivo real.
- Compilar siempre ambos builds antes de subir.
- Subir a gofile y verificar HTTP 200.

## Convenciones de UI
- Paleta centralizada en `Palette.java`. No hardcodear colores.
- Spacers: usar `spacer(px)` y `spacerWidth(px)` (ya corregidos con `SpaceV`/`SpaceH`).
- Decks: altura fija con `setMaxLines(1)` y `setEllipsize(END)` en `info`.
- Mini-player: usar `Space` con `onMeasure()` forzando altura 1 px.
- Los decks no deben cambiar de altura según el texto.

## Archivos clave para cambios visuales
- `src/com/neuromix/ai/Palette.java` — tema (colores, radios, tipografía)
- `src/com/neuromix/ai/MainActivity.java` — layout principal, pestañas, paneles
- `src/com/neuromix/ai/DeckView.java` — decks (plato, onda, botones, tempo, volumen)
- `src/com/neuromix/ai/WaveformView.java` — onda (colores por energía, rejilla, compases)
- `src/com/neuromix/ai/PlatterView.java` — plato giratorio

## Bugs conocidos resueltos
- BUG-03: spacerWidth sin LayoutParams → mini-player 2712px. Fix: `Space` con `onMeasure()`.
- BUG-04: spacer() sin LayoutParams → decks en altura 0. Fix: `SpaceV` con `onMeasure()`.
- BUG-05: crash al cambiar de modo (child already has parent). Fix: `detach(deckA/deckB)`.

## Clean-room
- Analizar djay solo como referencia observable.
- No copiar código, recursos, binarios ni strings del APK original.
- Verificar con hash que no haya archivos idénticos.
- No subir archivos grandes (>50MB) a GitHub.

## Flujo de trabajo
1. Editar código.
2. Compilar: `.\build.ps1` y `.\build.ps1 -WithMotors -OutName neuromix-ia-motores`.
3. Suite: `.\e2e\run_all.ps1`.
4. Instalar en móvil y verificar con `dumpsys` + OCR.
5. Subir a gofile y verificar HTTP 200.
6. Commit a GitHub.

## Notas
- No hay XML de layout: todo es programático en Java.
- Strings: `res/values/strings.xml` (pocos, la mayoría hardcodeados).
- Drawable: `resources/res/drawable/` (solo framework de Android).
- Para Claude Code: este archivo es el system prompt principal.
- Para Codex: idem.
- Para OpenCode: idem.
- Para Cursor: copiar a `.cursorrules` o hacer symlink.