# Skylands — Xbox 360 handoff

Baseline 2026-12-08: Codex commit 8902bb218f65e68a9369db3e46ee9c5fa6bc677c. CI run 48032769790 succeeded; log reports AArch64 and 16 KiB ELF alignment for the runtime, Xenos plugin, libc++ and skylands-runtime-check. This is cross-link and ELF verification, not execution. The checker exercises a Vulkan provider, kernel and XAM dispatcher only when run on a compatible Android device. No device result, game boot or gameplay recorded. Wii U branch is backup only.

Private codegen work: added tools/skylands-private/prepare_private_codegen.py and synthetic unit tests with independent CI. No XEX or generated output in CI. The helper checks the original PAL SHA-256, requires a new workspace outside Git, removes the public clone's Git metadata before copying the verified input and runs the pinned upstream manifest using a host executable supplied by the owner. The source checkout pin is checked; executable provenance is the user's responsibility. The script has not been run on a real XEX. Codex's unpublished workspace changes are not available here.

## Local private codegen procedure (Linux workstation; not public CI)

Build the host tool from the pinned SDK using Clang >=18, CMake >=3.25, Ninja and the SDK's Linux development dependencies (see upstream README).
```sh
git clone https://github.com/tsapZ/rexglue-sdk.git rex-sdk
git -C rex-sdk checkout --detach 6126550abb9f863b06f1382323abfe5e3bbad4b0
git -C rex-sdk submodule update --init --recursive
cmake -S rex-sdk -B rex-sdk/build-host -G Ninja -DCMAKE_C_COMPILER=clang -DCMAKE_CXX_COMPILER=clang++ -DCMAKE_BUILD_TYPE=Release -DREXGLUE_USE_VULKAN=ON -DREXGLUE_ENABLE_TRACY=OFF
cmake --build rex-sdk/build-host --target rexglue --parallel 2
```
Locate the resulting host rexglue in rex-sdk/out/linux-amd64 (or linux-arm64 on ARM64 Linux). Run the following from the Skylands repository; replace paths with actual local paths. This procedure is not yet tested end-to-end with the real game.
```sh
python3 tools/skylands-private/prepare_private_codegen.py \
  --xex /private/disc/default.xex --workspace /private/trapteam-work \
  --sdk-checkout /path/rex-sdk --rexglue /path/rex-sdk/out/linux-amd64/rexglue
```
The destination parent must exist and must be outside any Git checkout. Keep the entire workspace, logs and generated/default private. Only the exact PAL hash is accepted; alternative code-equivalent region support requires separate verification. Do not upload any output. The extracted game assets remain a separate private input.

## Next work

- Run the existing skylands-runtime-check on a real ARM64 phone: use audit_android_patches.sh --build-android with a new private staging directory and run_device_check.sh with adb. Check Vulkan, kernel and XAM; no window/swapchain coverage in that CLI.
- Adapt actual TrapTeamRecomp game target to Android shared library and SDL3 launch with host-generated sources, avoiding execution of a cross-built codegen binary. Retain title hooks and manifest.
- Build/import resources privately; implement Android surface and real frame presentation, portal persistence, saves and controls. Do not call the build playable until tested.
- Check license obligations before redistributing any runtime binary with Android reference patches.

## Trap Team virtual traps

The pinned production portal already implements 11 trap elements (IDs 210–220), 46 base villains and six variant villains. The Android adaptation in tools/skylands-xbox360/adapt_android_portal.py sets the default backend to software and adds an optional startup trap path (portal_trap, slot 1). Slot 0 retains upstream portal_figure. It reuses upstream PlaceFigureFromFile, the real XAM handler, and its save callback. Apply the script once to the pinned portal checkout used by the private title build; use private writable figure files, not shared originals. The production portal target itself is not yet linked for Android; the current CI checks the source adaptation and builds the separate runtime checker. No USB portal is required for software mode.

The expanded Android runtime checker uses real guest-memory XAM dispatch with a catalog character, an empty air trap and a Kaos trap, reconstructs all 64 blocks of each, tests invalid element rejection, replays an unchanged write with atomic file persistence, and removes the occupied trap. These are protocol/fixture checks, not evidence of an actual capture or gameplay. Device execution still requires adb and the previously documented private staging procedure. The runtime checker uses a new test directory to avoid overwriting existing saves. The app/game loader remains to be integrated with the private generated Trap Team code and actual SDL3 Android surface.

