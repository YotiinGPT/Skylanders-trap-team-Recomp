#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work="$(realpath -m "${1:?new test directory}")"
test ! -e "$work"
mkdir -p "$work/classes"
git init -q "$work/upstream"
git -C "$work/upstream" remote add origin https://github.com/udarmolota/XDroid360.git
git -C "$work/upstream" fetch --depth=1 origin 68fb1c7ddcb1edfe029dbebd3268fa8baa085e37
git -C "$work/upstream" checkout --detach FETCH_HEAD
test "$(git -C "$work/upstream" rev-parse HEAD)" = 68fb1c7ddcb1edfe029dbebd3268fa8baa085e37
src="$work/upstream/android/app/src/main/java/com/udarmolota/xdroid360/Xiso.java"
javac -d "$work/classes" "$src" "$here/tests/Recipe.java" "$here/tests/ImportTest.java"
java -cp "$work/classes" com.udarmolota.xdroid360.ImportTest "$work/fixture"
