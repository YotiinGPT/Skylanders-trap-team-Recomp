#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Local symbol inventory, not a substitute for the final --no-undefined link.
Usage: audit_private_link.py --nm /path/to/llvm-nm --guest trapteam-combined.o
       --inputs /path/to/link-inputs --report /private/path/audit.json
Never upload the private guest or report to public CI.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess


def inventory(nm, path, *, dynamic=False, undefined=False):
    cmd = [nm, '-P', '-g', '--undefined-only' if undefined else '--defined-only']
    if dynamic:
        cmd.append('-D')
    result = subprocess.run(cmd + [str(path)], check=True, capture_output=True, text=True)
    out = {}
    for line in result.stdout.splitlines():
        if not line.strip() or line.rstrip().endswith(':'):
            continue
        fields = line.split()
        if len(fields) < 2 or len(fields[1]) != 1:
            raise ValueError(f'Unexpected nm output for {path}: {line}')
        symbol, kind = fields[:2]
        out.setdefault(symbol, set()).add(kind)
    return out


def category(symbol):
    if re.match(r'(?:_Z\d+)?__imp__sub_[0-9a-fA-F]+', symbol):
        return 'static_guest_hook'
    if re.match(r'(?:_Z\d+)?__imp__', symbol):
        return 'xbox_import'
    return 'other'


def verified_inputs(root):
    if (root / 'STATUS.txt').read_text().strip() != 'COMPLETE_DONOR_LINK_INPUT_EXPORT_OK':
        raise ValueError('Incomplete donor export')
    expected = {}
    for line in (root / 'SHA256SUMS').read_text().splitlines():
        digest, rel = line.split('  ', 1)
        p = Path(rel)
        if p.is_absolute() or '..' in p.parts or p.parts[0] != 'lib' or p.suffix not in {'.a', '.so'} or p in expected:
            raise ValueError(f'Invalid manifest entry: {rel}')
        with (root / p).open('rb') as stream:
            if hashlib.file_digest(stream, 'sha256').hexdigest() != digest:
                raise ValueError(f'Checksum mismatch: {rel}')
        expected[p] = digest
    actual = {p.relative_to(root) for p in (root / 'lib').rglob('*') if p.is_file()}
    if actual != set(expected) or Path('lib/libSDL3.so') not in expected or not any(p.suffix == '.a' for p in expected):
        raise ValueError('Manifest does not match the complete donor library set')
    return sorted(expected)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--nm', default='llvm-nm')
    parser.add_argument('--guest', required=True, type=Path)
    parser.add_argument('--inputs', required=True, type=Path)
    parser.add_argument('--report', required=True, type=Path)
    args = parser.parse_args()
    libs = verified_inputs(args.inputs)
    if args.report.exists():
        raise FileExistsError(args.report)
    required = inventory(args.nm, args.guest, undefined=True)
    providers = {}
    for lib in libs:
        for symbol, kinds in inventory(args.nm, args.inputs / lib, dynamic=lib.suffix == '.so').items():
            providers.setdefault(symbol, []).append({'library': str(lib), 'types': sorted(kinds)})
    rows = []
    for symbol, kinds in sorted(required.items()):
        if 'U' not in kinds and not kinds <= {'w', 'v'}:
            raise ValueError(f'Unexpected undefined symbol types: {symbol}: {kinds}')
        candidates = providers.get(symbol, [])
        strong = any(set(p['types']) - {'W', 'V', 'w', 'v'} for p in candidates)
        status = 'strong_candidate' if strong else 'weak_candidate' if candidates else 'missing'
        rows.append({'symbol': symbol, 'category': category(symbol), 'required': 'U' in kinds,
                     'status': status, 'providers': candidates})
    counts = {}
    for row in rows:
        key = row['category'] + ':' + ('required' if row['required'] else 'optional') + ':' + row['status']
        counts[key] = counts.get(key, 0) + 1
    report = {'schema': 1, 'status': 'SYMBOL_INVENTORY_ONLY_NOT_LINKED', 'counts': counts, 'symbols': rows}
    with args.report.open('x') as out:
        json.dump(report, out, indent=2)
        out.write('\n')
    print(json.dumps(counts, indent=2))


if __name__ == '__main__':
    main()