## Private Android title APK build path

The private builder is an initial, unvalidated integration of the real title target, not an APK release. It reuses the pinned patched SDK, portal and existing hooks, changes the game executable to an Android shared library, and requires host-generated code before cross-compilation. It preserves upstream XEX verification and disables only the desktop executable icon. The SDL activity uses the Xenos/Vulkan backend and software portal; optional private starter.dump and trap.dump are passed to the production handler. No game assets are packaged. The title library itself contains game-derived code and must never be published. No public CI executes this builder.

On the owner's Linux PC, with the NDK r28c, Android SDK API 35/build-tools, Java, Clang, CMake, Ninja, Python >=3.11 and the private codegen workspace already prepared:

```sh
bash tools/skylands-private/build_private_apk.sh /private/trapteam-work
```

This first attempt changes the private workspace; use a fresh workspace if it fails and keep its configure.log/build.log private. It may hit unported Android code in production title or portal targets, and SDL JNI exports / presentation are not yet validated. Keep all upstream sources and license notices; do not distribute the binary. After successful build, install with adb and place your extracted disc in the app-specific external files/game directory, and optional 1024-byte private starter.dump and trap.dump in files/Figures. Package dev.skylands.nativeapp; no ISO/SAF importer yet. Use physical controls initially; touch overlay is pending. No APK, boot or gameplay is claimed by this commit.

## Stable Android signing identity (required for updates)

Keep the application ID dev.skylands.nativeapp for every integrated build. The old dev.skylands.probe diagnostic package is separate and cannot be upgraded into this app. Never generate a fresh signing key per build. On the owner's private workstation, create a persistent key once, outside Git and disposable workspaces, for example:

```sh
mkdir -m 700 -p "$HOME/.skylands-signing"
keytool -genkeypair -keystore "$HOME/.skylands-signing/skylands.p12" -storetype PKCS12 -alias skylands -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Skylands"
keytool -list -v -keystore "$HOME/.skylands-signing/skylands.p12" -alias skylands
```

Record the certificate SHA-256 without colons in a secure location. Back up the keystore securely; do not upload it or passwords to GitHub or chat. On each private build set SKYLANDS_KEYSTORE, SKYLANDS_KEY_ALIAS, SKYLANDS_KS_PASS, SKYLANDS_KEY_PASS, SKYLANDS_CERT_SHA256, SKYLANDS_VERSION_CODE and SKYLANDS_VERSION_NAME in the local environment. Enter passwords privately (for example shell read -s), never as command-line arguments. For PKCS12 the key password normally equals the store password. Increase versionCode above the last installed version each time; keep a local release record. The builder refuses to generate a new key, verifies the APK certificate against the expected fingerprint and only then names the final APK. Install updates using adb install -r or the Android package installer; preserve data by not uninstalling. Actual signing and upgrade testing require the private key and a built APK; neither is validated yet.

## Verified disc equivalence (2026-12-08)

Private inspection of the owner's two XEX2 files confirmed both are 9,252,864 bytes. PAL media 7A74A451 matches the upstream full SHA-256. The USA/PAL media 041803BB matches the same upstream code pin: 821A0000:08c372fa42acfd04eb2d3ec047dfe92552e67c597d46f4f174673d2ee8c65687. All bytes after offset 0x3000 match exactly; 321 bytes differ, confined to the headers. Payload SHA-256: 77fec3d564371ccf93b27e44149ef8838462501d0c15fbbe9a03b2ca9fe55d29. Both exact full hashes are now allowlisted by the private codegen and APK builder; no game bytes were committed. This supersedes earlier PAL-only notes. Language assets, boot, and runtime are not verified. Prefer the PAL reference for first codegen, then test the alternate disc resources. No claim that either game is playable.

## Host codegen tool build gate

The current chat execution environment has Clang 17, no ReXGlue binary, no NDK and cannot resolve github.com from its shell. ReXGlue requires Clang >=18. Both private XEX hashes and the common code pin were independently rechecked. The separate host-codegen workflow now builds the exact upstream Linux host tool with Clang 18 and verifies the CLI/linked dependencies. Only build reports, no game inputs or generated code, are uploaded. This is not title codegen. The same script can be run on a private Linux/WSL workstation with the listed development dependencies: `bash tools/skylands-private/build_host_rexglue.sh /private/rex-sdk`. Then pass its host binary and SDK checkout to prepare_private_codegen.py as documented above, followed by build_private_apk.sh with the persistent signing identity. Until the host tool and private build environment are available no actual title C++ generation or ARM64 game link is claimed.

