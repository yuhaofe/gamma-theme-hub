#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
ANDROID_JAR=""

for api in 36 35 34; do
  if [[ -f "$SDK_ROOT/platforms/android-$api/android.jar" ]]; then
    ANDROID_JAR="$SDK_ROOT/platforms/android-$api/android.jar"
    break
  fi
done

if [[ -z "$ANDROID_JAR" ]]; then
  echo "ERROR: Could not locate android.jar under $SDK_ROOT/platforms/" >&2
  exit 1
fi

BUILD_DIR="$ROOT_DIR/android/.build-classes"
OUT_JAR="$ROOT_DIR/android/libs/dual-screen.jar"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR" "$(dirname "$OUT_JAR")"

javac --release 11 \
  -classpath "$ANDROID_JAR" \
  -d "$BUILD_DIR" \
  "$ROOT_DIR"/android/java/com/yuhaofe/gammathemehub/*.java

jar cf "$OUT_JAR" -C "$BUILD_DIR" .
rm -rf "$BUILD_DIR"

echo "Built $OUT_JAR using $ANDROID_JAR"
