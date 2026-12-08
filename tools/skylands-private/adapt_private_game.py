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
    # The owner may bring a single relocatable object built on the phone.
    # Keep all original hooks, runtime linkage, include paths and app entry.
    b = once(b, """    if(REXGLUE_ENTRYPOINT_GENERATED_SOURCES)
        add_library(${target_name}_recomp OBJECT""", """    if(ANDROID AND SKYLANDS_PRECOMPILED_OBJECT)
        if(NOT IS_ABSOLUTE "${SKYLANDS_PRECOMPILED_OBJECT}" OR
           NOT EXISTS "${SKYLANDS_PRECOMPILED_OBJECT}")
            message(FATAL_ERROR "Supply an absolute private AArch64 object path")
        endif()
        set_source_files_properties("${SKYLANDS_PRECOMPILED_OBJECT}"
            PROPERTIES EXTERNAL_OBJECT TRUE GENERATED TRUE)
        target_sources(${target_name} PRIVATE "${SKYLANDS_PRECOMPILED_OBJECT}")
        target_link_options(${target_name} PRIVATE "-Wl,--no-undefined")
    elseif(REXGLUE_ENTRYPOINT_GENERATED_SOURCES)
        add_library(${target_name}_recomp OBJECT""")
    cmake.write_text(a)
    glue.write_text(b)

if __name__ == "__main__":
    adapt(Path(sys.argv[1]))
