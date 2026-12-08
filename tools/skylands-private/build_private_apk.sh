#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Owner's workstation only. Never publish the resulting APK or logs.
set -euo pipefail
umask 077
[[ -z "${CI:-}" && -z "${GITHUB_ACTIONS:-}" ]] || { echo "Private build forbidden in CI"; exit 2; }
scripts="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work="$(realpath "${1:?pass private workspace produced by prepare_private_codegen.py}")"
mode="${2:-all}"
case "$mode" in
  all|--native-only|--package-only) ;;
  *) echo "usage: $0 private-workspace [--native-only|--package-only]" >&2; exit 2 ;;
esac
: "${ANDROID_NDK_HOME:?set Android NDK r28c}"
NDK="$ANDROID_NDK_HOME"
grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*28\.2\.13676358[[:space:]]*$' "$NDK/source.properties"
python3 - "$work" "$scripts" <<'PY'
import pathlib, sys, hashlib
sys.path.insert(0, sys.argv[2])
from prepare_private_codegen import SUPPORTED_XEX_HASHES
p = pathlib.Path(sys.argv[1]).resolve()
assert not any((a / ".git").exists() for a in (p, *p.parents))
assert (p / "generated/default/sources.cmake").is_file()
assert (p / "generated/default/codegen.build.stamp").is_file()
assert hashlib.file_digest((p / "rom/default.xex").open("rb"), "sha256").hexdigest() in SUPPORTED_XEX_HASHES
PY
out="$work/android-private"
sdk="$out/deps/sdk"
stage="$out/stage/lib/arm64-v8a"
if [[ "$mode" != --package-only ]]; then
# Use a new output dir; never clobber a previous local build.
mkdir -m 700 "$out"
if [[ -n "${SKYLANDS_DEPS_ARCHIVE:-}" ]]; then
  archive="$(realpath "$SKYLANDS_DEPS_ARCHIVE")"
  # Only a trusted artifact from the exact public-source workflow.
  (cd "$(dirname "$archive")"; sha256sum -c "$(basename "$archive").sha256")
  mkdir -m 700 "$out/deps"
  python3 - "$archive" "$out/deps" <<'PY'
import sys, tarfile
from pathlib import Path
archive, target = map(Path, sys.argv[1:])
with tarfile.open(archive, "r:gz") as t:
    t.extractall(target, filter="data")
for name in ("sdk", "portal"):
    assert (target / name / "CMakeLists.txt").is_file()
# The verified source-only archive deliberately excludes Git metadata.
# Retain the SDK's missing-submodule check, but check the extracted content.
cmake = target / "sdk/thirdparty/CMakeLists.txt"
text = cmake.read_text()
old = '    if(NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/${submodule}/.git")'
new = ('    file(GLOB _skylands_members "${CMAKE_CURRENT_SOURCE_DIR}/${submodule}/*")\n'
       '    if(NOT _skylands_members)')
if text.count(old) != 1:
    raise RuntimeError("Unexpected pinned SDK submodule check")
cmake.write_text(text.replace(old, new))
PY
else
  bash "$scripts/../skylands-xbox360/audit_android_patches.sh" --prepare-private-deps "$out/deps" > "$out/deps.log" 2>&1
fi
sdk="$out/deps/sdk"
portal="$out/deps/portal"
# Upstream uses this exact submodule path.
mkdir -p "$work/thirdparty"
portal_dest="$work/thirdparty/skylanders-portal"
if [[ -d "$portal_dest" && ! -L "$portal_dest" ]]; then rmdir "$portal_dest"; fi
ln -s "$portal" "$portal_dest"
python3 "$scripts/adapt_private_game.py" "$work"
precompiled_args=()
if [[ -n "${SKYLANDS_PRECOMPILED_OBJECT:-}" ]]; then
  obj="$(realpath "$SKYLANDS_PRECOMPILED_OBJECT")"
  python3 - "$obj" <<'PY'
from pathlib import Path
import sys
p = Path(sys.argv[1])
with p.open("rb") as f:
    h = f.read(64)
assert h[:6] == b"\x7fELF\x02\x01" and h[16:20] == b"\x01\x00\xb7\x00", "Expected little-endian ELF64 AArch64 relocatable object"
assert not any((x / ".git").exists() for x in p.parents), "Keep game object outside Git"
PY
  precompiled_args+=("-DSKYLANDS_PRECOMPILED_OBJECT=$obj")
fi
cmake -S "$work" "${precompiled_args[@]}" -B "$out/build" -G Ninja \
  -DREXSDK_DIR="$sdk" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DREXGLUE_RECOMP_DEBUG_INFO=none -DCMAKE_CXX_SCAN_FOR_MODULES=OFF \
  -DCMAKE_BUILD_TYPE=Release -DREXGLUE_USE_VULKAN=ON -DREXGLUE_USE_D3D12=OFF \
  -DREXGLUE_BUILD_NATIVE_GPU=OFF -DREXGLUE_ENABLE_TRACY=OFF -DREXGLUE_ENABLE_FIDELITYFX=OFF \
  -DREXGLUE_BUILD_TESTS=OFF -DSKYLANDERS_PORTAL_TESTS=OFF > "$out/configure.log" 2>&1
