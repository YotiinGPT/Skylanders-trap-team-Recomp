#!/usr/bin/env python3
"""Source-only import audit. Registrations are candidates, not tested compatibility."""
import argparse
import collections
import json
from pathlib import Path
import re
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
PATTERNS = [
    ("f", re.compile(r"\bHLE\s*\(\s*(\w+)\s*,\s*(\w+)\s*\)\s*\{")),
    ("f", re.compile(r"\bCAFE_EXPORT\s*\(\s*(\w+)\s*,\s*(\w+)\s*,")),
    ("d", re.compile(r"\b(?:HLE_DATA|CAFE_DATA_EXPORT|CAFE_EXPORT_DATA)\s*\(\s*(\w+)\s*,\s*(\w+)\s*,")),
    ("f", re.compile(r'\bosLib_addFunction\s*\(\s*"(\w+)"\s*,\s*"(\w+)"\s*,')),
]
def key(x):
    return (x["kind"], x["library"], x["name"])

def scan(root, scope, wanted):
    base = root / scope
    if not base.is_dir():
        raise RuntimeError("Missing source directory: " + str(base))
    evidence = collections.defaultdict(list)
    files = 0
    for p in sorted(base.rglob("*")):
        if not p.is_file() or p.suffix not in (".cpp", ".c", ".cc", ".h", ".hpp"):
            continue
        if any(x in ("third_party", "thirdparty", "vendor", "External") for x in p.parts):
            continue
        s = p.read_text(encoding="utf-8", errors="replace")
        s = re.sub(r"/\*[\s\S]*?\*/", lambda m: re.sub(r"[^\n]", " ", m[0]), s)
        s = re.sub(r"//[^\n]*", "", s)
        files += 1
        for kind, pattern in PATTERNS:
            for m in pattern.finditer(s):
                k = (kind, m[1], m[2])
                if k in wanted:
                    evidence[k].append({"path":str(p.relative_to(root)), "line":s.count("\n", 0, m.start())+1})
    return files, evidence

def git(args, cwd):
    subprocess.run(["git", *args], cwd=cwd, check=True)

def audit(output, checkout):
    imports = json.loads((HERE/"imports-v16.json").read_text())
    sources = json.loads((HERE/"runtime-sources.json").read_text())
    wanted = set(map(key,imports))
    assert len(imports) == len(wanted) == 351
    matches = {k:{} for k in wanted}
    results=[]
    with tempfile.TemporaryDirectory(prefix="skylands-audit-") as td:
        for source in sources:
            if source.get("local"):
                root=checkout.resolve()
                rev=subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()
            else:
                root=Path(td)/source["key"]
                root.mkdir()
                git(["init","-q"],root)
                git(["remote","add","origin","https://github.com/"+source["repo"]+".git"],root)
                git(["fetch","--depth=1","origin",source["commit"]],root)
                git(["checkout","--detach","-q","FETCH_HEAD"],root)
                rev=subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()
                if rev != source["commit"]:
                    raise RuntimeError("Unexpected upstream revision")
            files, found=scan(root,source.get("scope","runtime/src"),wanted)
            for k, evidence in found.items():
                matches[k][source["key"]]=evidence
            results.append({**source,"scanned_commit":rev,"files":files,"candidates":len(found)})
    baseline=sum("wwhd" in m for m in matches.values())
    any_match=sum(bool(m) for m in matches.values())
    # Fractal is an emulator reference, not a native runtime.
    native_keys={s["key"] for s in sources if s["key"]!="fractal"}
    native_union=sum(bool(native_keys.intersection(m)) for m in matches.values())
    report={"schema":1,"target":"Trap Team USA update v16",
        "rpx_sha256":"00ba8c3cf0142dfe19d7101a7a11c6694aa09bf909693dd3581ce98dbe17d923",
        "method":"exact library, name and import kind; explicit registration candidates only",
        "sources":results,"summary":{"total":351,"baseline":baseline,
        "native_union":native_union,"additional_native":native_union-baseline,
        "including_emulator_reference":any_match,"unmatched":351-any_match},
        "imports":[{**x,"candidates":matches[key(x)]} for x in imports]}
    output.mkdir(parents=True,exist_ok=True)
    (output/"runtime-audit.json").write_text(json.dumps(report,indent=2)+"\n")
    lines=["# Trap Team v16 runtime import audit","",
        "These are source registrations, including possible stubs. Not ABI or gameplay compatibility.","",
        "| Source | Matches | Files |","|---|---:|---:|"]
    lines += [f'| {s["key"]} | {s["candidates"]} | {s["files"]} |' for s in results]
    lines += ["", f"Baseline: {baseline}/351. Native union: {native_union}/351. Additional native candidates: {native_union-baseline}. Including Fractal reference: {any_match}/351.", "",
        "| Library | Total | Baseline | Native union | All sources |","|---|---:|---:|---:|---:|"]
    for lib in sorted({x["library"] for x in imports}):
        keys=[k for k in wanted if k[1]==lib]
        lines.append(f"| {lib} | {len(keys)} | {sum('wwhd' in matches[k] for k in keys)} | {sum(bool(native_keys.intersection(matches[k])) for k in keys)} | {sum(bool(matches[k]) for k in keys)} |")
    lines += ["","Full per-symbol evidence in runtime-audit.json."]
    md="\n".join(lines)+"\n"
    (output/"runtime-audit.md").write_text(md)
    print(md)

if __name__ == "__main__":
    p=argparse.ArgumentParser()
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--checkout",type=Path,default=HERE.parents[1])
    a=p.parse_args()
    audit(a.output,a.checkout)
