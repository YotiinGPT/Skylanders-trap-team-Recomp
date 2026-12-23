# Trap Team public hook reference for the XDroid360 port

Status: research-only address inventory. This is not an executable game profile, not a renderer patch, and not a replacement runtime. XDroid360 remains the only platform/runtime base.

## Source and executable identity

The public title-specific reference is [tsapZ/TrapTeamRecomp](https://github.com/tsapZ/TrapTeamRecomp) at `de3d1982844fc2d484b2dd70df0e48a4bb9d6589` (2026-12-22). Its README identifies the project as MIT-licensed while third-party components retain their own licenses. The ReXGlue runtime, kernel, portal implementation and renderer are **not** imported into Skylands.

The public repository pins one `default.xex` SHA-256 in [docs/game/default.xex.sha256](https://github.com/tsapZ/TrapTeamRecomp/blob/de3d1982844fc2d484b2dd70df0e48a4bb9d6589/docs/game/default.xex.sha256): `f1d2373e4507e21cc371e6f22d02e909602a1b5bc4704896c3c099cc64002a35`. Its [code pin](https://github.com/tsapZ/TrapTeamRecomp/blob/de3d1982844fc2d484b2dd70df0e48a4bb9d6589/docs/game/default.xex.code) is load address `0x821A0000` with page-table SHA-256 `08c372fa42acfd04eb2d3ec047dfe92552e67c597d46f4f174673d2ee8c65687`.

The local development-only import contract uses Title ID `41560911` and explicitly labels two verified XEX hashes as PAL and LATAM. Both are recorded against the same upstream code load address `0x821A0000` and page-table SHA-256 `08c372fa42acfd04eb2d3ec047dfe92552e67c597d46f4f174673d2ee8c65687`. The public upstream reference lists the PAL hash; the LATAM label comes from the local verified metadata. This establishes code identity, not full region-resource parity or title-update compatibility: those still require inspection of the owner's extracted disc resources and the selected update.

## Title-specific hook candidates

The following are **reference candidates only** from the public `config/default.toml`. They must be revalidated against the exact private XEX and update, then translated to the pinned XDroid360 PPC context and native renderer interfaces. No candidate is enabled by this document.

| Area | Guest address | Publicly documented role | XDroid360 decision |
|---|---:|---|---|
| setjmp / longjmp | `0x827D51A0` / `0x827AA680` | CRT context save/restore codegen fixes | Compare XenonRecomp output and ABI before adding to the private profile. |
| Bink header / close | `0x821A3DA0` / `0x821A5FE8` | Movie header read and movie-close boundary | Defer; not a first-boot or gameplay gate. |
| Frame-time floor | `0x82291174` | Compares the game's lower frame-time bound | Keep original timing for the 30 FPS target; do not transplant a high-FPS fix blindly. |
| Scene size | `0x8243F650` | Reads the render-target dimensions and scale | High-priority renderer audit; confirm Trap Team's target formats, dimensions and lifetime. |
| EDRAM planning | `0x824440A4`, `0x823EBDE0`, `0x823ECAA0` | EDRAM heap size, tiling threshold and depth base | High-priority Xenos/Vulkan audit; do not copy assumptions about the SDK's EDRAM tile count. |
| FXAA scale | `0x82303D78` | Computes FXAA sample offsets from frame dimensions | Optional; defer until base render output is correct. |
| Expanded FOV / HUD | `0x8230F784`, `0x8230F7F0`, `0x821DD2D4` | Two camera projection calls and UI width | Intentionally disabled: initial target remains 16:9 at 1280×720. |

The public [title-update address map](https://github.com/tsapZ/TrapTeamRecomp/blob/de3d1982844fc2d484b2dd70df0e48a4bb9d6589/config/title_update_addresses.txt) records per-address matches and shifts. A base-XEX address is not automatically valid after a title update; select and verify the matching map before codegen or hook registration.

Script, cheat, physics and presentation hooks in the public reference are not part of the initial Android port. Avoid enabling cosmetic or gameplay-modification hooks before menu and ordinary gameplay work.

## Shader and renderer boundary

The pinned XDroid360 shader library currently documents donor-specific ERF, SoD PAK and UE3 content paths. Those formats and donor shader packs are not evidence of Trap Team shader coverage. The existing private scan found no matches for the donor container signatures in the inspected XEX text/metadata ranges; that is not proof that the full disc or runtime contains no shaders.

Next valid shader step is local inspection of the owner's extracted Trap Team resources or a controlled runtime capture, followed by a Trap Team-specific parser/adapter that feeds the existing XDroid360 XenosRecomp → HLSL → DXC/SPIR-V pipeline. Record source/container hashes and validate SPIR-V plus visual output. Keep Xenia fallback for diagnosis and do not enable the native path on guessed shader offsets.

## Gate order

1. Privately verify the exact XEX hash, code pin, Title ID and title-update revision.
2. Run the pinned XenonRecomp toolchain locally; keep generated C++/ARM64 objects and link reports private.
3. Compare the real undefined-import inventory and generated PPC mapping table with the XDroid360 ABI. The four NonController XAM entry points currently compile in the donor runtime, but that does not prove Trap Team calls them.
4. Revalidate the scene/EDRAM hook instructions and shader/resource coverage before enabling native Vulkan.
5. Only after a complete no-undefined title link, package the existing Skylands Android identity. The DAO profile build and portal link-check artifacts are not Trap Team.

No XEX, generated title code, game assets, proprietary libraries or signing material are stored in this document or uploaded by CI.
