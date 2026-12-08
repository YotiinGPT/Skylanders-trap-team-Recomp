#!/usr/bin/env bash
# SPDX-License-Identifier: MIT
set -euo pipefail
stage=${1:?pass the private staging directory created by the Android build}
adb=(adb)
# ANDROID_SERIAL is honored by adb. With multiple devices it must be set.
"${adb[@]}" get-state >/dev/null
files=(skylands-runtime-check librexruntime.so librexgpu-xenos.so libc++_shared.so)
for f in "${files[@]}"; do test -f "$stage/$f"; done
remote=$("${adb[@]}" shell mktemp -d /data/local/tmp/skylands.XXXXXXXX | tr -d '\r')
[[ $remote =~ ^/data/local/tmp/skylands\.[[:alnum:]]{8}$ ]]
trap '"${adb[@]}" shell rm -rf "$remote" >/dev/null' EXIT
for f in "${files[@]}"; do "${adb[@]}" push "$stage/$f" "$remote/$f" >/dev/null; done
"${adb[@]}" shell "cd '$remote' && chmod 700 skylands-runtime-check && mkdir data && LD_LIBRARY_PATH='$remote' ./skylands-runtime-check '$remote/data'"
