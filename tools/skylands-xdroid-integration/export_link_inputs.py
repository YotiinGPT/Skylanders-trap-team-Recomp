#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Export exact upstream profile link inputs; no game code or DAO recipe.
Read the pinned donor's literal PROFILE_LIBS instead of guessing names.
"""
import ast
import hashlib
import shutil
import subprocess
import sys
from pathlib import Path

root, build, out, nm = map(Path, sys.argv[1:])
tree=ast.parse((root/"scripts/make_dao_profile.py").read_text())
matches=[n for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=="PROFILE_LIBS" for t in n.targets)]
assert len(matches)==1
libs=ast.literal_eval(matches[0].value)
assert isinstance(libs,list) and all(isinstance(p,str) and p.endswith(".a") for p in libs)
libs += ["libdao-front.a","skylands-portal/libskylands-portal.a"]
out.mkdir(parents=True,exist_ok=False)
with (out/"defined-symbols.txt").open("w") as symbols:
    for rel in libs:
        src=build/rel
        if not src.is_file(): raise SystemExit(f"Missing required profile archive: {rel}")
        dest=out/"lib"/rel
        dest.parent.mkdir(parents=True,exist_ok=True)
        shutil.copy2(src,dest)
        symbols.write(f"\n=== {rel} ===\n")
        symbols.flush()
        subprocess.run([str(nm),"--defined-only",str(src)],stdout=symbols,check=True)
# SDL is a separate shared dependency of the upstream game library.
sdl=[p for p in build.rglob("libSDL3.so") if p.is_file()]
if len(sdl)!=1:
    raise SystemExit(f"Expected one SDL3 shared library; found {sdl}")
shutil.copy2(sdl[0],out/"lib/libSDL3.so")
with (out/"defined-symbols.txt").open("a") as symbols:
    symbols.write("\n=== libSDL3.so ===\n")
    symbols.flush()
    subprocess.run([str(nm),"-D","--defined-only",str(sdl[0])],stdout=symbols,check=True)
with (out/"SHA256SUMS").open("w") as sums:
    for p in sorted((out/"lib").rglob("*")):
        if p.is_file():
            with p.open("rb") as f:
                h=hashlib.file_digest(f,"sha256").hexdigest()
            sums.write(f"{h}  {p.relative_to(out)}\n")
(out/"STATUS.txt").write_text("COMPLETE_DONOR_LINK_INPUT_EXPORT_OK\n")
