#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# XDroid360 source-first baseline: exact upstream runtime/renderer; no game data.
set -euo pipefail
: "${ANDROID_NDK_HOME:?Use upstream NDK 27.3.13750724}"
skylands_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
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
# Optional host-side XenonRecomp toolchain; no XEX or generated game code is included.
if [[ "${SKYLANDS_XDROID_HOST_CODEGEN:-0}" == 1 ]]; then
  xenon_src="$work/xdroid360/recomp/tools/XenonRecomp"
  test "$(git -C "$xenon_src" rev-parse HEAD)" = ddd128bcca99fe8bfbb99bea583c972351fa6ace
  cmake -S "$xenon_src" -B "$work/xenon-host" -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_STANDARD=17 -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++ -DCMAKE_CXX_FLAGS=-fms-extensions 2>&1 | tee "$work/report/xenon-host-configure.log"
  cmake --build "$work/xenon-host" --target XenonRecomp XenonAnalyse --parallel 2 2>&1 | tee "$work/report/xenon-host-build.log"
  host="$work/report/host-tools"
  mkdir -p "$host/licenses"
  cp "$work/xenon-host/XenonRecomp/XenonRecomp" "$host/"
  cp "$work/xenon-host/XenonAnalyse/XenonAnalyse" "$host/"
  cp "$xenon_src/XenonUtils/ppc_context.h" "$host/"
  cp "$xenon_src/LICENSE.md" "$host/XenonRecomp-LICENSE.md"
  while IFS= read -r -d '' license; do
    rel="${license#"$xenon_src/"}"
    mkdir -p "$host/licenses/$(dirname "$rel")"
    cp "$license" "$host/licenses/$rel"
  done < <(find "$xenon_src/thirdparty" -type f \( -iname 'LICENSE*' -o -iname 'COPYING*' -o -iname 'UNLICENSE*' \) -print0)
  "$host/XenonRecomp" 2>&1 | grep -q 'Usage: XenonRecomp'
  "$host/XenonAnalyse" 2>&1 | grep -q 'Usage: XenonAnalyse'
  cat > "$host/README.txt" <<'EOF'
Pinned host tools for private, local Trap Team code generation.
Source: hedge-dev/XenonRecomp at ddd128bcca99fe8bfbb99bea583c972351fa6ace
XDroid360: 68fb1c7ddcb1edfe029dbebd3268fa8baa085e37
Runtime submodule: 4f86f897abe2264bcc82cb5044a4f249f4671852
No XEX, generated title code, game assets, signing material or APK is included.

Usage (private workspace only):
  XenonAnalyse <private>/game/default.xex <private>/config/trapteam_switch_tables.toml
  XenonRecomp <private>/config/trapteam.toml <host-tools>/ppc_context.h
EOF
  (cd "$host" && sha256sum XenonRecomp XenonAnalyse ppc_context.h > SHA256SUMS)
  echo HOST_XENONRECOMP_AND_ANALYSE_READY > "$work/report/host-codegen-status.txt"
fi
# Opt-in integration compile; keep upstream baseline path unchanged.
if [[ "${SKYLANDS_XDROID_PORTAL_INTEGRATION:-0}" == 1 ]]; then
  psrc="$skylands_root/tools/skylands-xdroid-portal"
  isrc="$skylands_root/tools/skylands-xdroid-integration"
  git init -q "$work/portal"
  git -C "$work/portal" remote add origin https://github.com/tsapZ/skylanders-portal.git
  git -C "$work/portal" fetch --depth=1 origin f4baa9ddbd0a278b991e33dea8e629d1fbd20889
  git -C "$work/portal" checkout --detach FETCH_HEAD
  test "$(git -C "$work/portal" rev-parse HEAD)" = f4baa9ddbd0a278b991e33dea8e629d1fbd20889
  # Fail fast on host page sizes that cannot represent the 0xE0000000 +0x1000 alias.
  # This does not add 16 KiB support; it avoids reserving guest memory before refusal.
  python3 -I "$isrc/patch_host_page_preflight.py" --self-test
  python3 -I "$isrc/patch_host_page_preflight.py" --root "$work/xdroid360"
  echo "HOST_PAGE_PREFLIGHT_APPLIED_OR_VERIFIED" > "$work/report/host-page-preflight.txt"
  # Test generic ANSI comparison and the XAM non-controller ABI on the host.
  c++ -std=c++20 -O2 -I"$isrc" "$isrc/ansi_compare_test.cpp" -o "$work/ansi-compare-test"
  "$work/ansi-compare-test"
  echo ANSI_COMPARE_TEST_OK > "$work/report/ansi-compare-test.txt"
  c++ -std=c++20 -O2 -I"$isrc" "$isrc/xam_noncontroller_abi_test.cpp" -o "$work/xam-noncontroller-abi-test"
  "$work/xam-noncontroller-abi-test"
  echo XAM_NONCONTROLLER_ABI_TEST_OK > "$work/report/xam-noncontroller-abi-test.txt"
  c++ -std=c++20 -O2 -I"$isrc" "$isrc/xam_offline_test.cpp" -o "$work/xam-offline-test"
  "$work/xam-offline-test"
  echo XAM_OFFLINE_STATE_TEST_OK > "$work/report/xam-offline-test.txt"
  python3 -I "$isrc/patch_rtl.py" recomp/DAORecomp/kernel/xboxkrnl_rtl.cpp
  c++ -std=c++20 -O2 -I"$isrc" "$isrc/save_quarantine_test.cpp" -o "$work/save-quarantine-test"
  "$work/save-quarantine-test"
  echo SAVE_QUARANTINE_TEST_OK > "$work/report/save-quarantine-test.txt"
  python3 -I "$isrc/patch_content.py" recomp/DAORecomp/kernel/xam.cpp
  c++ -std=c++20 -O2 -I"$isrc" "$isrc/apc_record_test.cpp" -o "$work/apc-record-test"
  "$work/apc-record-test"
  echo APC_RECORD_TEST_OK > "$work/report/apc-record-test.txt"
  python3 -I "$isrc/patch_apc_delivery.py" recomp/DAORecomp/kernel/thread.cpp
  # Only add title-specific sources at the build boundary. Do not change
  # donor renderer, guest memory, SDL or audio code.
  cat >> android/app/src/main/cpp/CMakeLists.txt <<CMAKE

