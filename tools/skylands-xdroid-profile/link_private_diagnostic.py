#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Private diagnostic link, using the pinned XDroid Android 29 NDK profile.
Requires genuine title objects; never package or upload the result automatically.
"""
import argparse
import json
import struct
import subprocess
from pathlib import Path
from audit_private_link import verified_inputs

PIN = '27.3.13750724'
WHOLE = ('lib/libdao-front.a', 'lib/runtime/libdaodroid-runtime.a')


def check_elf(path, kind):
    with path.open('rb') as f:
        h = f.read(64)
    if (len(h) != 64 or h[:6] != b'\x7fELF\x02\x01' or
            struct.unpack_from('<HH', h, 16) != (kind, 183)):
        raise ValueError(f'Expected little-endian ELF64 AArch64 type {kind}: {path}')


def command(ndk, inputs, guest, metadata, output):
    libs = verified_inputs(inputs)
    files = {p.as_posix() for p in libs}
    if not set(WHOLE) <= files or 'lib/skylands-portal/libskylands-portal.a' not in files:
        raise ValueError('Missing integrated runtime, front end or portal archive')
    revision = (ndk / 'source.properties').read_text().splitlines()
    if PIN not in [line.partition('=')[2].strip() for line in revision
                   if line.partition('=')[0].strip() == 'Pkg.Revision']:
        raise ValueError('Use pinned NDK ' + PIN)
    bin_dir = ndk / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    clang = bin_dir / 'aarch64-linux-android29-clang++'
    if not clang.is_file():
        raise FileNotFoundError(clang)
    for p in (guest, metadata):
        check_elf(p, 1)  # ET_REL
    sdl = inputs / 'lib/libSDL3.so'
    check_elf(sdl, 3)  # ET_DYN
    deps = [str(inputs / p) for p in libs if p.suffix == '.a' and p.as_posix() not in WHOLE]
    return [str(clang), '-shared', '-static-libstdc++',
            '-Wl,--no-undefined,--error-limit=0,--gc-sections,-Bsymbolic,--strip-debug',
            '-Wl,-z,now,-z,relro,-z,max-page-size=16384,--hash-style=gnu,--eh-frame-hdr',
            '-Wl,--fix-cortex-a53-843419,--build-id=sha1,--no-rosegment,-soname,libgame.so',
            '-o', str(output), '-Wl,--whole-archive',
            *[str(inputs / p) for p in WHOLE], '-Wl,--no-whole-archive',
            str(metadata), str(guest), '-Wl,--start-group', *deps, '-Wl,--end-group',
            str(sdl), '-landroid', '-llog', '-ldl', '-latomic', '-lm']


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ('ndk', 'inputs', 'guest', 'metadata', 'out'):
        parser.add_argument('--' + arg, required=True, type=Path)
    a = parser.parse_args()
    ndk, inputs, guest, metadata, out = [getattr(a, k).resolve() for k in ('ndk', 'inputs', 'guest', 'metadata', 'out')]
    if guest == metadata:
        raise ValueError('Guest and metadata must be distinct objects')
    candidate = out / 'libgame.diagnostic.so'
    cmd = command(ndk, inputs, guest, metadata, candidate)
    out.mkdir(parents=True, exist_ok=False)
    (out / 'command.json').write_text(json.dumps(cmd, indent=2) + '\n')
    try:
        with (out / 'link.log').open('w') as log:
            result = subprocess.run(cmd, stdout=log, stderr=subprocess.STDOUT)
        if result.returncode:
            raise RuntimeError(f'Link failed ({result.returncode}); inspect {out / "link.log"}')
        check_elf(candidate, 3)
        readelf = ndk / 'toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf'
        notes = subprocess.run([str(readelf), '-n', str(candidate)], check=True, capture_output=True, text=True).stdout
        (out / 'abi-notes.txt').write_text(notes)
        if 'XDroid360' not in notes:
            raise ValueError('Missing XDroid360 ABI note')
    except BaseException:
        candidate.unlink(missing_ok=True)
        (out / 'STATUS.txt').write_text('DIAGNOSTIC_LINK_FAILED\n')
        raise
    (out / 'STATUS.txt').write_text('DIAGNOSTIC_LINK_OK_NOT_RUNTIME_VALIDATED\n')
    print('Diagnostic library linked; not a runnable or validated APK.')


if __name__ == '__main__':
    main()
