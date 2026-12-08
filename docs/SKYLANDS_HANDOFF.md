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
