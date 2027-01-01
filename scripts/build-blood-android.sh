#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BLOOD_DIR="$ROOT_DIR/blood-core"
OUT_DIR="$ROOT_DIR/app/src/main/jniLibs/arm64-v8a"
NDK="${ANDROID_NDK_HOME:-/opt/android-ndk-r27c}"
CLANG="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android28-clang"

export PATH="/root/.blood/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
export ANDROID_NDK_HOME="$NDK"

mkdir -p "$OUT_DIR" /tmp/malnote-blood-build/host

echo "[1/4] Checking and testing Blood core..."
(cd "$BLOOD_DIR" && blood check && blood test)

echo "[2/4] Building Linux x64 smoke-test cdylib + running C-ABI test..."
(cd "$BLOOD_DIR" && blood build --release --emit cdylib --emit-header /tmp/malnote-blood-build/host/malnote_core.h -o /tmp/malnote-blood-build/host/libmalnote_core.so)
clang -O2 -I/tmp/malnote-blood-build/host "$BLOOD_DIR/jni/test_c_abi.c" /tmp/malnote-blood-build/host/libmalnote_core.so -Wl,-rpath,/tmp/malnote-blood-build/host -lm -o /tmp/malnote-blood-build/test_c_abi
/tmp/malnote-blood-build/test_c_abi

echo "[3/4] Cross-compiling Blood core for android-arm64..."
(cd "$BLOOD_DIR" && blood build --release --target android-arm64 --emit cdylib --emit-header /tmp/malnote-blood-build/malnote_core.h -o "$OUT_DIR/libmalnote_core.so")

echo "[4/4] Cross-compiling JNI bridge libmalnote_jni.so..."
"$CLANG" -O2 -fPIC -shared \
    -I/tmp/malnote-blood-build \
    "$BLOOD_DIR/jni/malnote_jni.c" \
    "$OUT_DIR/libmalnote_core.so" \
    -Wl,-rpath,'$ORIGIN' \
    -Wl,-soname,libmalnote_jni.so \
    -o "$OUT_DIR/libmalnote_jni.so"

echo "Built Android arm64-v8a libraries:"
ls -lh "$OUT_DIR/libmalnote_core.so" "$OUT_DIR/libmalnote_jni.so"
readelf -h "$OUT_DIR/libmalnote_core.so" | grep -E "Class:|Machine:"
readelf -h "$OUT_DIR/libmalnote_jni.so" | grep -E "Class:|Machine:"
