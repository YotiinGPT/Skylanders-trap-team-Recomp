#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Standalone redistributable Android compiler components only.
# No game input, game output, Android platform SDK or signing keys.
set -euo pipefail
ndk="$(realpath "${1:?installed NDK r28c}")"
out="$(realpath -m "${2:?new archive path}")"
test ! -e "$out"
grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*28\.2\.13676358[[:space:]]*$' "$ndk/source.properties"
src="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
test -x "$src/bin/clang++"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
dst="$work/android-ndk-r28c-arm64"
tool="$dst/toolchains/llvm/prebuilt/linux-x86_64"
mkdir -p "$tool/bin" "$tool/lib" "$tool/sysroot/lib" "$dst/build"
cp "$ndk/source.properties" "$dst/"
cp -a "$ndk/build/cmake" "$dst/build/"
cp -a "$ndk/meta" "$dst/"
# Preserve all license and provenance files from the NDK/toolchain root.
shopt -s nullglob
notices=("$ndk"/NOTICE* "$ndk"/LICENSE* "$ndk"/COPYING*)
test "${#notices[@]}" -gt 0
cp -a "${notices[@]}" "$dst/"
notices=("$src"/NOTICE* "$src"/LICENSE* "$src"/COPYING* "$src"/AndroidVersion* "$src"/clang_source_info*)
if (( ${#notices[@]} )); then cp -a "${notices[@]}" "$tool/"; fi
# Retain symlink targets, permissions and names for the LLVM tools.
python3 - "$src" "$tool" <<'PY'
import os, shutil, sys
from pathlib import Path
src, dst = map(Path, sys.argv[1:])
def copy(rel):
    p, q = src / rel, dst / rel
    if q.exists() or q.is_symlink():
        return
    q.parent.mkdir(parents=True, exist_ok=True)
    if p.is_symlink():
        dest = p.resolve(strict=True)
        if not dest.is_relative_to(src):
            raise RuntimeError("Tool dependency outside pinned compiler tree")
        copy(dest.relative_to(src))
        q.symlink_to(os.path.relpath(dst / dest.relative_to(src), q.parent))
    else:
        shutil.copy2(p, q)
for name in ("clang", "clang++", "ld.lld", "llvm-ar", "llvm-ranlib",
             "llvm-nm", "llvm-readelf", "llvm-strip", "llvm-objcopy",
             "llvm-objdump", "aarch64-linux-android28-clang",
             "aarch64-linux-android28-clang++"):
    copy(Path("bin") / name)
PY
cp -a "$src/lib/clang" "$tool/lib/"
# Compiler shared libraries, if any. No debugger or unrelated toolchains.
for libdir in lib lib64; do
  if [[ -d "$src/$libdir" ]]; then
    mkdir -p "$tool/$libdir"
    for f in "$src/$libdir/"*.so* "$src/$libdir/"*.txt; do
      cp -a "$f" "$tool/$libdir/"
    done
  fi
done
cp -a "$src/sysroot/usr" "$tool/sysroot/"
# Retain headers but omit libraries for other target architectures.
for abi in arm-linux-androideabi i686-linux-android x86_64-linux-android riscv64-linux-android; do
  rm -rf "$tool/sysroot/usr/lib/$abi"
done
# Fail if the isolated compiler is not actually usable for Android.
cat > "$work/check.cpp" <<'CPP'
#include <expected>
#include <format>
#include <arm_neon.h>
extern "C" int skylands_arm64_toolchain_check(int n) {
    std::expected<int, int> value = n;
    return vgetq_lane_s32(vdupq_n_s32(*value), 0);
}
CPP
"$tool/bin/clang++" --target=aarch64-linux-android28 --sysroot="$tool/sysroot" \
  -std=c++23 -shared -fPIC -Wl,-z,max-page-size=16384 "$work/check.cpp" -o "$work/check.so"
"$tool/bin/llvm-readelf" -h "$work/check.so" | grep AArch64
"$tool/bin/llvm-readelf" -lW "$work/check.so" | grep LOAD
cat > "$dst/SKYLANDS-TOOLCHAIN.txt" <<'EOF'
Open-source standalone LLVM/Bionic/libc++ cross-compiler components,
selected from Android NDK r28c (28.2.13676358), Linux x86-64 host.
Only arm64-v8a libraries retained. Android API 28 compile/link verified.
Retained upstream licenses/NOTICE files govern use and redistribution.
Official source information and source/build instructions:
https://android.googlesource.com/platform/ndk/+/refs/heads/ndk-release-r28/
https://android.googlesource.com/toolchain/llvm_android/
https://android.googlesource.com/platform/bionic/
https://github.com/llvm/llvm-project
No game code, Android Java SDK, or proprietary assets included.
This is not the complete NDK distribution.
EOF
mkdir -p "$(dirname "$out")"
tar -C "$work" -czf "$out" "$(basename "$dst")"
(cd "$(dirname "$out")"; sha256sum "$(basename "$out")" > "$(basename "$out").sha256")
