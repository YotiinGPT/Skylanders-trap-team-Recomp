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
p.write_text(s)
print("Android production portal defaults to software; startup trap slot enabled.")
