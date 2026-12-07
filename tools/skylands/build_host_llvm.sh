#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
test -n "$ANDROID_NDK_ROOT"
SYSROOT="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
OUT="$(realpath -m "$1")"
mkdir -p "$OUT"
clang-20 --target=aarch64-linux-android30 --sysroot="$SYSROOT" -O2 -ffp-contract=off -fno-strict-aliasing -emit-llvm -c runtime/src/recomp/ops.c -Iruntime/include -o "$OUT/ops.bc"
clang++-20 $(llvm-config-20 --cxxflags) -std=c++20 -O2 -DSKYLANDS_HOST_RESEARCH=1 -Iruntime/src -Iruntime/include \
 runtime/tools/skylands_llvm.cpp runtime/src/recomp/{compile,program,decode,emit,locals}.cpp runtime/src/release.cpp runtime/src/disc/crypto.cpp \
 $(llvm-config-20 --ldflags --libs core bitreader passes aarch64codegen aarch64desc aarch64info target mc --system-libs) -lz -pthread -o "$OUT/skylands-llvm"
