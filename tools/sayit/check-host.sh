#!/usr/bin/env bash
# Builds the say-it bridge for this machine and runs it against a model file, through the same
# JNI calls the phone makes. A way to check a new llama.cpp or a prompt change without a phone.
#
#   tools/sayit/check-host.sh /path/to/model.gguf
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
LLAMA_DIR="${LLAMA_DIR:-$ROOT/build/llama.cpp}"
OUT="$ROOT/build/gosay-host"
cmake -S "$ROOT/app/src/main/cpp" -B "$OUT" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
  -DLLAMA_DIR="$LLAMA_DIR" -DHOST_STUBS="$ROOT/tools/sayit/host" > "$OUT.config.log" 2>&1 || { tail -20 "$OUT.config.log"; exit 1; }
cmake --build "$OUT" --target gosay -j "${JOBS:-4}" > "$OUT.build.log" 2>&1 || { tail -30 "$OUT.build.log"; exit 1; }
mkdir -p "$OUT/classes"
javac -d "$OUT/classes" "$ROOT/tools/sayit/host/com/gostupid/launcher/sayit/Llama.java" "$ROOT/tools/sayit/host/HostCheck.java"
java -Djava.library.path="$OUT" -cp "$OUT/classes" HostCheck "$1" "$ROOT/app/src/main/assets/sayit"
