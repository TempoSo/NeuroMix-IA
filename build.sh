#!/usr/bin/env bash
# NeuroMix IA - compilacion reproducible en Linux / macOS / WSL.
# Equivalente a build.ps1:
#   ./build.sh                                  -> APK limpio (neuromix-ia.apk)
#   ./build.sh --with-motors --out-name neuromix-ia-motores
#   ./build.sh --release                        -> dex sin depuracion
#   ./build.sh --debuggable                     -> APK android:debuggable
#
# Requiere: JDK 21 (javac, jar, keytool, java) y Android SDK con
# build-tools y platforms/android-36. El SDK se busca en ANDROID_HOME,
# ANDROID_SDK_ROOT, ~/Android/Sdk y ~/Library/Android/sdk.
set -euo pipefail

WITH_MOTORS=0
RELEASE=0
DEBUGGABLE=0
OUT_NAME=""

while [ $# -gt 0 ]; do
    case "$1" in
        --with-motors|-WithMotors) WITH_MOTORS=1 ;;
        --release|-Release)        RELEASE=1 ;;
        --debuggable|-Debuggable)  DEBUGGABLE=1 ;;
        --out-name|-OutName)       shift; OUT_NAME="${1:-}" ;;
        -h|--help) sed -n '2,14p' "$0"; exit 0 ;;
        *) echo "Opcion desconocida: $1" >&2; exit 2 ;;
    esac
    shift
done

if [ -z "$OUT_NAME" ]; then
    if [ "$RELEASE" -eq 1 ]; then OUT_NAME="neuromix-ia-release"
    elif [ "$DEBUGGABLE" -eq 1 ]; then OUT_NAME="neuromix-ia-debug"
    else OUT_NAME="neuromix-ia"
    fi
fi

ROOT="$(cd "$(dirname "$0")" && pwd)"
fail() { echo "ERROR: $*" >&2; exit 1; }

# ---- 0. Localizar SDK y herramientas ----
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
for candidate in "$SDK" "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" \
                 "$HOME/Android/sdk" "/usr/lib/android-sdk" \
                 "$HOME/AppData/Local/Android/Sdk" "${LOCALAPPDATA:+$LOCALAPPDATA/Android/Sdk}"; do
    if [ -n "$candidate" ] && [ -d "$candidate/build-tools" ]; then SDK="$candidate"; break; fi
done
[ -n "$SDK" ] && [ -d "$SDK/build-tools" ] || fail "no encuentro el Android SDK (exporta ANDROID_HOME)"

# La build-tools mas nueva instalada; 36.0.0 si esta.
BT=""
if [ -d "$SDK/build-tools/36.0.0" ]; then
    BT="$SDK/build-tools/36.0.0"
else
    BT="$(ls -1d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"
    BT="${BT%/}"
fi
[ -x "$BT/aapt2" ] || fail "falta aapt2 en $BT"

ANDROID_JAR="$SDK/platforms/android-36/android.jar"
if [ ! -f "$ANDROID_JAR" ]; then
    ANDROID_JAR="$(ls -1d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)"
fi
[ -f "$ANDROID_JAR" ] || fail "falta android.jar en $SDK/platforms"

command -v javac >/dev/null || fail "falta javac (JDK 21)"
command -v keytool >/dev/null || fail "falta keytool (JDK)"
JAR_TOOL="$(dirname "$(command -v javac)")/jar"

BUILD_DIR="$ROOT/build"
CLASSES_DIR="$BUILD_DIR/classes"
DEX_DIR="$BUILD_DIR/dex"
STAGE_DIR="$BUILD_DIR/stage"

rm -rf "$CLASSES_DIR" "$DEX_DIR" "$STAGE_DIR"
mkdir -p "$CLASSES_DIR" "$DEX_DIR" "$STAGE_DIR"

# ---- 1. Java -> .class ----
SOURCES=()
while IFS= read -r f; do SOURCES+=("$f"); done < <(find "$ROOT/src" -name '*.java')
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$ANDROID_JAR" -d "$CLASSES_DIR" "${SOURCES[@]}" \
    || fail "javac fallo"

