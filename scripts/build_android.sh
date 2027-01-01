#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
JNILIBS_DIR="$ROOT_DIR/android/app/src/main/jniLibs"

echo "[1/4] Checking Blood toolchain..."
if ! command -v blood >/dev/null 2>&1; then
    echo "Error: 'blood' compiler not found. Install Blood v0.0.25 first:"
    echo "  curl -fsSLO https://github.com/anomalyco/blood/raw/HEAD/tools/install/install.sh && sh install.sh --version 0.0.25"
    exit 1
fi

cd "$ROOT_DIR"

echo "[2/4] Fetching dependencies, running blood check & blood test..."
blood pkg fetch
blood check
blood test

echo "[3/4] Cross-compiling Blood core cdylib for Android arm64-v8a..."
mkdir -p "$JNILIBS_DIR/arm64-v8a"
rm -rf "$JNILIBS_DIR/x86_64"

# arm64-v8a (Blood 0.0.25 targets android-arm64, API 28+)
blood build core --target android-arm64 --emit cdylib --release -o "$JNILIBS_DIR/arm64-v8a/libclash_sub_core.so"

echo "[4/4] Building Android APK..."
cd "$ROOT_DIR/android"
if [ -x "./gradlew" ]; then
    ./gradlew assembleRelease
else
    gradle assembleRelease
fi

echo "Done! APK output under android/app/build/outputs/apk/release/"