Host CI run 48042929991 failed at memory.cpp (SSSE3 _mm_shuffle_epi8 target feature missing, reached 564/814). Restore the architecture baselines from the pinned SDK CMakePresets.json: -march=x86-64-v2 for C and C++ on x86_64, -march=armv8-a on aarch64. No SDK source modifications or Android changes. The fix must pass the next host build before claiming a usable compiler.

Host CI run 48044152725 passed the earlier SSSE3 failure but stopped at map_parser.cpp (std::expected/std::unexpected unavailable with Clang 18 and the selected libstdc++; 699/814 observed). Use Clang 20 as in the pinned upstream .github/workflows/_build-platform.yaml, retaining the architecture flags. The host builder now compiles and executes a small C++23 probe (expected, format, atomic_ref, SSSE3 on x86) before fetching/building the SDK. The actual host compile remains to be validated. No game input, Android runtime, or signing key is changed.

## Reusable host compiler / offline private codegen

Host tool build run 48045167651 passed with Clang 20, including executable link and codegen CLI. It uploaded only reports. The host workflow now exports a reusable Linux x86-64 kit with rexglue, librexruntime.so, exact public title sources, corresponding SDK/dependency source archive and checksums. No XEX, generated title code or title library enters CI. Use only the kit from the trusted workflow; SHA256SUMS detects corruption, not malicious replacement. Extract it, restore executable permission (chmod +x rexglue), then invoke in an offline private environment:

```sh
python3 tools/skylands-private/prepare_private_codegen.py --host-bundle /private/host-kit --xex /private/default.xex --workspace /private/trapteam-work
```

This replaces the network fetch of the title source and the need for a fresh host compiler checkout. The archive excludes installer binaries; Android build still needs patched dependencies and NDK. The kit build, offline codegen and actual game compile have not yet been validated. Preserve the permanent signing key and keep generated code private.

## Actual private Trap Team codegen — 2026-12-08

Verified host kit from CI run 48047577200, artifact 16160339595: all nine SHA256SUMS entries matched; host executable and shared runtime dependencies loaded on Debian 13 x86_64. Executed the pinned ReXGlue codegen against the owner's verified PAL XEX entirely in the private working environment. Log confirmed Title ID 41560911, media ID 7A74A451, internal version 0.0.0.20, and all 151 page runs after the first matched the header. Completed Register, Scan, Discover, GapFill, Merge, Validate and Write in 78.4 seconds. Codegen summary: 241 written, 0 unchanged, 0 deleted; 119 .cpp files (124,212,588 bytes), 120 .h files, sources.cmake and codegen.build.stamp verified. Generated directory approximately 122 MiB. Codegen reported 20 'Unexpected float16_4 pack instruction' diagnostics; these need review before claiming correct execution. No generated code, XEX, logs or title binary were uploaded or committed. Android game compilation remains blocked in the private environment by absent Android SDK/NDK (host Clang 17 is not the Android compiler). Next step: provision the pinned NDK r28c and patched Android dependencies in the private environment, cross-compile the actual title with existing hooks and production portal, resolve compile/link failures, then package with the persistent signer. Runtime execution and gameplay untested.

## Native compilation gate after real codegen

Privately verified that the generated 119 C++ files persist. Compiled five actual recompiled translation units (recomp.0 through recomp.4) to x86-64 relocatable objects with local Clang 17 at -O0, all five successful. This is a host smoke test only, not Android code or a linked title. The private container has no Android NDK; direct official download failed DNS and the external file download route could not fetch the NDK. No SDK redistributable was uploaded. The private builder now supports --native-only (no signing key or Android Java SDK required), --package-only for a verified native stage, creates the missing thirdparty directory in offline title kits, uses PIC and verifies the title ELF and 16 KiB segment alignment before packaging. The full production portal is now compiled and linked in the Android runtime CI, using an explicitly unavailable physical-USB backend on Android while retaining actual software/XAM emulation; USB/hybrid selections fall back to software. Physical USB support is deferred until Android USB host permission/transport integration. No game inputs or objects published. CI must validate these changes; the actual ARM64 title link is still pending. Private native command: bash tools/skylands-private/build_private_apk.sh /private/trapteam-work --native-only ; then --package-only using the same NDK and persistent signing key.

