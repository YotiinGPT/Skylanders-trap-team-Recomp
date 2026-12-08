"""Verify the loader contract of the private Android staging directory."""
import argparse
from pathlib import Path
import re
import subprocess

RUNTIME = "librexruntime.so"
XENOS = "librexgpu-xenos.so"
STL = "libc++_shared.so"
CHECK = "skylands-runtime-check"


def verify(stage, api_libs, readelf, game=False):
    title = "libtrapteamrecompiled.so" if game else CHECK
    packaged = {RUNTIME, XENOS, STL, title}
    required = {XENOS: {RUNTIME, STL}, RUNTIME: {STL}, title: {RUNTIME}, STL: set()}
    for name in sorted(packaged):
        path = stage / name

        def read(*args):
            return subprocess.check_output([readelf, *args, path], text=True)

        header = read("-h")
        if not all(re.search(pattern, header) for pattern in
                   (r"Class:\s+ELF64", r"Machine:\s+AArch64", r"Type:\s+DYN")):
            raise ValueError(f"{name}: expected AArch64 ELF64 shared object or PIE")
        segments = [line.split() for line in read("-lW").splitlines() if line.lstrip().startswith("LOAD ")]
        if not segments or any(int(row[-1], 16) < 16384 or
                               (int(row[1], 16) - int(row[2], 16)) % 16384 for row in segments):
            raise ValueError(f"{name}: incompatible PT_LOAD alignment for 16 KiB pages")
        dynamic = read("-dW")
        deps = set(re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", dynamic))
        missing = sorted(dep for dep in deps if "/" in dep or
                         (dep not in packaged and not (api_libs / dep).is_file()))
        if missing or not required[name] <= deps or "(TEXTREL)" in dynamic:
            raise ValueError(f"{name}: invalid DT_NEEDED or text relocation: {sorted(deps)}, missing {missing}")
        if name == XENOS:
            symbols = read("--dyn-syms", "--wide")
            for symbol in ("rex_gpu_abi_version", "rex_gpu_create"):
                if not re.search(r"FUNC\s+GLOBAL\s+DEFAULT\s+\d+\s+" + symbol + r"$", symbols, re.M):
                    raise ValueError(f"{name}: missing exported {symbol}")
        print(f"{name}: AArch64, 16 KiB; dependencies {', '.join(sorted(deps))}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", type=Path)
    parser.add_argument("api_libs", type=Path)
    parser.add_argument("--readelf", default="readelf")
    parser.add_argument("--game", action="store_true")
    args = parser.parse_args()
    verify(args.stage, args.api_libs, args.readelf, args.game)
