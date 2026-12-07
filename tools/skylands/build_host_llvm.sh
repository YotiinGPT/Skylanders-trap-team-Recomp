#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
if [[ $# != 1 && $# != 3 ]]; then
  echo "Usage: $0 TOOL_OUTPUT [RPX NEW_OBJECT_OUTPUT]" >&2
  exit 2
fi
ROOT="$PWD"
if [[ $# == 3 ]]; then
  RPX="$(realpath "$2")"
  OBJECTS="$(realpath -m "$3")"
  case "$OBJECTS/" in "$ROOT/"*) echo "Keep game-derived objects outside the source tree." >&2; exit 2;; esac
  [[ ! -e "$OBJECTS" ]] || { echo "Object output must not exist." >&2; exit 2; }
  [[ -f "$RPX" ]] || { echo "RPX not found." >&2; exit 2; }
  EXPECTED=00ba8c3cf0142dfe19d7101a7a11c6694aa09bf909693dd3581ce98dbe17d923
  ACTUAL="$(sha256sum "$RPX" | cut -d " " -f 1)"
  [[ "$ACTUAL" == "$EXPECTED" ]] || { echo "Wrong RPX: expected Trap Team USA update v16." >&2; exit 2; }
fi
: "${ANDROID_NDK_ROOT:?Set ANDROID_NDK_ROOT to your Android NDK}"
SYSROOT="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
OUT="$(realpath -m "$1")"
mkdir -p "$OUT"
clang-20 --target=aarch64-linux-android30 --sysroot="$SYSROOT" -O2 -ffp-contract=off -fno-strict-aliasing -emit-llvm -c runtime/src/recomp/ops.c -Iruntime/include -o "$OUT/ops.bc"
clang++-20 $(llvm-config-20 --cxxflags) -std=c++20 -O2 -DSKYLANDS_HOST_RESEARCH=1 -Iruntime/src -Iruntime/include \
 runtime/tools/skylands_llvm.cpp runtime/src/recomp/{compile,program,decode,emit,locals}.cpp runtime/src/release.cpp runtime/src/disc/crypto.cpp \
 $(llvm-config-20 --ldflags --libs core bitreader passes aarch64codegen aarch64desc aarch64info target mc --system-libs) -lz -pthread -o "$OUT/skylands-llvm"

# Optional local-only real-dump compilation; CI uses the one-argument mode.
if [[ $# == 3 ]]; then
  "$OUT/skylands-llvm" "$RPX" "$OUT/ops.bc" "$OBJECTS"
  python3 - "$OBJECTS" <<'PY'
import pathlib
import struct
import sys
root = pathlib.Path(sys.argv[1])
objects = sorted(root.glob("*.o"))
if not objects or list(root.glob("*.part")):
    raise SystemExit("Missing or incomplete object output")
for obj in objects:
    with obj.open("rb") as stream:
        header = stream.read(64)
    if (len(header) != 64 or header[:6] != b"\x7fELF\x02\x01"
            or struct.unpack_from("<HH", header, 16) != (1, 183)):
        raise SystemExit(f"Not a little-endian ARM64 relocatable ELF: {obj.name}")
print(f"Validated {len(objects)} ARM64 relocatable ELF headers; "
      f"{sum(p.stat().st_size for p in objects)} bytes.")
print("Object generation only. No runtime linkage, Android boot or gameplay verified.")
PY
fi
