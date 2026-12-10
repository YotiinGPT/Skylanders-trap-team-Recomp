#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Find size-consistent raw Xbox shader-container CANDIDATES in local files.
Does not decode compressed Alchemy assets. The donor shaderlib performs its
own validation; this scanner is not proof of a valid shader or complete cache.
No game inputs or outputs belong in public CI.
"""
import argparse, hashlib, json, mmap, re, struct
from pathlib import Path
SIG=re.compile(b"\x10\x2a[\x0e\x11][\x00\x01]")
MAX_BYTES=16*1024*1024

def candidates(data):
    for m in SIG.finditer(data):
        off=m.start()
        if off+12>len(data):
            continue
        sig,v,p=struct.unpack_from(">III",data,off)
        n=v+p
        if v<24 or n<36 or n>MAX_BYTES or n>len(data)-off:
            continue
        yield off,n,bool(sig&1)

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument("source",type=Path)
    ap.add_argument("out",type=Path)
    args=ap.parse_args()
    source=args.source.resolve()
    out=args.out.resolve()
    if not source.exists() or (source.is_dir() and (out==source or source in out.parents)):
        ap.error("source must exist and output must be outside input directory")
    out.mkdir(parents=True,exist_ok=False)
    files=[source] if source.is_file() else (p for p in source.rglob("*") if p.is_file() and not p.is_symlink())
    seen=set()
    count=0
    with (out/"inventory.jsonl").open("w") as report:
        for file in files:
            if not file.stat().st_size: continue
            with file.open("rb") as f, mmap.mmap(f.fileno(),0,access=mmap.ACCESS_READ) as data:
                count+=1
                for offset,size,vertex in candidates(data):
                    raw=data[offset:offset+size]
                    sha=hashlib.sha256(raw).hexdigest()
                    name=("vs_" if vertex else "ps_")+sha+".bin"
                    if sha not in seen:
                        (out/name).write_bytes(raw)
                        seen.add(sha)
                    report.write(json.dumps({"file":str(file.relative_to(source) if source.is_dir() else file.name),"offset":offset,"size":size,"sha256":sha,"vertex":vertex})+"\n")
    print(f"files={count} unique_candidates={len(seen)}")
    return 0 if seen else 2

if __name__=="__main__":
    raise SystemExit(main())
