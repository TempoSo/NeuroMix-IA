#!/usr/bin/env python3
"""Comprobaciones estáticas del clon: clean-room, contratos y artefactos.

No sustituye a las pruebas en dispositivo. Se ejecuta con:
    python e2e/contract_checks.py
"""
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
passed = 0
failed = []


def check(name, ok, detail=""):
    global passed
    if ok:
        passed += 1
        print("PASS  " + name)
    else:
        failed.append(name + " :: " + detail)
        print("FAIL  " + name + " :: " + detail)


def sdk_root():
    """SDK de Android en Windows, Linux o macOS."""
    candidates = []
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(var):
            candidates.append(Path(os.environ[var]))
    local = os.environ.get("LOCALAPPDATA")
    if local:
        candidates.append(Path(local) / "Android" / "Sdk")
    home = Path.home()
    candidates.append(home / "Android" / "Sdk")
    candidates.append(home / "Library" / "Android" / "sdk")
    for c in candidates:
        if c.is_dir():
            return c
    return Path("")


def find_apksigner():
    """apksigner del SDK, sea .bat (Windows) o script (Linux/macOS)."""
    sdk = sdk_root()
    if not sdk.is_dir():
        return None
    tools = sorted((d for d in (sdk / "build-tools").glob("*") if d.is_dir()),
                   key=lambda d: [int(x) if x.isdigit() else 0
                                  for x in re.split(r"[.-]", d.name)],
                   reverse=True)
    for bt in tools:
        for name in ("apksigner.bat", "apksigner"):
            p = bt / name
            if p.exists():
                return p
    return None