# ---- 2. Recursos ----
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD_DIR/compiled.flata" || fail "aapt2 compile fallo"

BASE_APK="$BUILD_DIR/base.apk"
AAPT_ARGS=(link -o "$BASE_APK" -I "$ANDROID_JAR"
           --manifest "$ROOT/AndroidManifest.xml"
           -R "$BUILD_DIR/compiled.flata"
           --min-sdk-version 24 --target-sdk-version 35 --auto-add-overlay)
[ "$DEBUGGABLE" -eq 1 ] && AAPT_ARGS+=(--debug-mode)
"$BT/aapt2" "${AAPT_ARGS[@]}" || fail "aapt2 link fallo"

# ---- 3. .class -> classes.dex ----
CLASS_FILES=()
while IFS= read -r f; do CLASS_FILES+=("$f"); done < <(find "$CLASSES_DIR" -name '*.class')
D8_ARGS=(--lib "$ANDROID_JAR" --min-api 24 --output "$DEX_DIR")
[ "$RELEASE" -eq 1 ] && D8_ARGS+=(--release)
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 "${D8_ARGS[@]}" "${CLASS_FILES[@]}" \
    || fail "d8 fallo"

( cd "$DEX_DIR" && "$JAR_TOOL" u0f "$BASE_APK" classes.dex ) || fail "no se pudo anadir classes.dex"

# ---- 4. Motores (opcional, ya no existe motors/ en clean-room) ----
MOTORS_ROOT="$ROOT/motors"
if [ "$WITH_MOTORS" -eq 1 ] && [ ! -d "$MOTORS_ROOT/qt" ]; then
    echo "ADVERTENCIA: directorio motors/ no encontrado (clean-room). Se compila el APK simple."
    WITH_MOTORS=0
fi

if [ "$WITH_MOTORS" -eq 1 ]; then
    LIB_STAGE="$STAGE_DIR/lib/arm64-v8a"
    mkdir -p "$LIB_STAGE"
    cp "$MOTORS_ROOT"/qt/*.so "$MOTORS_ROOT"/native/*.so "$LIB_STAGE"/
    ( cd "$STAGE_DIR" && "$JAR_TOOL" u0f "$BASE_APK" lib ) || fail "no se pudo anadir librerias nativas"

    EXTRA_DEX=()
    n=2
    while IFS= read -r d; do
        cp "$d" "$STAGE_DIR/classes$n.dex"
        EXTRA_DEX+=("classes$n.dex")
        n=$((n + 1))
    done < <(find "$MOTORS_ROOT/dex" -name '*.dex' | sort)
    if [ "${#EXTRA_DEX[@]}" -gt 0 ]; then
        ( cd "$STAGE_DIR" && "$JAR_TOOL" u0f "$BASE_APK" "${EXTRA_DEX[@]}" ) \
            || fail "no se pudo anadir dex externos"
    fi
    echo "Motores integrados: ${#EXTRA_DEX[@]} dex + librerias arm64-v8a"
fi

# ---- 5. Alinear ----
ALIGNED="$BUILD_DIR/aligned.apk"
"$BT/zipalign" -p -f 4 "$BASE_APK" "$ALIGNED" || fail "zipalign fallo"

# ---- 6. Firmar ----
KS="$BUILD_DIR/debug.jks"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
        -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" \
        -validity 10000 -keyalg RSA >/dev/null 2>&1
fi

OUT_APK="$ROOT/$OUT_NAME.apk"
SIGNER="$BT/lib/apksigner.jar"
java -jar "$SIGNER" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
    --out "$OUT_APK" "$ALIGNED" || fail "apksigner fallo"

java -jar "$SIGNER" verify --print-certs "$OUT_APK" >/dev/null || fail "verificacion de firma fallo"

SIZE="$(du -h "$OUT_APK" | cut -f1)"
echo "LISTO -> $OUT_APK ($SIZE)"
