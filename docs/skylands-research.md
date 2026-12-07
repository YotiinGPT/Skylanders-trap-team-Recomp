# Skylands Native — Trap Team research v0.0.2

Independent experimental branch of the Android Wind Waker HD recompilation project (MPL-2.0).
Upstream license and notices remain in place. This is not a playable Skylanders APK.

## Verified input profiles
- USA base: 000500001017C600 v1.
- USA update: 0005000E1017C600 v16, chosen as the first translation target.
- Both have 351 relocation-referenced import entries in the prior local inventory (unique names may differ from entry count).
- See tools/skylands/trap_team.json for exact RPX SHA-256 and entry points. Use your own legally obtained dumps; no game code or assets are committed.

## Run locally
Requires Python 3.10+ from the repository root. No Android SDK needed for the research probe.
```
python tools/skylands/probe.py path/to/update.zip --identify-only --output identity.json
python tools/skylands/probe.py path/to/update.zip --output report.json
python tools/skylands/probe.py path/to/update.zip --output translation-report.json --translate-dir ../trap-team-local-generated
python -m unittest discover -s tools/skylands -p 'test_*.py'
```
The last probe command is optional, emits game-derived C locally outside the checkout, and deliberately disables every inherited Zelda hook. Do not publish generated code. This is translation research, not an APK. Unhandled opcodes and inaccurate function discovery are blockers, not successful emulation. Base v1 is accepted for inspection only.

## Compatibility plan
1. Run upstream RPX discovery; validate its boundaries against Trap Team's preserved function symbols and relocation tables.
2. Audit referenced imports by library and validate actual ABI/semantics. Coreinit (136 including data), GX2 (101), audio (32), nsyshid (9), controls (15), saves (9), other services. Presence of a name in runtime sources is not proof of support.
3. Test C translation and then LLVM AArch64 isolated-function execution. Current LLVM compile path uses release::select(prog.entry) and Zelda-specific maps; do not bypass the guard to boot Trap Team.
4. Isolate game-specific native hooks, save formats, loader and Android package. Preserve upstream default behavior.
5. Implement and test HID portal client attach/read/write and callbacks before attempting full gameplay.
6. Boot with the user's complete base + update. Target POCO F7, 30 FPS first.

No changes to existing Zelda APK identity or runtime launch behavior. No actual native execution, portal or Android build claimed.
