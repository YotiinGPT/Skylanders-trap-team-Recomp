#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Move XDroid360's existing POSIX host-page compatibility check before mmap.

The pinned runtime maps the 0xE0000000 physical alias at bank offset 0x1000.
This patch does not implement 16 KiB pages; it refuses incompatible host pages
before reserving the 4 GiB guest address space or creating the physical bank.
"""
import argparse
import subprocess
from pathlib import Path

PIN = "4f86f897abe2264bcc82cb5044a4f249f4671852"
TARGET = Path("recomp/DAORecomp/kernel/memory.cpp")
MARKER = "        const long pageSize = sysconf(_SC_PAGESIZE);\n"
GUARD = """        if (pageSize <= 0 || pageSize > 0x1000 || (0x1000 % pageSize) != 0)
        {
            LOGE("Host page size {} is incompatible with XDroid360's 0x1000-offset physical alias", pageSize);
            return false;
        }
"""
OLD_CHECK = """            if (offset && uint64_t(pageSize) > offset)
            {
                LOGE("Host pages are {} bytes: the 0xE0000000 view (bank offset 0x1000) can't be mapped", pageSize);
                return false;
            }
"""


def supported_page_size(page_size):
    return page_size > 0 and page_size <= 0x1000 and (0x1000 % page_size) == 0


def patch_source(source):
    if GUARD in source:
        if OLD_CHECK in source:
            raise ValueError("partial host-page patch: early guard and late check both exist")
        return source, False
    if source.count(MARKER) != 1 or source.count(OLD_CHECK) != 1:
        raise ValueError("pinned GuestMemory::Init source no longer matches the audited patch context")
    patched = source.replace(MARKER, MARKER + GUARD, 1)
    patched = patched.replace(OLD_CHECK, "", 1)
    if patched.index(GUARD) > patched.index("void* reservation = mmap("):
        raise ValueError("host-page guard must precede the 4 GiB reservation")
    if OLD_CHECK in patched:
        raise ValueError("late host-page check was not removed")
    return patched, True


def self_test():
    for size in (1024, 2048, 4096):
        assert supported_page_size(size), size
    for size in (0, -1, 3072, 8192, 16384, 65536):
        assert not supported_page_size(size), size
    fixture = (
        "bool GuestMemory::Init()\n{\n"
        + MARKER
        + "        void* reservation = mmap(nullptr, PPC_MEMORY_SIZE, PROT_READ | PROT_WRITE,\n"
        + "            MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);\n"
        + "        for (uint64_t view : { 0xA0000000ull, 0xC0000000ull, 0xE0000000ull })\n"
        + "        {\n"
        + "            const uint64_t offset = view == 0xE0000000ull ? 0x1000 : 0;\n"
        + OLD_CHECK
        + "            if (mmap(p + view, kPhysicalSize - offset, PROT_READ | PROT_WRITE, MAP_SHARED, bank, off_t(offset)) == MAP_FAILED)\n"
        + "                return false;\n"
        + "        }\n}\n"
    )
    patched, changed = patch_source(fixture)
    assert changed
    assert patched.index(GUARD) < patched.index("void* reservation = mmap(")
    assert OLD_CHECK not in patched
    again, changed_again = patch_source(patched)
    assert not changed_again and again == patched
    print("PASS host-page compatibility predicate and early-guard patch")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path)
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
    if args.root is None:
        if not args.self_test:
            parser.error("provide --root or --self-test")
        return
    root = args.root.resolve()
    runtime = root / "recomp"
    rev = subprocess.run(
        ["git", "-C", str(runtime), "rev-parse", "HEAD"],
        check=True, capture_output=True, text=True,
    ).stdout.strip()
    if rev != PIN:
        raise SystemExit(f"refusing unexpected runtime submodule revision {rev}; expected {PIN}")
    path = root / TARGET
    source = path.read_text(encoding="utf-8")
    patched, changed = patch_source(source)
    if changed:
        path.write_text(patched, encoding="utf-8")
    print("HOST_PAGE_PREFLIGHT_PATCHED" if changed else "HOST_PAGE_PREFLIGHT_ALREADY_PRESENT")


if __name__ == "__main__":
    main()
