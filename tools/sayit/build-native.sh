#!/usr/bin/env bash
# Builds the say-it model's native library (llama.cpp + a small bridge) for arm64 phones and puts it
# in app/src/main/jniLibs, where the app build picks it up. Run again only to move to a newer llama.cpp.
#
#   ANDROID_NDK=/path/to/ndk tools/sayit/build-native.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LLAMA_COMMIT="${LLAMA_COMMIT:-4f96610}"          # the llama.cpp revision this was written against
LLAMA_DIR="${LLAMA_DIR:-$ROOT/build/llama.cpp}"
NDK="${ANDROID_NDK:-${ANDROID_NDK_HOME:-}}"
[ -n "$NDK" ] || { echo "Set ANDROID_NDK to your NDK folder (r27 or newer)"; exit 1; }

if [ ! -d "$LLAMA_DIR" ]; then
  git clone https://github.com/ggml-org/llama.cpp "$LLAMA_DIR"
  git -C "$LLAMA_DIR" checkout "$LLAMA_COMMIT"
fi

OUT="$ROOT/build/gosay-arm64"
cmake -S "$ROOT/app/src/main/cpp" -B "$OUT" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 \
  -DCMAKE_BUILD_TYPE=Release \
  -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16 \
  -DLLAMA_DIR="$LLAMA_DIR"
cmake --build "$OUT" --target gosay -j "${JOBS:-4}"

DEST="$ROOT/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$DEST"
"$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip --strip-unneeded -o "$DEST/libgosay.so" "$OUT/libgosay.so"
ls -la "$DEST/libgosay.so"
