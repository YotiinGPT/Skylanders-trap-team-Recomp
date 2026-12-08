#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Adapt the pinned production portal startup for Android. No proprietary data."""
from pathlib import Path
import sys

p = Path(sys.argv[1]) / "src/portal_rex/portal_rex.cpp"
s = p.read_text()
def replace(old, new):
    global s
    if s.count(old) != 1:
        raise RuntimeError("Pinned portal source changed: " + old[:80])
    s = s.replace(old, new)

replace('REXCVAR_DEFINE_STRING(portal_mode, "hybrid", "Portal",',
        '''#if defined(__ANDROID__)
#define SKYLANDS_DEFAULT_PORTAL "software"
#else
#define SKYLANDS_DEFAULT_PORTAL "hybrid"
#endif
REXCVAR_DEFINE_STRING(portal_mode, SKYLANDS_DEFAULT_PORTAL, "Portal",''')
replace('REXCVAR_DEFINE_STRING(portal_figures_dir, "", "Portal",',
        '''#if defined(__ANDROID__)
REXCVAR_DEFINE_STRING(portal_swap_bottom, "", "Portal", "Startup SWAP lower half, slot 2");
REXCVAR_DEFINE_STRING(portal_trap, "", "Portal",
                      "Private raw trap file to place in slot 1 at startup; "
                      "the game saves changes back to this file.");
#endif
REXCVAR_DEFINE_STRING(portal_figures_dir, "", "Portal",''')
replace('''      REXLOG_WARN("Portal: placed an all-zero test figure in slot 0");
    }
  }''',
        '''      REXLOG_WARN("Portal: placed an all-zero test figure in slot 0");
    }
#if defined(__ANDROID__)
    const std::string bottom_path = REXCVAR_GET(portal_swap_bottom);
    if (!bottom_path.empty()) {
      const auto top = portal::LoadFigureFile(Utf8ToPath(figure_path));
      const auto bottom = portal::LoadFigureFile(Utf8ToPath(bottom_path));
      if (!top || !bottom || portal::ReadFigureId(*top) < 2000 ||
          portal::ReadFigureId(*top) > 2015 || portal::ReadFigureId(*bottom) < 1000 ||
          portal::ReadFigureId(*bottom) > 1015 || !software->HasFigure(0) ||
          !PlaceFigureFromFile(2, Utf8ToPath(bottom_path))) {
        if (software->HasFigure(0)) RemoveFigureFromSlot(0);
        REXLOG_WARN("Portal: incomplete startup SWAP pair; select again in menu");
      }
    }
    const std::string trap_path = REXCVAR_GET(portal_trap);
    if (!trap_path.empty()) {
      const auto path = Utf8ToPath(trap_path);
      const auto trap = portal::LoadFigureFile(path);
      if (!trap || !portal::ReadTrapVillain(*trap) ||
          !PlaceFigureFromFile(1, path)) {
        REXLOG_WARN("Portal: invalid or unavailable startup trap; slot 1 left empty");
      }
    }
#endif
  }''')
replace('''void SwitchPortalMode(std::string_view mode_text) {
  const auto mode''',
        '''void SwitchPortalMode(std::string_view mode_text) {
#if defined(__ANDROID__)
  // Android alpha uses the actual virtual portal; physical USB requires a
  // separate Android permission and USB host implementation.
  if (mode_text == "usb" || mode_text == "hybrid") {
    REXLOG_WARN("Physical USB portal is not supported on Android; using software");
    mode_text = "software";
  }
#endif
  const auto mode''')
p.write_text(s)

# Keep the existing hardware interface, but explicitly report no physical
# device on Android. Do not link host libusb/hidraw into the Android process.
root = Path(sys.argv[1])
cmake = root / "CMakeLists.txt"
c = cmake.read_text()
old = """    set(HIDAPI_WITH_TESTS OFF CACHE BOOL "" FORCE)
    set(BUILD_SHARED_LIBS OFF)
    add_subdirectory(thirdparty/hidapi)"""
