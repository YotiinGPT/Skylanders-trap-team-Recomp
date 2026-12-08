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
