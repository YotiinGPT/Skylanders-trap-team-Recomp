# Skylands Native — runtime compatibility audit (research)

The exact USA v16 RPX inventory contains 351 distinct relocation-referenced imports (343 function and 8 data entries). The manifest in tools/skylands/imports-v16.json contains identifiers only, not executable bytes.

## Reference strategy
- WWHD Android remains the existing native base.
- NSMBU and SM3DW: alternate implementations of native GX2, Cafe OS and Android portability, MPL-2.0.
- Golden Fist/Tekken and Smash4PC: alternative Cafe OS implementations and Vulkan, MIT repositories; inspect individual license headers before copying.
- Fractal: emulator reference, not native code coverage. Portal protocol module already isolated. All nine nsyshid guest exports require adaptation.
- SplatPC (f64f3d9b0e21a9c1150518ff2876af369e6ee579): separate PowerPC decoder/semantics and Vulkan renderer. Not included in exact macro audit; different source layout.
- TrapTeamRecomp Xbox 360 (1e331c308f97e40d1c3bf5b9c9482e3cbce9bf51): consult [portal documentation](https://github.com/tsapZ/TrapTeamRecomp/blob/1e331c308f97e40d1c3bf5b9c9482e3cbce9bf51/docs/portal.md). Shared figure library, portal modes, script-state driven prompt and error screens, G.726 portal audio on Xbox. Do not transplant Xbox addresses, codec assumptions or hooks into Wii U.
 
Concrete candidates already inspected: Smash4PC runtime/src/os/sync.cpp exports OSFastMutex_Init/Lock/Unlock, OSInitSpinLock, OSAcquireSpinLock, OSReleaseSpinLock, OSInitEventEx and GHS mutex functions. NSMBU runtime/src/hle/coreinit_misc.cpp has OSDynLoad_Acquire/FindExport, memory/system and UC config routines. These are candidates requiring ABI and semantic checks, not proven Trap Team compatibility.

## Run
```
python3 tools/skylands/runtime_audit.py --output audit-output
```
Requires network access and git. Exact revisions of external sources are checked; no external code is committed. Reports include file/line evidence for each symbol, distinguish native candidates from emulator references and separate function from data. Matches can be stubs, aliases or wrong ABI; absent matches may be implemented by unrecognized registration styles. No compatibility percentage is implied.

## Integration order
1. Validate RPX translation/function boundaries against symbols, relocation semantics and unsupported opcodes.
2. Coreinit memory, scheduler, atomics, data imports and filesystem.
3. GX2 draw, display-list, MSAA and query paths, then audio and controller ABI.
4. Save and lifecycle, then guest nsyshid callbacks/portal persistence.
5. Offline account/network behavior; no unconditional success stubs.
6. Native Android launch only after the loader, runtime and version guards are adapted.

No gameplay or APK claimed by this audit.
