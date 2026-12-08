# Skylands v0.4 — estabilidade e desempenho Android

Reference reviewed: [Lazaer-YZY/ds2-sotfs-recomp @ 7af1c92](https://github.com/Lazaer-YZY/ds2-sotfs-recomp/tree/7af1c924d93452c736184d80bde45c4000c828e6), GPL-3.0. The DS2 port uses a substantially modified ReXGlue v0.10.0 tree; Skylands uses the separately pinned tsapZ SDK. This study is architectural, not a wholesale SDK replacement. No DS2 source copied by this commit.

## Observations
User reported approximately 15 FPS at the low end, significant heat, a freeze during exit and phone shutdown after the freeze. Shutdown cause is unconfirmed: no boot reason, kernel trace, temperature data or memory evidence. Do not infer thermal shutdown. v39 corrected the earlier title screen rendering problem. Do not change thermal protections, clocks, power keeper or use CPU boosts.

## Stage 1 implemented
- Keep 30 FPS target. Independent startup toggles: pipeline creation worker count 2 (pinned SDK's auto value uses 3/4 of reported logical CPU count), and inexpensive bilinear output without dithering (TrapTeam upstream defaults to FSR and dithering). Defaults on for conservative experimental baseline; toggle off for reference A/B. Neither changes guest render resolution or proves higher FPS. Limiting shader workers may prolong initial compilation.
- Separate low-frequency (10 s) foreground telemetry worker, logs last known process PSS, available memory, CPU core equivalent, battery temperature and Android thermal status/headroom (when available), plus timestamp/PID. Writes a single bounded atomic snapshot to app external files `skylands-perf-last.txt`; logcat tag SkylandsPerf. Not a hardware GPU/CPU temperature reading. No root; no fabricated FPS. Stops on pause, closes on destroy. Warns at Android severe thermal status; no automatic kill from thermal monitor.
- Preserve v0.3.1 portal/touch fixes and existing exit fallback. This commit does not prove clean exit, repair the kernel or guarantee a device cannot reboot.

## Next implementation priorities (separate, measurable changes)
1. Native frame counter and per-frame timings: guest frame, CPU/command preparation, GPU timestamps if supported, present wait, shader queue, memory. Low-rate durable last heartbeat and shutdown phase markers. Capture boot reason via ADB after any reboot, before running again. Audit SDL pause/resume/quit, GPU fence waits, TerminateTitle, FlushShaderStorage and worker joins. No forced device shutdown.
2. DS2's presenter worker and Android pre-rotation: SDK lacks the DS2 flags present_hilo_propio/present_pre_rotation. Port narrowly with correctness tests and compatible ABI; preserve UI/portal, frame pacing and driver recovery.
3. Upload buffer trim and idle render-target eviction (DS2 defaults 8 MiB free per pool, 30 s idle). Those settings do not exist in our pinned SDK. Need fence-safe release, budgets and instrumentation, not arbitrary cache clears.
4. Check redundant guest memory page invalidation and draw skip optimizations against Trap Team's readbacks and texture correctness. Do not change Xenos multiply rules or import game-specific patches based on DS2 alone.
5. CPU affinity only after profiling actual Trap Team threads and topology. DS2 measured on Snapdragon 8 Gen 2; do not copy its core mask to 8s Gen 4. Avoid aggressive affinity/priority/uclamp and do not disable OS protections. Native pause at frame boundary and audio hold require title-specific validation.
6. Render resolution: DS2 implements game-specific lower-resolution hooks; our pinned SDK's draw_resolution_scale_x/y minimum is 1. Changing video mode or swapchain output alone does not guarantee lower guest render resolution. Analyze Trap Team guest viewport/EDRAM before offering true 540p/720p presets. Keep 30 FPS until stability verified.
7. Later shareable shader seed, exact game/version/translator identity; driver-specific pipeline cache kept separate. DS2 seeds shareable cache from real runs; don't import DS2 cache into Skylands.

## Test gate
Keep the known working v39 driver and existing ISO. No long stress run while device is hot. Compare one option at a time on same scene and cache state. Record cold/warm boot, title, first playable stage, median and p95/p99 frame time, memory, thermal status, exit/reopen; stop if heat or system instability occurs. Verify save/figure integrity. 30 FPS = 33.33 ms budget; 15 FPS = 66.67 ms. Stable play and predictable exit are release criteria, not 40/60 FPS. No claims of improvements until measured.

Sources:
- [Android defaults and renderer notes](https://github.com/Lazaer-YZY/ds2-sotfs-recomp/blob/7af1c924d93452c736184d80bde45c4000c828e6/app/src/android/ds2_android.cpp)
- [Thread affinity](https://github.com/Lazaer-YZY/ds2-sotfs-recomp/blob/7af1c924d93452c736184d80bde45c4000c828e6/app/src/android/ds2_affinity.cpp)
- [RuntimeActivity](https://github.com/Lazaer-YZY/ds2-sotfs-recomp/blob/7af1c924d93452c736184d80bde45c4000c828e6/android/app/src/main/java/com/ds2recomp/android/RuntimeActivity.java)
- [Watchdog](https://github.com/Lazaer-YZY/ds2-sotfs-recomp/blob/7af1c924d93452c736184d80bde45c4000c828e6/app/src/ds2_watchdog.cpp)
- [Pinned Skylands pipeline cache](https://github.com/tsapZ/rexglue-sdk/blob/6126550abb9f863b06f1382323abfe5e3bbad4b0/src/graphics/vulkan/pipeline_cache.cpp)

## Stage 2 — runtime changes
- Incremental upload-buffer reclamation based on the pinned SDK's existing completed submission index. Opt-in/out launcher toggle (initially enabled); budget 16 MiB per pool, at least two retained pages, at most four released per call, never release the current writing page or submitted list, check fence index before deletion. Inspired by DS2's measured 8 MiB setting; independently implemented, no wholesale DS2 source imported. This is not a hard cap on GPU memory and does not trim textures or render targets. A/B on loading and gameplay; allocation churn may worsen stutters.
- Native guest VdSwap timestamps after the existing limiter, a bounded 120-sample window (last 2 s), average FPS/frametime and P95 interval, no GPU-timestamp claims. JNI snapshots and persisted thermal journal; unavailable metrics remain N/D. Zero after 2 s without new swaps, including pause/loading; not automatically a crash. No extra per-frame allocation; process-lifetime state to avoid teardown races.
- Existing frame gate now has an independent Android background reason, toggled at onStop/onResume, released before exit; portal ownership remains separate. This is frame-boundary hold, not suspension of all guest threads/audio. Test app switching, portal close and exit with the new option independently disabled if needed.
- Additional shutdown phase logging around TerminateTitle and FlushShaderStorage. No bypass of normal termination or saving; existing isolated-process fallback stays. Exact freeze cause remains unconfirmed.
- Pending: render-target eviction, actual GPU timestamp/usage and CPU/GPU sensor access, asynchronous presenter/pre-rotation, native audio pause, topology-specific CPU profiling and true guest resolution adjustments. Do not claim these implemented. No proven performance gain until device measurement. No system settings altered.
