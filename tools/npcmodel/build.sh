#!/bin/bash
# Builds the native libraries of the optional offline language model for app/src/main/jniLibs. Needed only when the bridge or the pinned source changes.
#   NDK=/path/to/android-ndk-r27d LLAMA=/path/to/llama.cpp tools/npcmodel/build.sh
# llama.cpp, MIT licence, pinned to the commit below. The weights of a model are never part of the repository or of the app.
set -euo pipefail
PIN=3829b077cece59f7c68d2a09f4f2897e6a678c6a
HERE="$(cd "$(dirname "$0")" && pwd)"; OUT="$HERE/../../app/src/main/jniLibs"; WORK="${WORK:-$(mktemp -d)}"
[ "$(git -C "$LLAMA" rev-parse HEAD)" = "$PIN" ] || { echo "llama.cpp steht nicht auf $PIN"; exit 1; }
one() { # name abi flags
  cmake -S "$HERE" -B "$WORK/$1-$2" -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$2" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release -DLLAMA_SOURCE="$LLAMA" -DNPC_NAME="$1" -DGGML_NATIVE=OFF "${@:3}"
  cmake --build "$WORK/$1-$2" --target "$1"; local to="$OUT"; [ "$2" = x86_64 ] && to="$OUT/../../debug/jniLibs"; mkdir -p "$to/$2"; cp "$WORK/$1-$2/lib$1.so" "$to/$2/"; sha256sum "$to/$2/lib$1.so"; }
one npcmodel arm64-v8a -DGGML_CPU_ARM_ARCH=armv8-a
# The same with the dot product of newer processors. Which one is loaded is decided on the phone.
one npcmodel_dot arm64-v8a -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16
# For the emulator only, and only in debug builds. SSE4.2 is what every image of Android for x86_64 guarantees.
one npcmodel x86_64 -DGGML_SSE42=ON -DGGML_AVX=OFF -DGGML_AVX2=OFF -DGGML_BMI2=OFF -DGGML_FMA=OFF -DGGML_F16C=OFF