new = """    if(ANDROID)
        add_library(skylands_android_hid_headers INTERFACE)
        target_include_directories(skylands_android_hid_headers INTERFACE
            "${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/hidapi/hidapi")
    else()
        set(HIDAPI_WITH_TESTS OFF CACHE BOOL "" FORCE)
        set(BUILD_SHARED_LIBS OFF)
        add_subdirectory(thirdparty/hidapi)
    endif()"""
if c.count(old) != 1:
    raise RuntimeError("Unexpected portal HIDAPI CMake")
c = c.replace(old, new)
old = """        src/portal/usb/usb_portal.cpp
        src/portal/usb/xbox360_portal.cpp"""
if c.count(old) != 1:
    raise RuntimeError("Unexpected USB source list")
c = c.replace(old, """        $<$<BOOL:${ANDROID}>:src/portal/usb/android_unavailable.cpp>
        $<$<NOT:$<BOOL:${ANDROID}>>:src/portal/usb/usb_portal.cpp>
        $<$<NOT:$<BOOL:${ANDROID}>>:src/portal/usb/xbox360_portal.cpp>""")
old = 'if(CMAKE_SYSTEM_NAME STREQUAL "Linux" AND TARGET hidapi::libusb)'
if c.count(old) != 1:
    raise RuntimeError("Unexpected HID backend selection")
c = c.replace(old, 'if(ANDROID)\n        set(_skylanders_hidapi skylands_android_hid_headers)\n    else' + old)
cmake.write_text(c)
(root / "src/portal/usb/android_unavailable.cpp").write_text(
    (Path(__file__).parent / "runtime/android_unavailable.cpp").read_text())
print("Android production portal defaults to software; startup trap slot enabled.")

# Android-only visual pacing. Keep game-prompt reveal, cancellation, slot writes
# and the existing busy/fallback safety gate intact. No change to input semantics.
menu = root / "src/portal_rex/portal_menu.cpp"
m = menu.read_text()
def menu_once(old, new):
    global m
    if m.count(old) != 1:
        raise RuntimeError("Pinned portal menu changed: " + old[:100])
    m = m.replace(old, new)

# When a title supplies the zoom-out signal, start the transition earlier.
# Trap Team primarily uses its own prompt watcher; that path is left intact.
menu_once(
    '    if (!revealed_) reveal_at_ = Clock::now() + std::chrono::milliseconds(600);',
    '''#if defined(__ANDROID__)
    if (!revealed_ && !reveal_at_) reveal_at_ = Clock::now() + std::chrono::milliseconds(350);
#else
    if (!revealed_) reveal_at_ = Clock::now() + std::chrono::milliseconds(600);
#endif''')
menu_once(
    '''    // Fades in over 0.2 s.
    FadeVertices(dl, first_vertex,
                 std::chrono::duration<float>(Clock::now() - reveal_time_).count() / 0.2f);''',
    '''#if defined(__ANDROID__)
    // Smoothstep avoids the abrupt start/end of a linear fade; use elapsed
    // steady-clock time so pacing is independent of the device frame rate.
    const float t = std::clamp(
        std::chrono::duration<float>(Clock::now() - reveal_time_).count() / 0.26f,
        0.0f, 1.0f);
    FadeVertices(dl, first_vertex, t * t * (3.0f - 2.0f * t));
#else
    // Fades in over 0.2 s.
    FadeVertices(dl, first_vertex,
                 std::chrono::duration<float>(Clock::now() - reveal_time_).count() / 0.2f);
#endif''')
# Keep lazy texture uploads, with a slightly smaller frame budget on mobile.
menu_once(
    '  static constexpr double kMsPerFrame = 4.0;',
    '''#if defined(__ANDROID__)
  static constexpr double kMsPerFrame = 3.0;
#else
  static constexpr double kMsPerFrame = 4.0;
#endif''')
menu.write_text(m)
print("Android portal: eased 260ms reveal, 350ms zoom cue, mobile picture budget; safety gates unchanged.")

