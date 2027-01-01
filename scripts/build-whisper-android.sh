#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-/opt/android-ndk-r27c}"
WCPP_DIR="/tmp/whisper.cpp"
JNI_SRC="$ROOT_DIR/whisper-jni/whisper_jni.c"

if ! command -v cmake >/dev/null 2>&1 || ! command -v ninja >/dev/null 2>&1; then
    apt-get update -qq && apt-get install -y -qq cmake ninja-build
fi

if [ ! -d "$WCPP_DIR/.git" ]; then
    echo "Cloning ggml-org/whisper.cpp..."
    git clone --depth 1 https://github.com/ggml-org/whisper.cpp.git "$WCPP_DIR"
fi

build_abi() {
    local ABI="$1"
    local CLANG_TARGET="$2"
    local BUILD_DIR="/tmp/whisper-build-${ABI}"
    local OUT_DIR="$ROOT_DIR/app/src/main/jniLibs/${ABI}"
    local CLANG="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/${CLANG_TARGET}28-clang"

    echo "=== Building whisper.cpp JNI for ${ABI} ==="
    mkdir -p "$OUT_DIR"
    cmake -S "$WCPP_DIR" -B "$BUILD_DIR" -G Ninja \
        -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$ABI" \
        -DANDROID_PLATFORM=android-28 \
        -DCMAKE_BUILD_TYPE=Release \
        -DBUILD_SHARED_LIBS=OFF \
        -DWHISPER_BUILD_TESTS=OFF \
        -DWHISPER_BUILD_EXAMPLES=OFF \
        -DWHISPER_BUILD_SERVER=OFF \
        -DGGML_OPENMP=OFF \
        -DGGML_NATIVE=OFF \
        -DGGML_LLAMAFILE=OFF \
        -DCMAKE_POSITION_INDEPENDENT_CODE=ON

    cmake --build "$BUILD_DIR" --target whisper -j "$(nproc)"

    # Gather all static archives produced under BUILD_DIR
    mapfile -t ARCHIVES < <(find "$BUILD_DIR" -name "*.a" | sort)
    echo "Linking ${#ARCHIVES[@]} static archives into $OUT_DIR/libwhisper_jni.so"

    "$CLANG" -O3 -fPIC -shared \
        -I"$WCPP_DIR/include" \
        -I"$WCPP_DIR/ggml/include" \
        "$JNI_SRC" \
        -Wl,--whole-archive "${ARCHIVES[@]}" -Wl,--no-whole-archive \
        -llog -lm -landroid -lc++_static -lc++abi \
        -Wl,-soname,libwhisper_jni.so \
        -o "$OUT_DIR/libwhisper_jni.so"

    ls -lh "$OUT_DIR/libwhisper_jni.so"
    readelf -h "$OUT_DIR/libwhisper_jni.so" | grep -E "Class:|Machine:"
}

build_abi "arm64-v8a" "aarch64-linux-android"
build_abi "x86_64" "x86_64-linux-android"
