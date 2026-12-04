---
name: NeuroMix Réplica (comportamiento propio)
description: Usar cuando se pida replicar la UI o el funcionamiento del APK de djay dentro de NeuroMix. Analiza el original solo como referencia, implementa código propio, compila los APKs y los sube a gofile. Nunca copia binarios ni salta licencias.
---

# Flujo de réplica para NeuroMix

Esta skill vive **solo en este proyecto** (`.opencode/skills/neuromix-replica/`).
No afecta a otros proyectos de OpenCode.

## Reglas fijas (no negociables)

1. El APK de referencia se usa **únicamente para entender comportamiento**:
   nombres de controles, orden de botones, flujo del Automix, estilos, cola.
2. **Prohibido** copiar `.dex`, `.so`, `resources.arsc`, QML, imágenes, fuentes ni
   cualquier recurso del original. Prohibido también `System.loadLibrary`/JNI hacia
   sus motores o cualquier parche de licencia/premium.
3. Se mantiene intacto el motor propio: `MediaPlayer` + `AudioAnalyzer` +
   `WaveformView`. Java puro, Views programáticas, sin Gradle/Compose/Kotlin.
4. Todo se escribe en `src/com/neuromix/ai/` con nombres propios.

## Flujo de trabajo

1. Leer `replica/ROADMAP.md` (estado y plan), `replica/djay-referencia.md`
   (qué hace el original) y el anexo D de `replica/build-log.md` (mapa del
   Automix) para no repetir trabajo ya hecho.
2. Mapear la interacción pedida: qué botón hace qué, cuándo dispara, qué muestra.
3. Implementar la capacidad con clases nuevas o extendiendo las existentes
   (`AutomixController`, `DeckView`, `Library`, `Track`, `MainActivity`).
4. Añadir una línea de `Última acción:` cuando haya una interacción nueva, para
   poder verificar el comportamiento desde el móvil sin PC.
5. Compilar siempre las dos variantes:

   ```powershell
   .\build.ps1
   .\build.ps1 -WithMotors -OutName neuromix-ia-motores
   ```

6. Regenerar `neuromix-fuentes.zip` con `git archive --format=zip -o
   neuromix-fuentes.zip HEAD` (incluye `src/`, `res/`, `AndroidManifest.xml`,
   `build.ps1`, `README.md`, `replica/` y `motors/README.md` +
   `motors/DIAGNOSTICO.md`).
7. Subir los tres archivos a gofile con `curl.exe -X POST
   https://store5.gofile.io/contents/uploadfile -F "file=@<ruta>"` y verificar
   `downloadPage` con un `curl.exe -o NUL -w "%{http_code}" -L`.
8. Responder siempre en español informal, con tabla de links y aviso explícito
   si no hubo prueba en dispositivo real.

## Entrega

El usuario no puede acceder al PC desde Android: **nunca** dar solo una ruta local.
Siempre entregar link de descarga verificado (HTTP 200).
