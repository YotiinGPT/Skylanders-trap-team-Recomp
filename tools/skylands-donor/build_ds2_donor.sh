#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Build the donor runtime first, then link the existing Trap Team portal.
# No title data, old Skylands SDK patches or private artifacts in this job.
set -euo pipefail
: "${ANDROID_NDK_HOME:?NDK r28c is required}"
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
work="$(realpath -m "${1:?new work directory required}")"
test ! -e "$work"
mkdir -p "$work"
fetch_pin() {
  git init -q "$work/$1"
  git -C "$work/$1" remote add origin "$2"
  git -C "$work/$1" fetch --depth=1 origin "$3"
  git -C "$work/$1" checkout --detach FETCH_HEAD
  test "$(git -C "$work/$1" rev-parse HEAD)" = "$3"
}
fetch_pin donor https://github.com/Lazaer-YZY/ds2-sotfs-recomp.git 7af1c924d93452c736184d80bde45c4000c828e6
fetch_pin sdk https://github.com/rexglue/rexglue-sdk.git c94f5ebdcb3c9d1a460ca48e04f9758448f8d518
git -C "$work/sdk" submodule update --init --recursive --depth 1
# Donor README explicitly requires third-party dependencies from this release.
# The public snapshot also omits top-level and most nested CMakeLists.txt.
# Preserve the exact upstream build infrastructure; donor files take precedence.
cp -a "$work/donor/sdk/." "$work/sdk/"
# The omitted donor CMake manifest comes from the desktop SDK release.
# Select the donor's Android surface source and Android NDK libraries instead
# of desktop X11/Wayland dependencies. No donor C++ source is modified.
python3 - "$work/sdk/src/ui/CMakeLists.txt" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
s = p.read_text()
old = "elseif(APPLE)\n    set(REXUI_PLATFORM_SOURCES"
assert s.count(old) == 1
s = s.replace(old, "elseif(ANDROID)\n    set(REXUI_PLATFORM_SOURCES surface_android.cpp)\n"+old)
old = "if(UNIX AND NOT APPLE)\n    find_package(PkgConfig REQUIRED)"
assert s.count(old) == 1
s = s.replace(old, "if(ANDROID)\n    target_link_libraries(rexui PUBLIC android log)\nelseif(UNIX AND NOT APPLE)\n    find_package(PkgConfig REQUIRED)")
p.write_text(s)
PY

git -C "$work/sdk" status --short > "$work/donor-overlay-status.txt"
# Check that the essential native runtime sources are exactly the donor's, not
# our earlier experimental adaptation stack.
for f in src/ui/rex_app.cpp src/ui/window_sdl.cpp src/ui/windowed_app_context_sdl.cpp src/graphics/vulkan/pipeline_cache.cpp; do
  cmp "$work/donor/sdk/$f" "$work/sdk/$f"
done
mkdir "$work/result"
cp "$work/donor-overlay-status.txt" "$work/result/"
cp "$work/donor/LICENSE" "$work/result/DS2-LICENSE.txt"
cp "$work/donor/sdk/LICENSE" "$work/result/SDK-LICENSE.txt"
printf '%s\n' 'DS2 donor 7af1c924d93452c736184d80bde45c4000c828e6' 'Original SDK infrastructure c94f5ebdcb3c9d1a460ca48e04f9758448f8d518' 'Not a byte-identical donor build: missing donor build manifests inherited from exact upstream.' > "$work/result/PROVENANCE.txt"
args=(
  -G Ninja
  "-DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake"
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28
  -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release
  -DREXGLUE_USE_VULKAN=ON -DREXGLUE_USE_D3D12=OFF
  -DREXGLUE_BUILD_TESTS=OFF -DREXGLUE_ENABLE_TRACY=OFF
  -DREXGLUE_ENABLE_FIDELITYFX=OFF
)
# Use SDK build directly rather than the DS2 game target. Do not use old
# Skylands native libraries, nor rename an FH1-specific GPU plugin.
cmake -S "$work/sdk" -B "$work/build" "${args[@]}" 2>&1 | tee "$work/result/sdk-configure.log"
cmake --build "$work/build" --target rexruntime rexgpu-xenos --parallel 2 2>&1 | tee "$work/result/sdk-build.log"
echo "DONOR_RUNTIME_COMPILED" | tee "$work/result/runtime-status.txt"
# Reuse the real existing virtual portal, not a newly designed implementation.
fetch_pin portal https://github.com/tsapZ/skylanders-portal.git f4baa9ddbd0a278b991e33dea8e629d1fbd20889
git -C "$work/portal" submodule update --init --recursive --depth 1
python3 "$root/tools/skylands-xbox360/adapt_android_portal.py" "$work/portal"
cmake -S "$root/tools/skylands-xbox360/runtime" -B "$work/portal-build" "${args[@]}" "-DREXSDK_DIR=$work/sdk" "-DPORTAL_DIR=$work/portal" 2>&1 | tee "$work/result/portal-configure.log"
cmake --build "$work/portal-build" --target skylands-portal-link-check --parallel 2 2>&1 | tee "$work/result/portal-build.log"
echo "DONOR_PORTAL_LINK_COMPILED" | tee "$work/result/portal-status.txt"
# This probe deliberately does not generate a playable APK: the game must be
# regenerated with the matching codegen, then linked/tested on the private host.
