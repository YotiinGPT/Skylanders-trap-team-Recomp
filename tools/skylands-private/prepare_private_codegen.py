#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Private workstation only: prepare pinned Trap Team sources and run host codegen."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys

TRAP_REV = "1e331c308f97e40d1c3bf5b9c9482e3cbce9bf51"
SDK_REV = "6126550abb9f863b06f1382323abfe5e3bbad4b0"
PAL_SHA = "f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35"

LATAM_SHA = "81459e26a7663697d2979e9340c399b5e564d76f23adc255bc76b5fdaae4342f"
# Both verified against the same upstream code pin and identical XEX payload.
SUPPORTED_XEX_HASHES = frozenset((PAL_SHA, LATAM_SHA))

def copy_verified_xex(source, destination, expected_sha=None):
    """Hash the actual bytes copied; publish the local file only after verification."""
    partial = destination.with_suffix(".xex.part")
    digest = hashlib.sha256()
    created = False
    try:
        with source.open("rb") as src:
            if src.read(4) != b"XEX2":
                raise ValueError("Not an XEX2 executable")
            src.seek(0)
            with partial.open("xb") as dst:
                created = True
                for chunk in iter(lambda: src.read(1024 * 1024), b""):
                    digest.update(chunk)
                    dst.write(chunk)
        if digest.hexdigest() not in (SUPPORTED_XEX_HASHES if expected_sha is None else (expected_sha,)):
            raise ValueError("XEX hash does not match either verified edition")
        if destination.exists() or destination.is_symlink():
            raise FileExistsError(destination)
        partial.rename(destination)
    finally:
        if created and partial.exists():
            partial.unlink()

def validate_workspace(path):
    path = path.resolve()
    if path.exists():
        raise ValueError("Choose a new private workspace")
    if any((p / ".git").exists() for p in (path, *path.parents)):
        raise ValueError("Workspace must be outside every Git checkout")
    if not path.parent.is_dir():
        raise ValueError("Workspace parent must already exist")
    return path

def git(root, *args):
    return subprocess.check_output(["git", "-C", str(root), *args], text=True).strip()

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--xex", type=Path, required=True)
    parser.add_argument("--workspace", type=Path, required=True)
    parser.add_argument("--sdk-checkout", type=Path, required=True)
    parser.add_argument("--rexglue", type=Path, required=True,
                        help="Host executable built locally from the pinned SDK")
    args = parser.parse_args()
    if os.environ.get("CI") or os.environ.get("GITHUB_ACTIONS"):
        parser.error("Private codegen must not run in CI")
    os.umask(0o077)
    work = validate_workspace(args.workspace)
    sdk = args.sdk_checkout.resolve(strict=True)
    tool = args.rexglue.resolve(strict=True)
    source = args.xex.resolve(strict=True)
    if not source.is_file():
        parser.error("Supply a regular file from your own disc")
    if not tool.is_file() or not os.access(tool, os.X_OK) or not tool.is_relative_to(sdk):
        parser.error("Use a host rexglue executable built inside the pinned SDK checkout")
    if git(sdk, "rev-parse", "HEAD") != SDK_REV or git(sdk, "status", "--porcelain", "--untracked-files=no"):
        parser.error("SDK checkout must match the pinned revision with no tracked changes")
    # Fetch public project sources before copying private game bytes.
    work.mkdir(mode=0o700)
    git(work, "init", "-q")
    git(work, "remote", "add", "origin", "https://github.com/tsapZ/TrapTeamRecomp.git")
    git(work, "fetch", "--depth=1", "origin", TRAP_REV)
    git(work, "checkout", "--detach", "FETCH_HEAD")
    if git(work, "rev-parse", "HEAD") != TRAP_REV:
        raise RuntimeError("Unexpected Trap Team revision")
    if git(work, "ls-tree", "HEAD", "thirdparty/rexglue-sdk").split()[2] != SDK_REV:
        raise RuntimeError("Unexpected SDK pin in Trap Team")
    # No repository or remote in the private workspace after this point.
    shutil.rmtree(work / ".git")
    manifest = work / "trapteamrecomp_manifest.toml"
    if not manifest.is_file() or not (work / "config/default.toml").is_file():
        raise RuntimeError("Pinned manifest/config missing")
    rom = work / "rom"
    rom.mkdir(exist_ok=True)
    copy_verified_xex(source, rom / "default.xex")
    generated = work / "generated/default"
    if generated.exists():
        raise RuntimeError("Unexpected pre-existing generated code")
    with (work / "codegen-private.log").open("xb") as log:
        subprocess.run([str(tool), "codegen", str(manifest)], cwd=work,
                       stdout=log, stderr=subprocess.STDOUT, check=True)
    for name in ("sources.cmake", "codegen.build.stamp"):
        if not (generated / name).is_file():
            raise RuntimeError("Codegen did not produce " + name)
    print("Host codegen completed locally. Android compilation and gameplay are not validated.")

if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, RuntimeError, subprocess.CalledProcessError) as exc:
        sys.exit("Private codegen stopped: " + str(exc))
