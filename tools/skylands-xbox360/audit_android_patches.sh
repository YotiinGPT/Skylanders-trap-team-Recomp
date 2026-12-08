#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Audit the Android patch series against the exact Trap Team SDK. No game input.
set -euo pipefail
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
fetch() {
  git init -q "$work/$1"
  git -C "$work/$1" remote add origin "$2"
  git -C "$work/$1" fetch --quiet --depth=1 origin "$3"
  git -C "$work/$1" checkout --quiet --detach FETCH_HEAD
  test "$(git -C "$work/$1" rev-parse HEAD)" = "$3"
}
fetch trap https://github.com/tsapZ/TrapTeamRecomp.git 1e331c308f97e40d1c3bf5b9c9482e3cbce9bf51
fetch sdk https://github.com/tsapZ/rexglue-sdk.git 6126550abb9f863b06f1382323abfe5e3bbad4b0
fetch rayman https://github.com/XDanfr/RaymanOriginsRecomp.git c1bf7b90e95d476e63aa4a0b077905ff6dbde9bd
test "$(git -C "$work/trap" ls-tree HEAD thirdparty/rexglue-sdk | awk '{print $3}')" = "$(git -C "$work/sdk" rev-parse HEAD)"
test "$(git -C "$work/trap" ls-tree HEAD thirdparty/skylanders-portal | awk '{print $3}')" = "f4baa9ddbd0a278b991e33dea8e629d1fbd20889"
test -f "$work/trap/trapteamrecomp_manifest.toml"
test -f "$work/trap/config/default.toml"
test -f "$work/rayman/LICENSE"
test -f "$work/sdk/LICENSE"
echo "Trap Team dependency pins verified."
# Do not apply the null GPU patches: Xenos/Vulkan is the target backend.
# The packed-device patch is also deferred until the import format is decided.
patch_dir="$work/rayman/android/rexglue-patches"
shopt -s nullglob
for number in 0001 0002 0005; do
  patches=("$patch_dir/$number-"*.patch)
  test "${#patches[@]}" -eq 1
  patch="${patches[0]}"
  echo "::group::Checking $(basename "$patch")"
  apply_args=()
  if [[ "$number" == 0001 ]]; then
    # The SDK has a newer per-handle MultiWaiter and an extra LockMutex path.
    # Rebase the Bionic change separately rather than replacing that code.
    apply_args+=(--exclude=src/core/threading_posix.cpp)
  fi
  if ! git -C "$work/sdk" apply --check "${apply_args[@]}" "$patch"; then
    echo "::error::Patch $number needs rebasing on the pinned Trap Team SDK; subsequent patches not assessed."
    echo "::endgroup::"
    exit 1
  fi
  git -C "$work/sdk" apply "${apply_args[@]}" "$patch"
  if [[ "$number" == 0001 ]]; then
    python3 "$(dirname "${BASH_SOURCE[0]}")/adapt_bionic_threads.py" "$work/sdk"
  fi
  echo "Applied cleanly in temporary checkout (not compiled)."
  echo "::endgroup::"
done
echo "Patch 0006 deferred: pinned SDK already has a different event-driven MultiWaiter; device performance is unverified."
echo "Selected patch stack applies. Android compilation and Vulkan presentation are not validated."

# Android NDK r28 libc++ lacks floating-point from_chars. Keep integer parsing intact.
python3 - "$work/sdk/src/system/shader_constant_overrides.cpp" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
s = p.read_text()
old = """bool ParseFloat(std::string_view s, float& out) {
  if (s.empty()) return false;
  auto r = std::from_chars(s.data(), s.data() + s.size(), out);
  return r.ec == std::errc() && r.ptr == s.data() + s.size();
}"""
new = """bool ParseFloat(std::string_view s, float& out) {
#if defined(__ANDROID__)
  // Classic locale and no whitespace skipping; decimal debug constants only.
  if (s.empty() || s.front() == '+') return false;
  std::istringstream stream{std::string(s)};
  stream.imbue(std::locale::classic());
  float value{};
  if (!(stream >> std::noskipws >> value) || !stream.eof() ||
      !std::isfinite(value)) return false;
  out = value;
  return true;
#else
  if (s.empty()) return false;
  auto r = std::from_chars(s.data(), s.data() + s.size(), out);
  return r.ec == std::errc() && r.ptr == s.data() + s.size();
#endif
}"""
assert s.count(old) == 1, "Pinned float parser changed"
assert s.count("#include <charconv>") == 1
p.write_text(s.replace(old, new).replace("#include <charconv>", "#include <charconv>\\n#include <cmath>\\n#include <locale>\\n#include <sstream>"))
PY

# NDK r28 libc++ lacks atomic_ref; use the existing synchronized Xenos path.
python3 "$(dirname "${BASH_SOURCE[0]}")/adapt_xenos_shared_memory.py" "$work/sdk"

# Optional cross-build in the same disposable checkout. No game files or uploads.
if [[ "${1:-}" == "--build-android" ]]; then
  : "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the pinned NDK}"
  git -C "$work/sdk" submodule update --init --recursive --depth 1
  cmake -S "$work/sdk" -B "$work/build" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 \
    -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release \
    -DREXGLUE_USE_VULKAN=ON -DREXGLUE_USE_D3D12=OFF \
    -DREXGLUE_BUILD_NATIVE_GPU=OFF -DREXGLUE_BUILD_TESTS=OFF \
    -DREXGLUE_ENABLE_TRACY=OFF -DREXGLUE_ENABLE_FIDELITYFX=OFF
  cmake --build "$work/build" --target rexruntime rexgpu-xenos --parallel 2
  for lib in librexruntime.so librexgpu-xenos.so; do
    mapfile -t matches < <(find "$work/sdk/out" "$work/build" -type f -name "$lib" 2>/dev/null | sort -u)
    test "${#matches[@]}" -eq 1
    readelf -h "${matches[0]}" | tee "$work/$lib.header"
    grep -Eq 'Machine:.*AArch64' "$work/$lib.header"
    readelf -d "${matches[0]}"
  done
  echo "ARM64 runtime and Xenos plugin linked; no device execution or game boot tested."
fi
