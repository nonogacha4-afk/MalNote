#!/usr/bin/env bash
set -euo pipefail

# Cross-compiles MalNote's text-only llama.cpp JNI library (arm64-v8a) for offline
# Kanana-nano-2.1B-Instruct meeting minutes summarization using Android NDK r27c.

NDK="${ANDROID_NDK_HOME:-/opt/android-ndk-r27c}"
BUILD_ROOT="/tmp/llm-build"
PROJECT_WIN="/mnt/c/Users/cail0/AndroidStudioProjects/MalNote"
SRC_CPP="$PROJECT_WIN/llm-jni/malnote_llm_jni.cpp"
OUT_SO="$PROJECT_WIN/app/src/main/jniLibs/arm64-v8a/libmalnote_llm_jni.so"
LLAMA_URL="https://huggingface.co/JunhoKang/kanana-2-o-1.3b-asr-gguf/resolve/main/llama.tar.gz"

mkdir -p "$BUILD_ROOT/wrapper"

if [ ! -f "$BUILD_ROOT/llama.tar.gz" ]; then
    echo "Downloading llama.tar.gz..."
    curl -sSL --fail -o "$BUILD_ROOT/llama.tar.gz" "$LLAMA_URL"
fi
if [ ! -d "$BUILD_ROOT/llama/include" ]; then
    mkdir -p "$BUILD_ROOT/llama"
    tar xzf "$BUILD_ROOT/llama.tar.gz" --strip-components=1 -C "$BUILD_ROOT/llama"
fi

cat > "$BUILD_ROOT/wrapper/CMakeLists.txt" <<'EOF'
cmake_minimum_required(VERSION 3.18)
project(malnote_llm_jni LANGUAGES C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

add_subdirectory(/tmp/llm-build/llama /tmp/llm-build/llama-out)

add_library(malnote_llm_jni SHARED /mnt/c/Users/cail0/AndroidStudioProjects/MalNote/llm-jni/malnote_llm_jni.cpp)
target_include_directories(malnote_llm_jni PRIVATE
    /tmp/llm-build/llama/include
    /tmp/llm-build/llama/ggml/include
)
target_compile_options(malnote_llm_jni PRIVATE -O3 -fvisibility=hidden)
target_link_libraries(malnote_llm_jni PRIVATE llama log dl m)
EOF

cmake -G Ninja -S "$BUILD_ROOT/wrapper" -B "$BUILD_ROOT/cmake-arm64" \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a \
    -DANDROID_PLATFORM=android-26 \
    -DANDROID_STL=c++_static

cmake --build "$BUILD_ROOT/cmake-arm64" --target malnote_llm_jni -j"$(nproc)"

mkdir -p "$(dirname "$OUT_SO")"
cp -f "$BUILD_ROOT/cmake-arm64/libmalnote_llm_jni.so" "$OUT_SO"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$OUT_SO"

ls -lh "$OUT_SO"
file "$OUT_SO"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf" -d "$OUT_SO" | grep NEEDED
