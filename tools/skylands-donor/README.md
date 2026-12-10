# Historical DS2 migration — superseded

The user selected XDroid360 as the primary base on 2026-12-09. See [current migration](../skylands-xdroid360/README.md). Retain this history for reference; do not continue the DS2 path as the primary build.

# Donor-first migration — user direction 2026-12-08
Supersedes incremental 0.4.x runtime experiments. 0.4.5 failed validation; do not package another old-stack APK. No new features or device tests until migration build and review pass. Branch skylands-xbox360-probe only; preserve Wii U backup and prior commits.
## Primary donor
DS2 SOTFS Recomp commit 7af1c924d93452c736184d80bde45c4000c828e6. Its README reports playable Android ARM64, Xenos Vulkan, including POCO F7/Adreno 825 reports. It documents 720p presentation, SDL3, original SDK v0.10.0 commit c94f5ebdcb3c9d1a460ca48e04f9758448f8d518. The published tree lacks most CMakeLists files in sdk/ and the app CMakeLists; README's dependency-copy instructions alone do not make the public snapshot complete. First attempt overlays the donor SDK sources as a unit on the exact documented upstream SDK (build manifests and third-party dependencies inherited); not claimed identical to the released binary. Resolve missing build metadata rather than invent runtime algorithms. Donor project GPL-3.0, SDK BSD-3-Clause notice; retain notices and review applicable licenses for any distributed derivative before release.
## Secondary donor
FH4Droid b146341a7057267a7850fd1cccba401957c509a2 / ShiftGlue 537b2b6465e612880597aa54e026b56f9aeacfc5: complete build pin and Android patches, but GPU target explicitly rexgpu-fh1 with Forza-specific executor; not a drop-in generic Xenos backend. Use its tested lifecycle/Android platform approach only where needed, not its game-specific renderer or assets.
## Integration
1. Compile donor generic SDK as a unit, without old Skylands performance patches.
2. Link the existing pinned Trap Team portal core and overlay against it. Keep current portal UI, saves and figure file formats. Repair only actual compatibility failures.
3. Regenerate the Trap Team guest code with matching codegen and relink against donor headers/libraries; old guest binary is not ABI-qualified. Keep title-specific hooks, validated game input and signing identity.
4. Integrate donor Android lifecycle, GPU driver management, presentation cap and cache using matching native contracts; no assumption Java/JNI names are interchangeable.
5. Private APK only after real integrated build; no old libraries or donor game binaries, no copyrighted game assets, no claims of performance before validation. No additional hot-phone tests requested. Prioritize stability and 30 FPS over feature work.
The initial CI workflow checks runtime compilation and portal linkage; missing build manifests, dependencies, licensing review and title codegen are explicit blockers. No APK is created by this workflow.
