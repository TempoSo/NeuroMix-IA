# Test plan — NeuroMix IA (Android, clean-room)

Adaptación del plan de `replica-test` a una app Android sin backend. No hay
servidor local, Playwright ni cuentas: la automatización cubre la **lógica del
Automix en JVM** (`e2e/AutomixLogicTest.java`) y los **contratos/artefactos**
(`e2e/contract_checks.py`). Lo demás queda como checklist manual en dispositivo.

Ejecución:

```powershell
.\e2e\run_all.ps1
```

## F01 — Iniciar Automix desde cero

- **F01-H1** (happy): BIBLIOTECA → agregar 2 canciones → AUTOMIX → `INICIAR`.
  Esperado: suena el deck A (o B si aleatorio), `UP NEXT` muestra la otra pista,
  `Última acción: AUTOMIX INICIADO · deck X`. **Automatizado** (arranque, tick).
- **F01-E1** (edge): 0 pistas en biblioteca → `INICIAR`. Esperado: mensaje
  “Agrega al menos 2 pistas…”, sin crash.
- **F01-E2** (edge): 1 sola pista → `INICIAR`. Esperado: mensaje, sin crash.
- **F01-E3** (edge): títulos con acentos, emoji y >80 caracteres → se listan,
  se guardan y no rompen la lista (scroll horizontal).
- **F01-E4** (edge): mover/borrar el archivo original (URI expirada) → error
  controlado, no cierre de la app.
- **F01-E5** (edge): doble toque rápido en `INICIAR` → estado coherente
  (inicia/detiene), sin dos timers activos.
- **F01-E6** (edge): enviar la app a segundo plano durante la transición →
  el `Handler` sigue, biblioteca se guarda en `onPause`.
- **F01-N1** (negative): denegar permiso de `ACTION_OPEN_DOCUMENT` → vuelve al
  modo anterior sin crash.

## F02 — Disparar transición manual

- **F02-H1**: cargar y analizar A y B → `TRANSICIÓN`. Esperado: cross A→B,
  `Deck B al mando`, pista A al historial. **Automatizado** (6 aserciones).
- **F02-E1**: un deck sin analizar → mensaje “Carga y analiza dos pistas”.
- **F02-E2**: crossfader en 0 o 100 → transición parte del extremo y termina
  en el opuesto. **Automatizado** (cross final = 100).
- **F02-E3**: estilo `FRENO` → baja el tempo del saliente y lo restaura al final.
- **F02-E4**: pulsar `DETENER` a mitad de transición → solo suena un deck y el
  cross vuelve al lado saliente. **Automatizado** (BUG-01, corregido).
- **F02-E5**: cambiar estilo durante la transición → no rompe; aplica en la
  siguiente.
- **F02-E6**: `REPETIR OFF` → tras la transición el automix se detiene.
  **Automatizado**.
- **F02-E7**: estilo `ALEATORIO` → elige uno de los nueve estilos reales y lo
  anuncia; nunca anuncia “ALEATORIO” como estilo efectivo. **Automatizado**.
- **F02-E8**: estilo `BACKSPIN` → baja el tempo del saliente a mitad y lo restaura
  al terminar. **Automatizado**.

## F03 — Preparar la siguiente pista (Up Next)

- **F03-H1**: `+COLA`, arrastrar dentro de `UP NEXT`, ver tarjeta en AUTOMIX
  y el mini-player fijo abajo.
- **F03-E1**: cola vacía → `prepareIncoming()` conserva la pista cargada.
- **F03-E2**: `ALEATORIO` elige la pista que ya suena → `next(excludeA,
  excludeB)` la evita.
- **F03-E3**: `REPETIR ON` encadena; `OFF` para tras una transición.
- **F03-E4**: reiniciar la app → biblioteca, cola, favoritos e historial
  vuelven desde `neuromix_library`.
- **F03-E5**: arrastrar un tema al extremo de la cola → se reordena sin índices
  negativos y se persiste.
