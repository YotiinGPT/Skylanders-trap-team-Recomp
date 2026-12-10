#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Diagnostic-only isolation of the donor's static game hooks.
Does NOT certify a title-neutral runtime: direct guest-address accesses, UI,
config, module loading and the graphics bridge must still be audited.
"""
from pathlib import Path
import sys

root=Path(sys.argv[1])
header=root/"recomp/DAORecomp/kernel/game_build.h"
s=header.read_text()
anchor="#define GAME_HOOK_ONE_IMPL(name, hook)"
assert s.count(anchor)==1 and "SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS" not in s
# Override only the game-specific hooks; leave standard kernel imports untouched.
s += """
#if defined(SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS)
#undef GAME_HOOK
#define GAME_HOOK(disc, tu6, hook)
#endif
"""
header.write_text(s)
hooks=root/"recomp/DAORecomp/gpu/native_hooks.cpp"
s=hooks.read_text()
anchor="#ifdef XDROID360_NATIVE_RENDERER"
assert s.count(anchor)==1
# Prevent static constructor from installing DAO's D3D object offsets.
hooks.write_text(s.replace(anchor,"#if defined(XDROID360_NATIVE_RENDERER) && !defined(SKYLANDS_DIAGNOSTIC_NO_DAO_HOOKS)",1))

# Raw-container input mode for the donor's existing XenosRecomp -> DXC -> NFSP
# pipeline. This is NOT an Alchemy resource archive decoder.
shader=root/"toolchain/shaderlib/xdroid360_shaderlib.cpp"
s=shader.read_text()
changes=[
    ("std::string erf_path, out_path, hlsl_dir;", "std::string erf_path, out_path, hlsl_dir;\n    bool raw_containers = false;"),
    ('else if (a == "--hlsl"', 'else if (a == "--raw-containers") raw_containers = true;\n      else if (a == "--hlsl"'),
    ('<shaders.erf | shaders.pak | Mass Effect game folder>', '<shaders.erf | shaders.pak | Mass Effect game folder | raw directory --raw-containers>'),
    ('containers = std::filesystem::is_directory(erf_path) ? ExtractFromUe3Folder(erf_path)\n                                                           : ExtractContainers(ReadFile(erf_path));',
     'if (raw_containers) {\n        if (!std::filesystem::is_directory(erf_path)) throw std::invalid_argument("raw shader input must be a directory");\n        AddContainerFiles({erf_path}, containers);\n      } else {\n        containers = std::filesystem::is_directory(erf_path) ? ExtractFromUe3Folder(erf_path)\n                                                             : ExtractContainers(ReadFile(erf_path));\n      }'),
]
for old,new in changes:
    assert s.count(old)==1, old
    s=s.replace(old,new,1)
shader.write_text(s)
print("SKYLANDS_DIAGNOSTIC_SOURCE_PATCH_OK")
