#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Host counterpart of the pinned XDroid360 on-phone XenonRecomp. No title input in CI.
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work="$(realpath -m "${1:?new build directory required}")"
test ! -e "$work"
mkdir -p "$work/report"
xr=ddd128bcca99fe8bfbb99bea583c972351fa6ace
patch=b7bd9be312a2160b03592b5b0177047629c36d45
git init -q "$work/xr"
git -C "$work/xr" remote add origin https://github.com/hedge-dev/XenonRecomp.git
git -C "$work/xr" fetch --depth=1 origin "$xr"
git -C "$work/xr" checkout --detach FETCH_HEAD
test "$(git -C "$work/xr" rev-parse HEAD)" = "$xr"
git -C "$work/xr" submodule update --init --recursive
curl --fail --location --retry 3 "https://raw.githubusercontent.com/udarmolota/Dragon-Age-Origins-Recomp-Android/$patch/scripts/patch_recompiler.py" -o "$work/patch_recompiler.py"
printf '%s  %s\n' 73c9c1bb955d76cd709f0bf510e73694be404a821f6a1ff57d342d2ac7ec9e10 "$work/patch_recompiler.py" | sha256sum -c -
python3 -I "$work/patch_recompiler.py" "$work/xr/XenonRecomp/recompiler.cpp" | tee "$work/report/patch.log"
cp "$here/patch_trapteam_vector.py" "$work/patch_trapteam_vector.py"
python3 -I "$work/patch_trapteam_vector.py" "$work/xr/XenonRecomp/recompiler.cpp"
cmake -G Ninja -S "$work/xr" -B "$work/build" -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++ 2>&1 | tee "$work/report/configure.log"
cmake --build "$work/build" --target XenonRecomp --parallel 2 2>&1 | tee "$work/report/build.log"
tool="$work/build/XenonRecomp/XenonRecomp"
test -x "$tool"
"$tool" 2>&1 | tee "$work/report/usage.txt"
grep -q 'Usage: XenonRecomp' "$work/report/usage.txt"
cp "$tool" "$work/report/XenonRecomp"
cp "$work/xr/XenonUtils/ppc_context.h" "$work/report/ppc_context.h"
cp "$work/patch_recompiler.py" "$work/patch_trapteam_vector.py" "$work/report/"
cp "$work/xr/LICENSE.md" "$work/report/XenonRecomp-LICENSE.md"
git -C "$work/xr" submodule status --recursive > "$work/report/submodules.txt"
printf 'XenonRecomp=%s\nPatch=%s\n' "$xr" "$patch" > "$work/report/provenance.txt"
# Corresponding patched source and exact submodule sources; no game material.
tar -czf "$work/report/xenonrecomp-source.tar.gz" --exclude=.git -C "$work" xr patch_recompiler.py patch_trapteam_vector.py
(cd "$work/report"; sha256sum XenonRecomp ppc_context.h patch_recompiler.py patch_trapteam_vector.py xenonrecomp-source.tar.gz > SHA256SUMS)
echo HOST_XENONRECOMP_BUILD_OK > "$work/report/status.txt"