cmake --build "$out/build" --target trapteamrecompiled --parallel "${JOBS:-2}" > "$out/build.log" 2>&1
# Stage the actual title library, not a fake or placeholder implementation.
mkdir -p "$out/stage/lib/arm64-v8a" "$out/classes" "$out/dex"
stage="$out/stage/lib/arm64-v8a"
for name in libtrapteamrecompiled.so librexruntime.so librexgpu-xenos.so; do
  mapfile -t candidates < <(find "$out/build" -type f -name "$name")
  test "${#candidates[@]}" -ge 1
  # Staged duplicates are expected, but they must be identical.
  for candidate in "${candidates[@]}"; do cmp "${candidates[0]}" "$candidate"; done
  cp "${candidates[0]}" "$stage/$name"
done
ndk_bin="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
cp "$ndk_bin/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$stage/"
for lib in "$stage/"*.so; do
  "$ndk_bin/bin/llvm-readelf" -h "$lib" | grep -q AArch64
done
"$ndk_bin/bin/llvm-nm" -D --defined-only "$stage/libtrapteamrecompiled.so" > "$out/game-exports.txt"
grep -Eq '[[:space:]]SDL_main$' "$out/game-exports.txt"
python3 "$scripts/../skylands-xbox360/verify_runtime_elf.py" "$stage" "$ndk_bin/sysroot/usr/lib/aarch64-linux-android/28" --readelf "$ndk_bin/bin/llvm-readelf" --game
bash "$scripts/../skylands-xbox360/build_android_driver.sh" "$stage"
touch "$out/native-verified.stamp"
fi
test -f "$out/native-verified.stamp"
if [[ "$mode" == --native-only ]]; then
  echo "Private title ARM64 libraries built and verified; no APK generated."
  exit 0
fi
# APK packaging can be done separately after native compilation.
# Signing identity is provisioned once, outside any source checkout.
: "${SKYLANDS_KEYSTORE:?set path to persistent private keystore}"
: "${SKYLANDS_KEY_ALIAS:?set persistent key alias}"
: "${SKYLANDS_KS_PASS:?set keystore password privately}"
: "${SKYLANDS_KEY_PASS:?set key password privately}"
: "${SKYLANDS_CERT_SHA256:?set expected signing certificate SHA-256}"
: "${SKYLANDS_VERSION_CODE:?set integer greater than previous release}"
: "${SKYLANDS_VERSION_NAME:?set release version name}"
export SKYLANDS_KS_PASS SKYLANDS_KEY_PASS SKYLANDS_VERSION_CODE SKYLANDS_CERT_SHA256
keystore="$(realpath "$SKYLANDS_KEYSTORE")"
test -f "$keystore"
python3 - "$keystore" "$work" <<'PY'
from pathlib import Path
import os, re, sys
key, work = map(Path, sys.argv[1:])
if key.is_relative_to(work) or any((p / ".git").exists() for p in key.parents):
    raise SystemExit("Keep the persistent signing key outside build workspaces and Git checkouts")
code = os.environ["SKYLANDS_VERSION_CODE"]
if not re.fullmatch(r"[1-9][0-9]{0,9}", code) or int(code) > 2100000000:
    raise SystemExit("Invalid versionCode")
if not re.fullmatch(r"[0-9a-fA-F]{64}", os.environ["SKYLANDS_CERT_SHA256"]):
    raise SystemExit("Expected certificate digest must be 64 hex characters")
PY
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$SDK"
test ! -e "$out/Skylands-private-alpha.apk"
BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
JAR="$SDK/platforms/android-35/android.jar"
test -f "$JAR"
sdl_java="$sdk/thirdparty/sdl3/android-project/app/src/main/java"
test -f "$sdl_java/org/libsdl/app/SDLActivity.java"
rm -rf "$out/sdl-java"
cp -a "$sdl_java" "$out/sdl-java"
python3 "$scripts/patch_sdl_shutdown.py" "$out/sdl-java"
mapfile -t java_files < <(find "$out/sdl-java/org/libsdl/app" -name '*.java')
javac -source 8 -target 8 -classpath "$JAR" -d "$out/classes" "${java_files[@]}" "$scripts/android/"*.java
mapfile -t classes < <(find "$out/classes" -name '*.class')
"$BT/d8" --lib "$JAR" --min-api 28 --output "$out/dex" "${classes[@]}"
"$BT/aapt2" compile --dir "$scripts/android/res" -o "$out/icon-res.zip"
"$BT/aapt2" link -I "$JAR" --manifest "$scripts/android/AndroidManifest.xml" --version-code "$SKYLANDS_VERSION_CODE" --version-name "$SKYLANDS_VERSION_NAME" -o "$out/unsigned.apk" "$out/icon-res.zip"
cp "$out/dex/classes.dex" "$out/stage/"
(cd "$out/stage" && zip -0 -r ../unsigned.apk classes.dex lib)
"$BT/zipalign" -P 16 -f 4 "$out/unsigned.apk" "$out/aligned.apk"
# Fail closed if the supplied key is not the pinned identity.
"$BT/apksigner" sign --ks "$keystore" --ks-key-alias "$SKYLANDS_KEY_ALIAS" \
  --ks-pass env:SKYLANDS_KS_PASS --key-pass env:SKYLANDS_KEY_PASS \
  --out "$out/signed-check.apk" "$out/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$out/signed-check.apk" > "$out/signature.txt"
actual="$(sed -n 's/^Signer #1 certificate SHA-256 digest: //p' "$out/signature.txt")"
if [[ "${actual,,}" != "${SKYLANDS_CERT_SHA256,,}" ]]; then
  rm -f "$out/signed-check.apk"
  echo "Signing identity mismatch: refusing to release an incompatible update" >&2
  exit 1
fi
mv "$out/signed-check.apk" "$out/Skylands-private-alpha.apk"
echo "Private APK built locally: $out/Skylands-private-alpha.apk. No gameplay test yet."
