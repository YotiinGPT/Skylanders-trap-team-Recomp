#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
: "${ANDROID_NDK_HOME:?NDK 27.3.13750724 required}"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work="$(realpath -m "${1:?new build directory required}")"
test ! -e "$work"
mkdir -p "$work/report"
pin=f4baa9ddbd0a278b991e33dea8e629d1fbd20889
git init -q "$work/portal"
git -C "$work/portal" remote add origin https://github.com/tsapZ/skylanders-portal.git
git -C "$work/portal" fetch --depth=1 origin "$pin"
git -C "$work/portal" checkout --detach FETCH_HEAD
test "$(git -C "$work/portal" rev-parse HEAD)" = "$pin"
printf '%s\n' "$pin" > "$work/report/PORTAL_SOURCE_COMMIT"
cp "$work/portal/LICENSE" "$work/report/PORTAL-LICENSE.txt"
cmake -S "$here" -B "$work/host" -G Ninja -DPORTAL_ROOT="$work/portal" -DCMAKE_BUILD_TYPE=Release
cmake --build "$work/host" --parallel 2
ctest --test-dir "$work/host" --output-on-failure | tee "$work/report/host-tests.txt"
grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*27\.3\.13750724[[:space:]]*$' "$ANDROID_NDK_HOME/source.properties"
cmake -S "$here" -B "$work/android" -G Ninja -DPORTAL_ROOT="$work/portal" \
  "-DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release
cmake --build "$work/android" --parallel 2 | tee "$work/report/android-build.txt"
readelf="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
"$readelf" -h -lW "$work/android/libskylands-portal-linkcheck.so" | tee "$work/report/elf.txt"
grep -q AArch64 "$work/report/elf.txt"
awk '/LOAD/{if($NF!="0x4000" && $NF!="0x10000")exit 1; n++} END{if(!n)exit 1}' "$work/report/elf.txt"
# Static library is the future integration input; shared ELF is only a link check.
cp "$work/android/libskylands-portal.a" "$work/android/libskylands-portal-linkcheck.so" "$work/report/"
printf '%s\n' "PORTAL_ARM64_LINK_OK" > "$work/report/status.txt"
