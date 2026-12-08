#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Owner's workstation only. Never publish the resulting APK or logs.
set -euo pipefail
umask 077
[[ -z "${CI:-}" && -z "${GITHUB_ACTIONS:-}" ]] || { echo "Private build forbidden in CI"; exit 2; }
scripts="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work="$(realpath "${1:?pass private workspace produced by prepare_private_codegen.py}")"
: "${ANDROID_NDK_HOME:?set Android NDK r28c}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$SDK"
NDK="$ANDROID_NDK_HOME"
grep -Eq '^Pkg.Revision[[:space:]]*=[[:space:]]*28\.2\.13676358[[:space:]]*$' "$NDK/source.properties"
python3 - "$work" <<'PY'
import pathlib, sys, hashlib
p = pathlib.Path(sys.argv[1]).resolve()
assert not any((a / ".git").exists() for a in (p, *p.parents))
assert (p / "generated/default/sources.cmake").is_file()
assert (p / "generated/default/codegen.build.stamp").is_file()
assert hashlib.file_digest((p / "rom/default.xex").open("rb"), "sha256").hexdigest() == "f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35"
PY
# Use a new output dir; never clobber a previous local build.
mkdir -m 700 "$work/android-private"
out="$work/android-private"
bash "$scripts/../skylands-xbox360/audit_android_patches.sh" --prepare-private-deps "$out/deps" > "$out/deps.log" 2>&1
sdk="$out/deps/sdk"
portal="$out/deps/portal"
# Upstream uses this exact submodule path.
portal_dest="$work/thirdparty/skylanders-portal"
if [[ -d "$portal_dest" && ! -L "$portal_dest" ]]; then rmdir "$portal_dest"; fi
ln -s "$portal" "$portal_dest"
python3 "$scripts/adapt_private_game.py" "$work"
cmake -S "$work" -B "$out/build" -G Ninja \
  -DREXSDK_DIR="$sdk" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared \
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
BT="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"
JAR="$SDK/platforms/android-35/android.jar"
test -f "$JAR"
sdl_java="$sdk/thirdparty/sdl3/android-project/app/src/main/java"
test -f "$sdl_java/org/libsdl/app/SDLActivity.java"
mapfile -t java_files < <(find "$sdl_java/org/libsdl/app" -name '*.java')
javac -source 8 -target 8 -classpath "$JAR" -d "$out/classes" "${java_files[@]}" "$scripts/android/SkylandsActivity.java"
mapfile -t classes < <(find "$out/classes" -name '*.class')
"$BT/d8" --lib "$JAR" --min-api 28 --output "$out/dex" "${classes[@]}"
"$BT/aapt2" link -I "$JAR" --manifest "$scripts/android/AndroidManifest.xml" -o "$out/unsigned.apk"
cp "$out/dex/classes.dex" "$out/stage/"
(cd "$out/stage" && zip -0 -r ../unsigned.apk classes.dex lib)
"$BT/zipalign" -P 16 -f 4 "$out/unsigned.apk" "$out/aligned.apk"
keytool -genkeypair -keystore "$out/debug.jks" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Skylands Private Debug"
"$BT/apksigner" sign --ks "$out/debug.jks" --ks-pass pass:android --key-pass pass:android --out "$out/Skylands-private-alpha.apk" "$out/aligned.apk"
"$BT/apksigner" verify --verbose "$out/Skylands-private-alpha.apk"
echo "Private APK built locally: $out/Skylands-private-alpha.apk. No gameplay test yet."
