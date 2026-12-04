#!/usr/bin/env bash
# Suite reproducible sin dispositivo (Linux / macOS / WSL).
# Equivalente a e2e/run_all.ps1:
#   ./e2e/run_all.sh
# 1) Suites JVM (AutomixLogic, MidiBle, MixMath, PcmTrack, Resample, TimeStretch,
#    StretchQuality, FxChain, Sections, BeatGrid, HotCues, LibraryFilter)
# 2) e2e/contract_checks.py (clean-room, contratos, artefactos)
# 3) parity.py (matriz de features)
set -euo pipefail

E2E="$(cd "$(dirname "$0")" && pwd)"
REPO="$(dirname "$E2E")"
OUT="$REPO/build/e2e"

# --- Python: en Git Bash el alias de la Microsoft Store va primero en el PATH
# --- y no ejecuta nada, asi que se prueba cada candidato de verdad.
PY=()
try_python() { "$@" -c 'import sys' >/dev/null 2>&1; }

if [ -n "${PYTHON:-}" ]; then
    PY=("$PYTHON")
elif command -v python3 >/dev/null 2>&1 && try_python python3; then
    PY=(python3)
elif command -v py >/dev/null 2>&1 && try_python py -3; then
    PY=(py -3)
elif command -v python >/dev/null 2>&1 && try_python python; then
    PY=(python)
else
    for p in "$HOME"/AppData/Local/Programs/Python/Python*/python.exe \
             /usr/bin/python3 /usr/local/bin/python3; do
        if [ -x "$p" ] && try_python "$p"; then PY=("$p"); break; fi
    done
fi
[ "${#PY[@]}" -gt 0 ] || { echo "ERROR: falta python3 (o python)" >&2; exit 1; }

rm -rf "$OUT"
mkdir -p "$OUT"

SOURCES=(
    "$E2E/stubs/android/os/Handler.java"
    "$E2E/stubs/android/util/Log.java"
    "$REPO/src/com/neuromix/ai/AutomixController.java"
    "$REPO/src/com/neuromix/ai/MidiBleCodec.java"
    "$REPO/src/com/neuromix/ai/MixMath.java"
    "$REPO/src/com/neuromix/ai/PcmFormat.java"
    "$REPO/src/com/neuromix/ai/Resample.java"
    "$REPO/src/com/neuromix/ai/Wsola.java"
    "$REPO/src/com/neuromix/ai/Biquad.java"
    "$REPO/src/com/neuromix/ai/SchroederReverb.java"
    "$REPO/src/com/neuromix/ai/DeckFx.java"
    "$REPO/src/com/neuromix/ai/PcmTrack.java"
    "$REPO/src/com/neuromix/ai/Camelot.java"
    "$REPO/src/com/neuromix/ai/Sections.java"
    "$REPO/src/com/neuromix/ai/BeatGrid.java"
    "$REPO/src/com/neuromix/ai/HotCues.java"
    "$REPO/src/com/neuromix/ai/LibraryFilter.java"
    "$E2E/AutomixLogicTest.java"
    "$E2E/MidiBleCodecTest.java"
    "$E2E/MixMathTest.java"
    "$E2E/PcmTrackTest.java"
    "$E2E/ResampleTest.java"
    "$E2E/TimeStretchTest.java"
    "$E2E/StretchQualityTest.java"
    "$E2E/FxChainTest.java"
    "$E2E/SectionsTest.java"
    "$E2E/BeatGridTest.java"
    "$E2E/HotCuesTest.java"
    "$E2E/LibraryFilterTest.java"
)

javac -encoding UTF-8 -d "$OUT" "${SOURCES[@]}"

TESTS=(
    AutomixLogicTest MidiBleCodecTest MixMathTest PcmTrackTest ResampleTest
    TimeStretchTest StretchQualityTest FxChainTest SectionsTest BeatGridTest
    HotCuesTest LibraryFilterTest
)

for t in "${TESTS[@]}"; do
    java -cp "$OUT" "com.neuromix.ai.$t" || { echo "ERROR: $t fallo" >&2; exit 1; }
done

"${PY[@]}" "$E2E/contract_checks.py"

"${PY[@]}" "$REPO/.opencode/skills/replica-diff/parity.py" "$REPO/replica/features.csv"

echo "SUITE COMPLETA OK"
