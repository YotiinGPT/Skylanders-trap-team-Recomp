#!/usr/bin/env python3
"""Research-only, exact dump gate and upstream RPX discovery. No Zelda hooks or execution."""
import argparse
import collections
import hashlib
import json
import pathlib
import struct
import sys
import tempfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
PROFILE = json.loads((ROOT / "tools/skylands/trap_team.json").read_text())
MAX_BYTES = 64 * 1024 * 1024

def read_input(path):
    path = pathlib.Path(path)
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as archive:
            matches = [x for x in archive.infolist()
                       if not x.is_dir() and pathlib.PurePosixPath(x.filename).name.lower() == PROFILE["filename"].lower()]
            if len(matches) != 1 or matches[0].file_size > MAX_BYTES:
                raise ValueError("Expected exactly one bounded Trap Team RPX")
            return archive.read(matches[0])
    if path.stat().st_size > MAX_BYTES:
        raise ValueError("RPX exceeds size limit")
    return path.read_bytes()

def identify(data):
    if len(data) < 52 or data[:6] != b"\x7fELF\x01\x02" or struct.unpack_from(">H", data, 18)[0] != 20:
        raise ValueError("Not ELF32 big-endian PowerPC")
    sha = hashlib.sha256(data).hexdigest()
    entry = struct.unpack_from(">I", data, 24)[0]
    for version in PROFILE["versions"]:
        if (sha, len(data), entry) == (version["sha256"], version["size"], version["entry"]):
            return version
    raise ValueError("Unknown RPX hash; refusing to apply another game's profile")

def analyze(path, translate_dir=None):
    data = read_input(path)
    version = identify(data)
    if translate_dir and version["version"] != 16:
        raise ValueError("Translation research is restricted to v16")
    sys.path.insert(0, str(ROOT / "tools/recomp"))
    from analyze import Program
    with tempfile.TemporaryDirectory(prefix="skylands-") as tmp:
        rpx = pathlib.Path(tmp) / PROFILE["filename"]
        rpx.write_bytes(data)
        prog = Program(str(rpx))
        prog.discover()
        heuristic_entries = set(prog.entries)
        symbol_entries = prog.symbol_entries()
        prog.discover(seed_symbols=True)
        if prog.text.size != version["text_bytes"] or not prog.in_text(prog.entry):
            raise ValueError("Unexpected text segment")
        refs = collections.Counter((sym.import_lib, sym.name, sym.import_kind)
              for _, _, _, sym, _ in prog.rpx.relocs if sym.import_lib and sym.type != 3)
        imports = [{"library": lib, "name": name, "kind": kind, "relocations": count}
                   for (lib,name,kind), count in sorted(refs.items())]
        report = {"version": version["version"], "sha256": version["sha256"], "entry": hex(prog.entry),
                  "discovered_entries": len(prog.entries),
                  "heuristic_entries": len(heuristic_entries), "symbol_entries": len(symbol_entries),
                  "symbol_entries_missing_from_heuristics": len(symbol_entries - heuristic_entries), "import_call_sites": len(prog.import_calls),
                  "import_data_sites": len(prog.import_data), "jump_tables": len(prog.jump_tables),
                  "referenced_unique_imports": len(imports), "imports": imports,
                  "status": "static_analysis_only", "zelda_hooks": False}
        if translate_dir:
            from recomp import Recompiler
            destination = pathlib.Path(translate_dir)
            # Generated game-derived C must stay local. Never overwrite an existing directory.
            if destination.resolve().is_relative_to(ROOT.resolve()):
                raise ValueError("Choose a translation directory outside the repository")
            destination.mkdir(parents=True, exist_ok=False)
            compiler = Recompiler(str(rpx), use_game_hooks=False, seed_symbols=True)
            if compiler.hooks or compiler.sites:
                raise RuntimeError("Unexpected game hooks")
            compiler.run(str(destination), 30000)
            report["translation"] = {"unhandled_instruction_kinds": dict(compiler.unhandled),
                                      "generated_locally": True, "native_execution_validated": False}
        return report

def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("input", help="Own extracted RPX or ZIP containing it")
    cli.add_argument("--output", required=True, type=pathlib.Path)
    cli.add_argument("--identify-only", action="store_true")
    cli.add_argument("--translate-dir", type=pathlib.Path, help="Opt-in local C translation research; outside repo")
    args = cli.parse_args()
    if args.identify_only and args.translate_dir:
        cli.error("Choose identify or translation")
    if args.identify_only:
        v = identify(read_input(args.input))
        result = {"profile":v, "status":"identity_only"}
    else:
        result = analyze(args.input, args.translate_dir)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print("Research report written; no Android gameplay has been validated.")

if __name__ == "__main__":
    main()
