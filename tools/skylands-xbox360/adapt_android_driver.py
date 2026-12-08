#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Load the selected Android driver in ReXGlue's actual DynamicLibrary Vulkan path.
No added ABI fields and no link-time dependency on the optional driver package.
"""
from pathlib import Path
import sys

p=Path(sys.argv[1])/"src/core/dynlib_posix.cpp"
s=p.read_text()
a="#include <dlfcn.h>"
assert s.count(a)==1
s=s.replace(a,a+'''
#if defined(__ANDROID__)
#include <cstdlib>
#include <string>
#include <android/log.h>
#endif
''')
a="  handle_ = dlopen(path.c_str(), ResolveDlopenFlags(mode, false));"
assert s.count(a)==1
s=s.replace(a,'''#if defined(__ANDROID__)
  // Android environment is set by the game Activity before SDL_main.
  // Only intercept the Vulkan loader, not unrelated libraries.
  const char* driver = std::getenv("SKYLANDS_DRIVER_NAME");
  if (path == lib_names::kVulkanLoader && driver && *driver) {
    const char* dir = std::getenv("SKYLANDS_DRIVER_DIR");
    const char* hooks = std::getenv("SKYLANDS_HOOK_DIR");
    const char* tmp = std::getenv("SKYLANDS_DRIVER_TMP");
    if (!dir || !hooks || !tmp) return false;
    // Retain the hook library for the isolated Vulkan namespace lifetime.
    static void* tools = dlopen((std::string(hooks) + "libadrenotools.so").c_str(), RTLD_NOW | RTLD_LOCAL);
    using OpenDriver = void* (*)(int,int,const char*,const char*,const char*,const char*,const char*,void**);
    auto open = tools ? reinterpret_cast<OpenDriver>(dlsym(tools,"adrenotools_open_libvulkan")) : nullptr;
    if (!open) {
      __android_log_print(ANDROID_LOG_ERROR,"Skylands","AdrenoTools missing; choose system driver");
      return false;
    }
    constexpr int kCustomDriver = 1; // ADRENOTOOLS_DRIVER_CUSTOM, pinned upstream API
    handle_ = open(RTLD_NOW | RTLD_LOCAL,kCustomDriver,tmp,hooks,dir,driver,nullptr,nullptr);
    __android_log_print(handle_ ? ANDROID_LOG_INFO : ANDROID_LOG_ERROR,"Skylands",
        "Custom Vulkan loader %s (%s); actual GPU properties must be checked",handle_?"opened":"failed",driver);
    // No silent application fallback. Upstream hook may still fall back internally.
    return handle_ != nullptr;
  }
#endif
'''+a)
p.write_text(s)