- **F03-H2**: chips `TODO/FAV/RECIENTES` y menú `⋮` → filtran y ejecutan
  ANALIZAR/ALEATORIO/REPETIR/LIMPIAR sin saturar la pantalla.

## F04 — SYNC BPM, DROP, pads y rango

- **F04-H1**: `ANALIZAR` → `SYNC BPM` → `DROP`. Esperado: BPM de B igual al de
  A, salto al drop en ambos decks.
- **F04-E1**: BPM no fiable → “No se detectó BPM fiable.”
- **F04-E2**: rango `60–140`,sync 180 % → se limita a 140 %. **Automatizado**.
- **F04-E3**: `AUTO-SYNC OFF` → no toca el tempo. **Automatizado**.
- **F04-E4**: pad: primer toque guarda posición, segundo salta, mantener
  pulsado borra.
- **F04-E5**: cambiar `TEMPO:` mientras suena → SeekBar se re-mapea y conserva
  el porcentaje anterior.

## F05 — FX / Pads, REC y ajustes

- **F05-H1**: `BASS/EQ/REVERB` ON/OFF por deck; `REC` iniciar → aceptar captura
  → WAV en `Music/` + registro con marca de tiempo → `COPIAR LOG`; `AJUSTES`
  cambiar curva, rango y tope de canción.
- **F05-E1**: dispositivo sin `AudioEffect` → audio sigue sonando, sin crash.
- **F05-E4**: rechazar el permiso de `MediaProjection` → cae a registro de
  sesión, sin crash y con aviso.
- **F05-E5**: API < 29 → `REC` usa solo registro (sin botón de captura).
- **F05-E6**: detener la grabación con la app en segundo plano → el
  `ForegroundService` cierra la cabecera WAV y libera `AudioRecord`.
- **F05-E2**: `LIMPIAR HIST.` con historial vacío → no crash.
- **F05-E3**: curva `CORTE` con cross al 50 % → un deck enmudece al otro.
- **F05-N1**: portapapeles bloqueado por el sistema → mensaje, sin crash.

## F06 — Control MIDI genérico

- **F06-H1**: conectar controlador USB/BT → `MIDI conectado: …`; nota 44 →
  PLAY, CC1 → cross, CC74 → tempo.
- **F06-E1**: sin dispositivo → “Sin dispositivos MIDI…”; la pantalla táctil
  sigue funcionando.
- **F06-E2**: Android 12+ sin `BLUETOOTH_CONNECT` → solicitud de permiso; al
  concederlo se conecta.
- **F06-E3**: desconectar el controlador en caliente → “MIDI desconectado”.
- **F06-N1**: dispositivo con 0 puertos de salida → mensaje, sin crash.

## Checklist manual (requiere dispositivo)

- [ ] Instalar `neuromix-ia.apk` y conceder acceso a archivos de audio.
- [ ] Ver acentos Monet reales cambiando el wallpaper (fondo grafito fijo; ojo:
      `recreate()` corta la reproducción; ver “a comprobar” en `bugs.md`).
- [ ] Comprobar safe area con notch y barra de gestos en BIBLIOTECA/AUTOMIX.
- [ ] Confirmar ANALIZAR sobre una pista real y precisión del BPM.
- [ ] Grabar una transición real con `REC` y reproducir el WAV resultante.
- [ ] Escuchar `BASS/EQ/REVERB` en un dispositivo que los soporte.
- [ ] Probar MIDI con un controlador genérico (USB OTG y Bluetooth).
- [ ] Rotar pantalla / volumes / notificaciones durante una transición.

## Resultado de la automatización

| Suite | Casos | Pass | Fail |
| --- | --- | --- | --- |
| `AutomixLogicTest` (JVM) | 22 | 22 | 0 |
| `contract_checks.py` (estático) | 31 | 31 | 0 |
| Paridad `parity.py` | 29 features | 100 % | — |

Cobertura manual: F01-E1..E6, F02-E1/E3/E5, F03-H1/H2/E1/E4/E5, F04-H1/E1/E4/E5,
F05-H1/E1/E2/E3/E4/E5/E6/N1 y F06 completo. Sin dispositivo no se marcan como pasados.
