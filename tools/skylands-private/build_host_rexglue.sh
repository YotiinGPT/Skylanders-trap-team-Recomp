#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Builds only the open-source host tool. No game data or generated title code.
set -euo pipefail
rev=6126550abb9f863b06f1382323abfe5e3bbad4b0
dest=${1:?pass a new SDK checkout directory}
[[ ! -e "$dest" && ! -L "$dest" ]]
: "${CC:=clang-18}"
: "${CXX:=clang++-18}"
export CC CXX
command -v "$CC"
command -v "$CXX"
# Match the pinned SDK's own architecture presets; its x86 memory
# primitives require SSSE3/SSE4.1, included in the x86-64-v2 baseline.
case "$(uname -m)" in
  x86_64) arch=linux-amd64; march=-march=x86-64-v2 ;;
  aarch64) arch=linux-arm64; march=-march=armv8-a ;;
  *) echo "Unsupported host architecture" >&2; exit 1 ;;
esac
git init "$dest"
git -C "$dest" remote add origin https://github.com/tsapZ/rexglue-sdk.git
git -C "$dest" fetch --depth=1 origin "$rev"
git -C "$dest" checkout --detach FETCH_HEAD
test "$(git -C "$dest" rev-parse HEAD)" = "$rev"
git -C "$dest" submodule update --init --recursive --depth 1
cmake -S "$dest" -B "$dest/build-host" -G Ninja \
  -DCMAKE_C_COMPILER="$CC" -DCMAKE_CXX_COMPILER="$CXX" \
  -DCMAKE_C_FLAGS="$march" -DCMAKE_CXX_FLAGS="$march" \
  -DCMAKE_BUILD_TYPE=Release -DREXGLUE_USE_VULKAN=ON \
  -DREXGLUE_ENABLE_TRACY=OFF -DREXGLUE_ENABLE_FIDELITYFX=OFF \
  -DREXGLUE_BUILD_NATIVE_GPU=OFF -DREXGLUE_BUILD_TESTS=OFF
cmake --build "$dest/build-host" --target rexglue --parallel "${JOBS:-2}"

tool="$dest/out/$arch/rexglue"
test -x "$tool"
"$tool" codegen --help
echo "Host recompiler built: $tool (no title codegen performed)"
