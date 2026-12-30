#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
JNILIBS_DIR="$ROOT_DIR/android/app/src/main/jniLibs"

echo "[1/4] Checking Blood toolchain..."
if ! command -v blood >/dev/null 2>&1; then
    echo "Error: 'blood' compiler not found. Install Blood v0.0.25 first:"
    echo "  curl -fsSLO https://github.com/anomalyco/blood/raw/HEAD/tools/install/install.sh && sh install.sh"
    exit 1
fi

cd "$ROOT_DIR"

echo "[2/4] Running blood check & blood test..."
blood check
blood test

echo "[3/4] Cross-compiling Blood core cdylib for Android ABIs..."
mkdir -p "$JNILIBS_DIR/arm64-v8a" "$JNILIBS_DIR/x86_64"

# arm64-v8a (真机主流架构)
blood build core --target aarch64-linux-android --crate-type cdylib -o "$JNILIBS_DIR/arm64-v8a/libclash_sub_core.so"

# x86_64 (Android 模拟器)
blood build core --target x86_64-linux-android --crate-type cdylib -o "$JNILIBS_DIR/x86_64/libclash_sub_core.so"

echo "[4/4] Building Android APK..."
cd "$ROOT_DIR/android"
if [ -x "./gradlew" ]; then
    ./gradlew assembleRelease
else
    gradle assembleRelease
fi

echo "Done! APK output under android/app/build/outputs/apk/release/"
