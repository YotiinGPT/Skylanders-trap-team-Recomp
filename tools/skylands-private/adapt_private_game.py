#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Prepare the pinned Trap Team build for a private Android shared library."""
from pathlib import Path
import sys

def adapt(root):
    cmake = root / "CMakeLists.txt"
    glue = root / "generated/rexglue.cmake"
    a, b = cmake.read_text(), glue.read_text()
    def once(text, old, new):
        if text.count(old) != 1:
            raise RuntimeError("Unexpected upstream CMake: " + old[:80])
        return text.replace(old, new)
    a = once(a, "if(WIN32)\n    add_executable(trapteamrecompiled WIN32",
        """if(ANDROID)
    if(NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/sources.cmake" OR
       NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/codegen.build.stamp")
        message(FATAL_ERROR "Run private host codegen before Android build")
    endif()
    add_library(trapteamrecompiled SHARED ${TRAPTEAMRECOMP_SOURCES})
elseif(WIN32)
    add_executable(trapteamrecompiled WIN32""")
    a = once(a, 'skylanders_game_icon(trapteamrecompiled "${CMAKE_CURRENT_SOURCE_DIR}/rom")',
        '''if(NOT ANDROID)
    skylanders_game_icon(trapteamrecompiled "${CMAKE_CURRENT_SOURCE_DIR}/rom")
endif()''')
    # The cross-built rexglue executable cannot run on the host. Generated
    # sources remain attached to the original target and its hooks.
    start = b.index("add_custom_command(\n    OUTPUT")
    end = b.index("# Include DLL module shared library targets", start)
    old = b[start:end]
    if old.count("COMMAND $<TARGET_FILE:rex::rexglue> codegen") != 1:
        raise RuntimeError("Unexpected upstream codegen command")
    b = b[:start] + '''if(ANDROID)
    if(NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/sources.cmake" OR
       NOT EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/generated/default/codegen.build.stamp")
        message(FATAL_ERROR "Missing private host-generated code")
    endif()
    add_custom_target(trapteamrecomp_codegen)
else()
''' + old + "endif()\n\n" + b[end:]
    cmake.write_text(a)
    glue.write_text(b)

if __name__ == "__main__":
    adapt(Path(sys.argv[1]))
