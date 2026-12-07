# Skylands v0.0.4 — general compiler preparation

Local audit of the exact v16 RPX: 3,381 declared import symbols (3,357 functions and 24 data), but only 351 relocation-referenced (343 functions and 8 data). 7,816 REL24 function relocations and 57 data-immediate relocations. All import relocations in .text. The inherited loader eagerly resolves all imports and caps missing-function stubs at 1,024; blindly enabling the Zelda loader risks exhausting it. The new optional Program mode keeps only relocation-referenced imports while preserving their original data-slot assignment. It also seeds valid sized STT_FUNC entries and bounds the jump-table backward scan. Dynamic imports still require a separate OSDynLoad audit.

The locally mirrored decoder classification recognized all 2,174,515 unique aligned words within sized function symbol ranges (out of 2,174,661 .text words). This is not an execution or semantic-coverage measurement; words can include data and no ABI validation was performed. See compiler-preflight-v16.json.

## Standalone host compiler
A separate LLVM 20 host-only build now opts into the exact SHA-256 v16 profile, no Zelda hooks or patches, identity address map, conservative register state, O2, 300 functions per module and two workers. Existing APK version guard remains in place. The compiler outputs ARM64 objects only, not a linked runtime.
On Linux/WSL with LLVM 20 and Android NDK:
```sh
export ANDROID_NDK_ROOT=/path/to/android-ndk
bash tools/skylands/build_host_llvm.sh /tmp/skylands-tools
/tmp/skylands-tools/skylands-llvm /path/to/tfbGame_cafe.rpx /tmp/skylands-tools/ops.bc /tmp/trap-team-objects
```
The output directory must be new and outside the source checkout. Keep all game-derived files private; never upload them. CI uses only a synthetic RPX to test parser and reject wrong game identity. No full Trap Team LLVM object build, Android runtime or gameplay verified yet.
