#!/bin/bash
# Fetches And64InlineHook (MIT) at the pinned commit into third_party/.
set -euo pipefail
cd "$(dirname "$0")"
REV=2787585191552b291c508e7ae639557164441a13
DST=third_party/And64InlineHook
mkdir -p "$DST"
for f in And64InlineHook.cpp And64InlineHook.hpp LICENSE; do
  curl -fsSL -o "$DST/$f" "https://raw.githubusercontent.com/Rprop/And64InlineHook/$REV/$f"
done
shasum -a 256 -c <<'SUMS'
7981c000aad0633153f2d29f0be01661dc05337380db2b89be114b4c92df55d6  third_party/And64InlineHook/And64InlineHook.cpp
6e0e474aebbc540547e7f26fd4bbd3e20153adc2f5cc016d99acee47ebcbd765  third_party/And64InlineHook/And64InlineHook.hpp
SUMS
