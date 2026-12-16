#!/bin/bash
# Builds out/arm64-v8a/libnfkill.so with the exact command used for the shipped
# binary. With NDK 28.2.13676358 the output is byte-identical to the shipped file.
set -euo pipefail
cd "$(dirname "$0")"
NDK="${ANDROID_NDK_HOME:-$HOME/Library/Android/sdk/ndk/28.2.13676358}"
HOST=$(ls "$NDK/toolchains/llvm/prebuilt" | head -1)
BIN="$NDK/toolchains/llvm/prebuilt/$HOST/bin"
A64=third_party/And64InlineHook
[ -f "$A64/And64InlineHook.cpp" ] || ./fetch-deps.sh
mkdir -p out/arm64-v8a
"$BIN/aarch64-linux-android21-clang++" -shared -fPIC -O2 -fvisibility=hidden -static-libstdc++ \
  -o out/arm64-v8a/libnfkill.so netflix_hook.cpp "$A64/And64InlineHook.cpp" -I"$A64" -llog
"$BIN/llvm-strip" --strip-unneeded out/arm64-v8a/libnfkill.so
shasum out/arm64-v8a/libnfkill.so
