#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Resume the PRIVATE Trap Team diagnostic build from existing ARM64 objects.
Use the report directory of the approved title-hook isolation workflow.
No game upload, no synthetic title substitutes, no APK packaging.
"""
import argparse
import hashlib
import json
import subprocess
import sys
from pathlib import Path

from audit_private_link import verified_inputs
from link_private_diagnostic import PIN, check_elf

HERE = Path(__file__).resolve().parent


def sha(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    for name in ('ndk', 'report', 'guest', 'ppc-dir', 'out'):
        p.add_argument('--' + name, required=True, type=Path)
    a = p.parse_args()
    ndk, report, guest, ppc, out = [v.resolve() for v in
        (a.ndk, a.report, a.guest, a.ppc_dir, a.out)]
    inputs = report / 'link-inputs'
    verified_inputs(inputs)
    status = (report / 'static-hook-status.txt').read_text().strip()
    if status != 'DAO_STATIC_HOOK_REFERENCES_REMOVED':
        raise ValueError('Use the title-hook isolation artifact, not the baseline runtime')
    revision = (ndk / 'source.properties').read_text().splitlines()
    if PIN not in [line.partition('=')[2].strip() for line in revision
                   if line.partition('=')[0].strip() == 'Pkg.Revision']:
        raise ValueError('Use pinned NDK ' + PIN)
    check_elf(guest, 1)
    # This is the generated header of the same private title translation.
    # Its consistency with the object still depends on local provenance.
    config = ppc / 'ppc_config.h'
    donor_header = report / 'build_info.h'
    metadata_source = HERE / 'build_info_trapteam.cpp'
    for f in (config, donor_header, metadata_source):
        if not f.is_file():
            raise FileNotFoundError(f)
    tools = ndk / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    clang = tools / 'aarch64-linux-android29-clang++'
    nm = tools / 'llvm-nm'
    if not clang.is_file() or not nm.is_file():
        raise FileNotFoundError('Missing Linux host NDK compiler or llvm-nm')
    # Refuse a translation without its function mapping table.
    syms = subprocess.run([str(nm), '-P', '-g', '--defined-only', str(guest)],
                          capture_output=True, text=True, check=True).stdout
    if not any(line.split()[:1] == ['PPCFuncMappings'] for line in syms.splitlines()):
        raise ValueError('Guest object must include the compiled PPCFuncMappings table')
    out.mkdir(parents=True, exist_ok=False)
    manifest = {str(f): sha(f) for f in
                (guest, config, donor_header, metadata_source, inputs / 'SHA256SUMS')}
    (out / 'private-inputs.json').write_text(json.dumps(manifest, indent=2) + '\n')
    state = out / 'STATUS.txt'
    state.write_text('PRIVATE_BUILD_STARTED\n')
    metadata = out / 'build_info.o'
    try:
        with (out / 'metadata.log').open('w') as log:
            subprocess.run([str(clang), '-std=c++20', '-O2', '-fPIC',
                            '-I' + str(ppc), '-I' + str(report),
                            '-c', str(metadata_source), '-o', str(metadata)],
                           stdout=log, stderr=subprocess.STDOUT, check=True)
        check_elf(metadata, 1)
        subprocess.run([sys.executable, str(HERE / 'audit_private_link.py'),
                        '--nm', str(nm), '--guest', str(guest), '--inputs', str(inputs),
                        '--report', str(out / 'audit.json')], check=True)
        subprocess.run([sys.executable, str(HERE / 'link_private_diagnostic.py'),
                        '--ndk', str(ndk), '--inputs', str(inputs),
                        '--guest', str(guest), '--metadata', str(metadata),
                        '--out', str(out / 'link')], check=True)
    except BaseException:
        state.write_text('PRIVATE_BUILD_FAILED_CHECK_LOGS\n')
        raise
    state.write_text('DIAGNOSTIC_LINK_OK_NOT_RUNTIME_VALIDATED\n')


if __name__ == '__main__':
    main()
