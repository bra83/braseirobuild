#!/usr/bin/env bash
set -euo pipefail
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
ndk="$ANDROID_HOME/ndk/27.2.12479018"
test -f "$ndk/build/cmake/android.toolchain.cmake"
git clone --depth 1 --branch b5401 https://github.com/ggml-org/llama.cpp.git "$tmp/llama"
cmake -S qa/native -B "$tmp/android" -DLLAMA_SOURCE="$tmp/llama" -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_static
cmake --build "$tmp/android" -j 2 --target eco_generate
mkdir -p app/src/main/jniLibs/arm64-v8a app/src/main/assets/llm
cp "$tmp/android/eco_generate" app/src/main/jniLibs/arm64-v8a/libeco_generate_qwen3.so
cp "$tmp/llama/LICENSE" app/src/main/assets/llm/llama-qwen3-license.txt
printf '%s\n' 'Qwen3-1.7B-Q4_K_M — optional separately imported weights' 'Source: https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF' 'Revision: daeb8e2' 'SHA256: d2387ca2dbfee2ffabce7120d3770dadca0b293052bc2f0e138fdc940d9bc7b5' 'llama.cpp b5401; synthetic host probe 48591019333; clinical validation: false' > app/src/main/assets/llm/qwen3-attribution.txt
file app/src/main/jniLibs/arm64-v8a/libeco_generate_qwen3.so
python3 - <<'PY'
from pathlib import Path
elf=Path('app/src/main/jniLibs/arm64-v8a/libeco_generate_qwen3.so').read_bytes()[:64]
assert elf[:4]==b'\x7fELF' and elf[4]==2 and elf[5]==1 and int.from_bytes(elf[18:20],'little')==183
print('PASS separate Qwen3 ARM64 runtime')
PY
