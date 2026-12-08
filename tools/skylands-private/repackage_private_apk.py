#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Owner-only: repack a prior private title library with an audited runtime.
Never upload the output, the previous APK or its extracted title library.
Requires GNU/LLVM readelf, the verified public CI shell and runtime archive,
and official apksigner verification outside this script. Output is unsigned.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
import zipfile

LIBS = ("libc++_shared.so", "librexruntime.so", "librexgpu-xenos.so")
TITLE = "libtrapteamrecompiled.so"
PREFIX = "lib/arm64-v8a/"
HOOKS = ("libadrenotools.so", "libhook_impl.so", "libmain_hook.so", "libfile_redirect_hook.so", "libgsl_alloc_hook.so")
ALL = LIBS + HOOKS + (TITLE,)
OLD = LIBS + (TITLE,)
SHELL = ("AndroidManifest.xml", "resources.arsc", "classes.dex")
def digest(data):
    return hashlib.sha256(data).hexdigest()

def elf_info(readelf, path):
    result = subprocess.run([readelf, "--wide", "--dyn-syms", "--dynamic", "--file-header", "--program-headers", str(path)],
                            check=True, capture_output=True, text=True).stdout
    if not re.search(r"Machine:\s+AArch64", result) or not re.search(r"Type:\s+DYN", result):
        raise ValueError(f"{path.name}: not AArch64 shared library")
    if "(TEXTREL)" in result:
        raise ValueError(f"{path.name}: text relocations")
    for row in result.splitlines():
        if row.lstrip().startswith("LOAD "):
            if int(row.split()[-1], 16) < 16384:
                raise ValueError(f"{path.name}: PT_LOAD not 16 KiB aligned")
    defined, needed_symbols = set(), set()
    # readelf dynamic symbol table fields: Num Value Size Type Bind Vis Ndx Name
    for line in result.splitlines():
        fields = line.split()
        if len(fields) < 8 or not re.fullmatch(r"\d+:", fields[0]):
            continue
        _, _, _, _, bind, visibility, ndx, symbol, *_ = fields
        if ndx == "UND" and bind == "GLOBAL":
            needed_symbols.add(symbol.split("@")[0])
        elif ndx != "UND" and bind in ("GLOBAL", "WEAK") and visibility in ("DEFAULT", "PROTECTED"):
            defined.add(symbol.split("@")[0])
    needed_libs = set(re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", result))
    return defined, needed_symbols, needed_libs

def align_zip(z, name, data, align):
    position = z.fp.tell()
    info = zipfile.ZipInfo(name)
    info.compress_type = zipfile.ZIP_STORED
    pad = (-(position + 30 + len(name.encode()) + 4)) % align
    info.extra = struct.pack("<HH", 0xD935, pad) + bytes(pad)
    z.writestr(info, data)

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("old_private_apk", type=Path)
    p.add_argument("public_shell_apk", type=Path)
    p.add_argument("public_runtime_dir", type=Path)
    p.add_argument("unsigned_output", type=Path)
    p.add_argument("--source-commit", required=True)
    p.add_argument("--readelf", default="readelf")
    p.add_argument("--api-libs", type=Path, required=True, help="Pinned NDK sysroot/usr/lib/aarch64-linux-android/28")
    args=p.parse_args()
    if os.getenv("CI") or os.getenv("GITHUB_ACTIONS"):
        raise SystemExit("Private repackage forbidden in CI")
    os.umask(0o077)
    if not re.fullmatch("[0-9a-f]{40}", args.source_commit):
        raise ValueError("Expected exact public runtime commit SHA")
    if (args.public_runtime_dir/"SOURCE_COMMIT").read_text().strip()!=args.source_commit:
        raise ValueError("Public runtime provenance mismatch")
    hashes={}
    for line in (args.public_runtime_dir/"SHA256SUMS").read_text().splitlines():
        h,name=line.split(maxsplit=1)
        hashes[name.lstrip("*")]=h
    new={}
    for name in LIBS + HOOKS:
        new[name]=(args.public_runtime_dir/name).read_bytes()
        if digest(new[name]) != hashes.get(name):
            raise ValueError(f"Runtime SHA-256 mismatch: {name}")
    with zipfile.ZipFile(args.old_private_apk) as z:
        if z.testzip() is not None: raise ValueError("Corrupt private APK")
        old={name:z.read(PREFIX+name) for name in OLD}
    new[TITLE]=old[TITLE]
    with zipfile.ZipFile(args.public_shell_apk) as z:
        names=set(z.namelist())
        icons={n for n in names if re.fullmatch(r"res/mipmap-xxxhdpi(?:-v4)?/ic_launcher\.webp",n)}
        if len(icons)!=1 or names!=set(SHELL)|icons or z.testzip() is not None:
            raise ValueError("Invalid public shell or missing launcher icon")
        shell={name:z.read(name) for name in (*SHELL,*sorted(icons))}
    with tempfile.TemporaryDirectory(prefix="skylands-abi-") as tmp:
        root=Path(tmp)
        previous={}; updated={}
        for label, data, out in (("old",old,previous),("new",new,updated)):
            d=root/label; d.mkdir()
            for name, content in data.items():
                f=d/name; f.write_bytes(content)
                out[name]=elf_info(args.readelf, f)
        old_defs=set().union(*(v[0] for v in previous.values()))
        new_defs=set().union(*(v[0] for v in updated.values()))
        old_platform=set().union(*(v[1] for v in previous.values()))-old_defs
        # Every symbol that used to resolve inside the package must still
        # resolve; newly introduced unresolved symbols require explicit audit.
        all_new_undef=set().union(*(v[1] for v in updated.values()))
        # New hook imports must resolve against the pinned Android API stubs.
        platform_defs=set()
        for name in set().union(*(v[2] for v in updated.values()))-set(ALL):
            stub=args.api_libs/name
            if not stub.is_file(): raise ValueError("Missing API 28 library: "+name)
            dyn=subprocess.check_output([args.readelf,"--wide","--dyn-syms",str(stub)],text=True)
            for line in dyn.splitlines():
                f=line.split()
                if len(f)>=8 and re.fullmatch(r"\d+:",f[0]) and f[6]!="UND" and f[4] in ("GLOBAL","WEAK"):
                    platform_defs.add(f[7].split("@")[0])
        missing=all_new_undef-new_defs-old_platform-platform_defs
        if missing:
            raise ValueError("New unresolved dynamic symbols: "+", ".join(sorted(missing)[:50]))
        old_needed=set().union(*(v[2] for v in previous.values()))
        new_needed=set().union(*(v[2] for v in updated.values()))
        if any(not (args.api_libs/name).is_file() for name in new_needed-set(ALL)):
            raise ValueError("Unverified platform dependency")
        if "SDL_main" not in updated[TITLE][0] or "JNI_OnLoad" not in updated["librexruntime.so"][0]:
            raise ValueError("Missing SDL entrypoint")
    if args.unsigned_output.exists(): raise FileExistsError(args.unsigned_output)
    try:
        with zipfile.ZipFile(args.unsigned_output,"x",allowZip64=False) as z:
            for name, data in shell.items(): align_zip(z,name,data,4)
            for name in ALL: align_zip(z,PREFIX+name,new[name],16384)
        with zipfile.ZipFile(args.unsigned_output) as z:
            if z.testzip() is not None: raise ValueError("Output CRC mismatch")
            for info in z.infolist():
                offset=info.header_offset+30+len(info.filename.encode())+len(info.extra)
                if offset%(16384 if info.filename.startswith(PREFIX) else 4):
                    raise ValueError("Output alignment mismatch")
    except Exception:
        args.unsigned_output.unlink(missing_ok=True)
        raise
    print("Private unsigned APK assembled; symbol/ELF checks passed.")
    print("This is not proof of C++ ABI compatibility or boot. Sign with the original key and test on device.")

if __name__=="__main__":
    main()