set(PORTAL_ROOT "$work/portal")
add_subdirectory("$psrc" "\${CMAKE_BINARY_DIR}/skylands-portal")
target_sources(daodroid-runtime PRIVATE "$isrc/xam_imports.cpp" "$isrc/kernel_imports.cpp" "$isrc/xam_offline_imports.cpp" "$isrc/apc_imports.cpp")
target_include_directories(daodroid-runtime PRIVATE "$isrc")
target_link_libraries(daodroid-runtime PUBLIC skylands-portal)
CMAKE
  cp "$work/portal/LICENSE" "$work/report/PORTAL-LICENSE.txt"
  if [[ "${SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS:-0}" == 1 ]]; then
    prof="$skylands_root/tools/skylands-xdroid-profile"
    python3 -I "$prof/prepare_diagnostic.py" "$work/xdroid360" | tee "$work/report/profile-patch.log"
    cat >> android/app/src/main/cpp/CMakeLists.txt <<'CMAKE'

target_compile_definitions(daodroid-runtime PRIVATE SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS=1)
target_compile_definitions(dao-front PRIVATE SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS=1)
CMAKE
    cp "$prof/build_info_trapteam.cpp" "$work/report/"
    cp "$work/xdroid360/recomp/DAORecompLib/build_info.h" "$work/report/"
    cp "$prof/scan_shader_candidates.py" "$work/report/"
    cp "$work/xdroid360/toolchain/shaderlib/xdroid360_shaderlib.cpp" "$work/report/"
    echo DIAGNOSTIC_ONLY_NOT_RUNNABLE > "$work/report/profile-status.txt"
  fi
fi
# Match the upstream profile build, not a Skylands/DS2 patched SDK.
cmake -G Ninja -S android/app/src/main/cpp -B "$work/build" \
  "-DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release -DXDROID360_PROFILE_BUILD=ON 2>&1 | tee "$work/report/configure.log"
cmake --build "$work/build" --target native-renderer --parallel 2 2>&1 | tee "$work/report/native-renderer.log"
echo XDROID360_NATIVE_RENDERER_COMPILED | tee "$work/report/renderer-status.txt"
cmake --build "$work/build" --target daodroid-runtime dao-front --parallel 2 2>&1 | tee "$work/report/runtime.log"
if [[ "${SKYLANDS_XDROID_PORTAL_INTEGRATION:-0}" == 1 ]]; then
  ndk_bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
  archive="$work/build/runtime/libdaodroid-runtime.a"
  "$ndk_bin/llvm-nm" -C --defined-only "$archive" > "$work/report/runtime-symbols.txt"
  for symbol in GetRaw GetRawEx SetRaw SetRawEx; do
    grep -E " T __imp__XamInputNonController${symbol}\\(" "$work/report/runtime-symbols.txt"
  done
  if [[ "${SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS:-0}" == 1 ]]; then
    "$ndk_bin/llvm-nm" -C -u "$archive" "$work/build/libdao-front.a" > "$work/report/diagnostic-undefined.txt"
    if grep -E ' U __imp__sub_[0-9A-Fa-f]+' "$work/report/diagnostic-undefined.txt"; then
      echo "Residual donor hooks; audit rather than stub" >&2
      exit 1
    fi
    echo DAO_STATIC_HOOK_REFERENCES_REMOVED > "$work/report/static-hook-status.txt"
  fi
  cp "$work/build/skylands-portal/libskylands-portal.a" "$work/report/"
  cp "$archive" "$work/report/"
  echo XDROID360_XAM_IMPORTS_COMPILED | tee "$work/report/runtime-status.txt"
  for symbol in ExAllocatePoolWithTag ExAllocatePoolTypeWithTag ExFreePool XeCryptSha NtPulseEvent RtlCompareStringN _snprintf XamLoaderSetLaunchData XamLoaderGetLaunchDataSize XamLoaderGetLaunchData XamInputGetKeystroke XamInputGetKeystrokeEx XamUserGetDeviceContext XamContentDelete KeInitializeApc KeInsertQueueApc KeRemoveQueueApc; do
    grep -E " T __imp__${symbol}\\(" "$work/report/runtime-symbols.txt"
  done
  # Compile the SDL shared library explicitly and export all profile archives.
  cmake --build "$work/build" --target SDL3-shared --parallel 2 2>&1 | tee "$work/report/sdl-build.log"
  python3 -I "$isrc/export_link_inputs.py" "$work/xdroid360" "$work/build" "$work/report/link-inputs" "$ndk_bin/llvm-nm"
else
  echo XDROID360_UPSTREAM_RUNTIME_COMPILED | tee "$work/report/runtime-status.txt"
fi
# No runnable Trap Team profile, APK, private game code, or signing key here.
# DAO is only the upstream compile baseline, not a game to be shipped in Skylands.
