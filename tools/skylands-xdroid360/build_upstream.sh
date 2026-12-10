#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# XDroid360 source-first baseline: exact upstream runtime/renderer; no game data.
set -euo pipefail
: "${ANDROID_NDK_HOME:?Use upstream NDK 27.3.13750724}"
work="$(realpath -m "${1:?new build directory required}")"
test ! -e "$work"
mkdir -p "$work/report"
pin=68fb1c7ddcb1edfe029dbebd3268fa8baa085e37
git init -q "$work/xdroid360"
git -C "$work/xdroid360" remote add origin https://github.com/udarmolota/XDroid360.git
git -C "$work/xdroid360" fetch --depth=1 origin "$pin"
git -C "$work/xdroid360" checkout --detach FETCH_HEAD
test "$(git -C "$work/xdroid360" rev-parse HEAD)" = "$pin"
git -C "$work/xdroid360" submodule update --init --recursive
test "$(git -C "$work/xdroid360/recomp" rev-parse HEAD)" = 4f86f897abe2264bcc82cb5044a4f249f4671852
cd "$work/xdroid360"
grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*27\.3\.13750724[[:space:]]*$' "$ANDROID_NDK_HOME/source.properties"
printf '%s\n' "$pin" > "$work/report/XDROID360_SOURCE_COMMIT"
git submodule status --recursive > "$work/report/SUBMODULES.txt"
cp LICENSE "$work/report/XDROID360-LICENSE.txt"
cp NOTICE.md "$work/report/XDROID360-NOTICE.md"
cp native-renderer/LICENSE "$work/report/NATIVE-RENDERER-LICENSE.txt"
cp native-renderer/NOTICE.md "$work/report/NATIVE-RENDERER-NOTICE.md"
python3 -I scripts/fetch_build_sources.py 2>&1 | tee "$work/report/dependencies.log"
# Match the upstream profile build, not a Skylands/DS2 patched SDK.
cmake -G Ninja -S android/app/src/main/cpp -B "$work/build" \
  "-DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release -DXDROID360_PROFILE_BUILD=ON 2>&1 | tee "$work/report/configure.log"
cmake --build "$work/build" --target native-renderer --parallel 2 2>&1 | tee "$work/report/native-renderer.log"
echo XDROID360_NATIVE_RENDERER_COMPILED | tee "$work/report/renderer-status.txt"
cmake --build "$work/build" --target daodroid-runtime dao-front --parallel 2 2>&1 | tee "$work/report/runtime.log"
echo XDROID360_UPSTREAM_RUNTIME_COMPILED | tee "$work/report/runtime-status.txt"
# No runnable Trap Team profile, APK, private game code, or signing key here.
# DAO is only the upstream compile baseline, not a game to be shipped in Skylands.
