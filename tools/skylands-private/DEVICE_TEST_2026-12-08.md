# POCO F7 — device test record, 2026-12-08

User reports:
- v0.4 reaches gameplay, but FPS varies 20–27, with occasional drops to 10. Screenshot: 28.5 guest FPS, 35.1 ms average, P95 50 ms, process CPU 35.9%, CPU thermal sensor 89.1 C, GPU 79.1 C, battery 91% / 35.6 C, PSS 1962 MB, available RAM 3938 MB.
- v0.4.1 hangs on Soda Springs loading. Screenshot: 0 guest FPS/no new frames, process CPU 32.5%, CPU 90.7 C, GPU 52.2 C, battery 86% / 34.2 C, PSS 1596 MB, free RAM 3867 MB.
- v0.4.2 Recovery reaches introduction, then hangs when selecting Skylander. Screenshot: 0 guest FPS/no new frames, process CPU 34.5%, CPU 72.3 C, GPU 54.2 C, battery 90% / 34.2 C, PSS 1903 MB, available RAM 5426 MB.
- Audio issues reported; exact audio symptom not yet established.
- User reports substantial heat even before finishing first level and very fast battery drain. No further device tests for now at user's request. Prior v0.3 device shutdown after heating/freezing.
- GPU occupancy unavailable; screenshot temperatures are sensor readings, not verified junction temperatures. Battery percentages are from separate screenshots, cannot establish drain rate. Guest frame counter alone cannot diagnose deadlock.

Priorities: stability and energy efficiency before FPS, no thermal bypass, no overclock, no request for repeated hot-device testing. Maintain 30 FPS cap. Investigate portal pause ownership/release and prompt watcher memory scans (500 ms rescans, 30 ms poll), XMA/audio underruns, ISO/decompression, pipeline preparation and thread contention. Do not assert root cause without logs. FH4Droid v0.9.10 and DS2 recomp are reference implementations, not drop-in patches. Keep custom launcher, controls, saves, figures, SWAP and driver selection. Share Log v0.4.3 should collect diagnostics locally; public shell CI is not playable APK. Preserve Wii U branch. Do not label a build thermally safe until validated; user can defer tests indefinitely.
