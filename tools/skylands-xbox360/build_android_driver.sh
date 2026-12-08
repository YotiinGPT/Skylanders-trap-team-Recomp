#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Public pinned AdrenoTools build; no third-party driver blobs.
set -euo pipefail
: "${ANDROID_NDK_HOME:?NDK r28c required}"
stage="$(realpath "${1:?existing native stage directory}")"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
pin=8fae8ce254dfc1344527e05301e43f37dea2df80
subpin=aa3975893d83ef1bc84c321ec60c65fbf1287887
git init -q "$work/tools"
git -C "$work/tools" remote add origin https://github.com/bylaws/libadrenotools.git
git -C "$work/tools" fetch --quiet --depth=1 origin "$pin"
git -C "$work/tools" checkout --quiet --detach FETCH_HEAD
test "$(git -C "$work/tools" rev-parse HEAD)" = "$pin"
git -C "$work/tools" submodule update --init --recursive --depth 1
test "$(git -C "$work/tools/lib/linkernsbypass" rev-parse HEAD)" = "$subpin"
cmake -S "$work/tools" -B "$work/build" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON -DCMAKE_CXX_STANDARD=20 \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384"
cmake --build "$work/build" --parallel 2
readelf="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
for n in libadrenotools.so libhook_impl.so libmain_hook.so libfile_redirect_hook.so libgsl_alloc_hook.so; do
  mapfile -t paths < <(find "$work/build" -type f -name "$n")
  test "${#paths[@]}" = 1
  cp "${paths[0]}" "$stage/$n"
  "$readelf" -h "$stage/$n" | grep -q AArch64
  "$readelf" -lW "$stage/$n" | python3 -c 'import sys; a=[l.split() for l in sys.stdin if l.lstrip().startswith("LOAD ")]; assert a and all(int(x[-1],16)>=16384 and (int(x[1],16)-int(x[2],16))%16384==0 for x in a)'
done
"$readelf" --dyn-syms --wide "$stage/libadrenotools.so" | grep -q ' adrenotools_open_libvulkan$'
cp "$work/tools/LICENSE" "$stage/ADRENOTOOLS-LICENSE.txt"
cp "$work/tools/lib/linkernsbypass/LICENSE" "$stage/LINKERNSBYPASS-LICENSE.txt"
printf '%s\n' "libadrenotools $pin" "liblinkernsbypass $subpin" > "$stage/DRIVER-PROVENANCE.txt"
