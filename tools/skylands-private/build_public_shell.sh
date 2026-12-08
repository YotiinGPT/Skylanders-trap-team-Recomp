#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
# Public Java/bootstrap shell only. No game data or native title binary.
set -euo pipefail
scripts="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
sdl="$(realpath "${1:?pass pinned SDK root}")/thirdparty/sdl3/android-project/app/src/main/java"
out="$(realpath -m "${2:?pass new output directory}")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
test -f "$sdl/org/libsdl/app/SDLActivity.java"
test -f "$JAR"
test -x "$BT/d8"
test -x "$BT/aapt2"
mkdir "$out"
mkdir "$out/classes" "$out/dex" "$out/iso-tests"
javac -encoding UTF-8 -d "$out/iso-tests" "$scripts/android/XdvdfsImage.java" "$scripts/android-tests/XdvdfsImageTest.java"
java -cp "$out/iso-tests" dev.skylands.nativeapp.XdvdfsImageTest
javac -encoding UTF-8 -d "$out/iso-tests" "$scripts/android/FigureCatalog.java" "$scripts/android/FigureVersions.java" "$scripts/android/BlankFigure.java" "$scripts/android-tests/FigureCatalogTest.java"
java -cp "$out/iso-tests" dev.skylands.nativeapp.FigureCatalogTest
cp -a "$sdl" "$out/sdl-java"
python3 "$scripts/patch_sdl_shutdown.py" "$out/sdl-java"
mapfile -t sources < <(find "$out/sdl-java/org/libsdl/app" -name '*.java' | sort)
javac -source 8 -target 8 -classpath "$JAR" -d "$out/classes" "${sources[@]}" "$scripts/android/"*.java
mapfile -t classes < <(find "$out/classes" -name '*.class' | sort)
"$BT/d8" --lib "$JAR" --min-api 28 --output "$out/dex" "${classes[@]}"
test -f "$out/dex/classes.dex"
"$BT/aapt2" compile --dir "$scripts/android/res" -o "$out/icon-res.zip"
"$BT/aapt2" link -I "$JAR" --manifest "$scripts/android/AndroidManifest.xml" -o "$out/Skylands-public-shell-unsigned.apk" "$out/icon-res.zip"
(cd "$out/dex" && zip -0 "$out/Skylands-public-shell-unsigned.apk" classes.dex)
unzip -t "$out/Skylands-public-shell-unsigned.apk"
python3 - "$out/Skylands-public-shell-unsigned.apk" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    names = set(z.namelist())
    assert {"AndroidManifest.xml", "classes.dex"} <= names
    import re
    icons = {n for n in names if re.fullmatch(r"res/mipmap-xxxhdpi(?:-v4)?/ic_launcher\.webp", n)}
    assert len(icons) == 1, names
    assert names <= {"AndroidManifest.xml", "classes.dex", "resources.arsc"} | icons
    assert z.read(next(iter(icons)))[:4] == b"RIFF"
    assert z.read("classes.dex").startswith(b"dex\n")
    assert not any(n.startswith("lib/") for n in names)
print("Public shell only; not a complete or installable game APK.")
PY
(cd "$out" && sha256sum Skylands-public-shell-unsigned.apk > Skylands-public-shell-unsigned.apk.sha256)