def text(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


def main():
    src = ROOT / "src"
    java_files = list(src.rglob("*.java"))
    sources = "\n".join(p.read_text(encoding="utf-8") for p in java_files)

    # 1. Clean-room
    forbidden = ["System.loadLibrary", "com.algoriddim", "DexClassLoader",
                 "PathClassLoader", "resources.arsc"]
    hits = [p for p in forbidden if p in sources]
    check("clean-room: sin carga de binarios ni código del original", not hits,
          "encontrado: " + ", ".join(hits))
    binaries = [str(p.relative_to(ROOT)) for p in src.rglob("*")
                if p.suffix.lower() in {".so", ".dex", ".arsc"}]
    check("clean-room: src sin .so/.dex/.arsc", not binaries, str(binaries))

    # 2. Contrato AutomixController.Host implementado en MainActivity
    controller = text("src/com/neuromix/ai/AutomixController.java")
    block = controller.split("interface Host {", 1)[1].split("}", 1)[0]
    methods = re.findall(r"\b(\w+)\s*\(", block)
    activity = text("src/com/neuromix/ai/MainActivity.java")
    missing = [m for m in methods if not re.search(
        r"\b" + re.escape(m) + r"\s*\(", activity)]
    check("contrato Host completo en MainActivity", not missing,
          "faltan: " + ", ".join(missing))

    # 3. Rango de tempo configurable de punta a punta
    deck = text("src/com/neuromix/ai/DeckView.java")
    check("tempo: DeckView usa tempoMin/tempoMax", "tempoMin" in deck
          and "setTempoRange" in deck
          and "getProgress() + 70" not in deck)
    check("tempo: MainActivity.clamp usa el rango", "Math.max(tempoMin" in activity)
    check("tempo: AutomixController.setTempoRange", "void setTempoRange" in controller)

    # 4. MIDI con API pública
    midi = text("src/com/neuromix/ai/MidiControl.java")
    check("MIDI: usa android.media.midi", "android.media.midi.MidiManager" in midi
          and "MidiOutputPort" in midi)
    check("MIDI: MainActivity implementa MidiControl.Host",
          "MidiControl.Host" in activity
          and "public void onMidiNote" in activity
          and "public void onMidiControl" in activity)

    # 4b. REC con mixdown real (API 29+) y servicio en primer plano.
    rec = text("src/com/neuromix/ai/RecService.java")
    check("REC: usa MediaProjection p+AudioPlaybackCapture",
          "AudioPlaybackCaptureConfiguration" in rec
          and "MediaProjectionManager" in rec
          and "addMatchingUid" in rec)
    check("REC: escribe WAV con cabecera propia",
          "RIFF" in rec and "writeHeader" in rec and "WAVE" in rec)
    check("REC: servicio en primer plano",
          "startForeground" in rec and "FOREGROUND_SERVICE" in text("AndroidManifest.xml")
          and 'foregroundServiceType="mediaProjection"' in text("AndroidManifest.xml"))
    check("REC: MainActivity puentea consentimiento y parada",
          "REQ_REC_PROJECTION" in activity
          and "RecService.ACTION_START" in activity
          and "RecService.ACTION_STOP" in activity)

    manifest = text("AndroidManifest.xml")
    check("manifiesto: BLUETOOTH_CONNECT y midi opcional",
          "BLUETOOTH_CONNECT" in manifest and "android.software.midi" in manifest
          and 'required="false"' in manifest)
    check("manifiesto: minSdk 24", 'minSdkVersion="24"' in manifest)

    # 4c. Rediseño visual: tema neutro, mini-player y Automix dedicado.
    check("UI: superficies grafito + acento dosificado",
          "0xFF121212" in text("src/com/neuromix/ai/Palette.java")
          and "0xFF1A1A1A" in text("src/com/neuromix/ai/Palette.java"))
    check("UI: safe area superior e inferior",
          "getDisplayCutout" in activity
          and "getSystemWindowInsetTop" in activity
          and "getSystemWindowInsetBottom" in activity)
    check("UI: mini-player y Now Playing",
          "buildMiniPlayer" in activity and "buildNowPlaying" in activity
          and "boolean showDecks = mode == MODE_CLASSIC || mode == MODE_STARTER" in activity)
    check("UI: consola solo en STARTER/CLASSIC",
          "showDecks ? View.GONE : View.VISIBLE" in activity
          and 'action("ABRIR DECKS COMPLETOS"' in activity)
    check("UI: paneles con altura mínima",
          "private void addPanel(LinearLayout body, View panel)" in activity
          and "panel.setMinimumHeight(dp(120))" in activity)
    check("UI: párrafos sin recorte",
          "private TextView paragraph(" in activity
          and "tv.setEllipsize(null)" in activity
          and "tv.setLayoutParams(matchWidth())" in activity)
    check("UI: botones con margen interior",
          "b.setPadding(dp(10), dp(6), dp(10), dp(6))" in activity
          and "p.setMargins(dp(2), dp(2), dp(6), dp(2))" in activity)
    check("UI: onda con rango dinámico y drop en segundos",
          "float span = Math.max(0.0008f, peak - floor)" in text(
              "src/com/neuromix/ai/WaveformView.java")
          and "wave.setDropMark(result.durationSec > 0 ? (float) result.dropSec" in text(
              "src/com/neuromix/ai/DeckView.java"))
    check("UI: biblioteca con chips y overflow",
          "showLibraryMenu" in activity and "PopupMenu" in activity
          and "libFilterButtons" in activity)
    check("UI: duración máxima y estilos extra",
          "MAX_SONG_OPTIONS" in controller and "setMaxSongIndex" in activity
          and "BACKSPIN" in controller and "REVERSE" in controller
          and "ALEATORIO" in controller)

    # 5. Skills solo locales
    skills = ROOT / ".opencode" / "skills"
    local = [d.name for d in skills.iterdir() if d.is_dir()]
    check("skills: pack replica instalado en el proyecto",
          "neuromix-replica" in local
          and sum(1 for n in local if n.startswith("replica-")) >= 11,
          str(local))

    # 6. Artefactos
    for apk, minimum in [("neuromix-ia.apk", 100_000),
                         ("neuromix-ia-motores.apk", 100_000)]:
        p = ROOT / apk
        check("artefacto " + apk, p.exists() and p.stat().st_size >= minimum,
              str(p.stat().st_size if p.exists() else "falta"))

    # clean-room: motors/ ya no existe, ningun APK debe llevar librerias nativas
    for apk in ("neuromix-ia.apk", "neuromix-ia-motores.apk"):
        p = ROOT / apk
        if not p.exists():
            continue
        with zipfile.ZipFile(p) as z:
            native = [n for n in z.namelist() if n.endswith(".so")]
        check("clean-room: " + apk + " sin .so", not native, str(native[:3]))
    zip_path = ROOT / "neuromix-fuentes.zip"
    if zip_path.exists():
        with zipfile.ZipFile(zip_path) as z:
            names = z.namelist()
        check("zip: incluye MidiControl.java y replica/",
              any(n.endswith("MidiControl.java") for n in names)
              and any("replica/features.csv" in n for n in names))
    else:
        check("zip: incluye MidiControl.java y replica/", False, "falta el zip")

    signer = find_apksigner()
    if signer:
        result = subprocess.run([str(signer), "verify", str(ROOT / "neuromix-ia.apk")],
                                capture_output=True, text=True)
        check("firma: apksigner verify limpio", result.returncode == 0,
              (result.stderr or result.stdout)[:200])
    else:
        check("firma: apksigner disponible", False,
              "no encuentro apksigner en " + str(sdk_root()))

    # 7. Matriz y contraste
    rows = [r for r in text("replica/features.csv").splitlines()[1:] if r.strip()]
    valid = all(r.split(",")[4] in {"yes", "no", "partial", "skip"} for r in rows)
    must = [r for r in rows if r.split(",")[2] == "must"]
    check("features.csv: valores válidos y must completos", valid
          and all(r.split(",")[4] == "yes" for r in must))
    contrast = ROOT / ".opencode" / "skills" / "replica-design" / "contrast.py"
    result = subprocess.run([sys.executable, str(contrast),
                             str(ROOT / "replica" / "design" / "tokens.json")],
                            capture_output=True, text=True)
    check("contraste WCAG AA", result.returncode == 0,
          (result.stdout or result.stderr)[-200:])

    print("\n%d passed, %d failed" % (passed, len(failed)))
    for f in failed:
        print("  - " + f)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