Runtime CI 48051083019 reached 754/809 and failed in the Android unavailable physical USB backend: UsbPortal::traffic_ requires an explicit PortalTrafficLog constructor. Initialize the logger with a disabled sink and zero line budget; physical USB remains unavailable, production virtual portal unchanged. Private preparation CI 48051083025 passed. Next CI must validate the full portal link; no title ARM64 build or APK claimed.

## Private ARM64 toolchain provisioning

Runtime/full software portal integration CI 48052477076 passed 809 steps. Private codegen outputs (119 C++ files) and five host smoke-test objects remain present. Direct NDK download from the private shell again failed DNS. The separate toolchain workflow exports only the open-source standalone compiler components from the pinned NDK r28c with notices/provenance, retaining ARM64 sysroot libraries, and verifies an actual C++23 Android API 28 shared-library link before artifact upload. No title input/output or signing secrets enter CI. The exported kit is not the complete NDK and has not yet been downloaded or tested privately; full title build still needs patched SDK/portal source dependencies. This provisioning is not title ARM64 compilation.

## Owner's phone compilation and relocatable link

The owner confirmed 119/119 generated files compiled on POCO F7 via Termux Clang 21.1.8, -O2, API 28, PIC. The privately transferred combined object was inspected: ELF64 AArch64 REL, 30,110 defined function symbols, 313 unique undefined symbols (232 guest imports). All 29 required exported C++ ABI/STL symbols were found in the pinned r28c libc++_shared.so; this is a symbol preflight, not a full ABI or runtime guarantee. No title object or generated code uploaded to GitHub. Add optional SKYLANDS_PRECOMPILED_OBJECT for private strict final link with original hooks, and SKYLANDS_DEPS_ARCHIVE for the trusted source-only Android dependency kit, avoiding network fetch inside the private environment. Actual combined title link, SDL/JNI startup, APK packaging and gameplay pending. Source export is unvalidated until CI completes.

## First integrated private title build

Source-kit CI 48080647032 (artifact 16177061479) and runtime CI 48080647096 succeeded. The source archive SHA-256 was verified in the private environment; the exact owner-provided 119-unit combined object was inspected as AArch64 REL. Configured the real trapteamrecompiled target with the pinned NDK r28c, Android API 28, Xenos/Vulkan, SDL3 Android, original title hooks, portal, and the precompiled object. The verified source-only archive lacks .git markers, so its SDK submodule check now checks extracted content instead; CMake 3.31 also requested an absent clang-scan-deps from the reduced NDK, so disable module scanning (this project does not require C++ modules). Configuration and Ninja generation succeeded locally after these changes. Four-job incremental Ninja build reached 361 private build object files, then was intentionally stopped at the execution boundary; no final title link yet. Resume the existing private build directory with ninja -j4 trapteamrecompiled (lower parallelism if memory is constrained). No proprietary inputs, generated code, objects, or logs published. APK packaging and device boot pending.

## Integrated native title link — successful

Private incremental Ninja build exited 0: 806 C/C++ support objects, with the owner's combined Termux -O2 object replacing all 119 generated translation units. The original game hooks, SDL3, software portal, Alchemy, XAM, audio and Xenos Vulkan are linked. The 7,371-line portal_menu.cpp alone was compiled with -O1 -g0 in the private workspace to finish within execution limits; all other flags unchanged. The final title link uses --no-undefined. Staged four ARM64 DYN libraries: libtrapteamrecompiled.so (~83 MiB), librexruntime.so (~89 MiB), librexgpu-xenos.so (~51 MiB), libc++_shared.so (~8.9 MiB). Verified PT_LOAD 16 KiB alignment, DT_NEEDED closure against API 28, absence of TEXTREL, exports rex_gpu_abi_version / rex_gpu_create, SDL_main in title and JNI_OnLoad / SDLActivity_nativeRunMain in runtime. Private SHA-256 manifest and native verification stamp preserved; no proprietary input or library uploaded. Static link success is not an Android loader/device boot or gameplay test. Android SDK packaging tools are absent in the private environment. Added separate public Java/manifest-only APK shell CI to avoid transferring game code. Its initial build is unvalidated; shell cannot run alone. Owner's final APK assembly and persistent signing remain pending. Preserve private build directory, do not rebuild the title unnecessarily.
