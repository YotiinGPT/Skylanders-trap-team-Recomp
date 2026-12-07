# Skylands Native — virtual portal research

Source: [Fractal](https://github.com/dfdx047/Fractal/tree/fe6cb383d46a7bbe2beed58a37e82dd4d78c863c), a Cemu Android fork (MPL-2.0).
The portal/catalog are adapted from [Skylander.cpp](https://github.com/dfdx047/Fractal/blob/fe6cb383d46a7bbe2beed58a37e82dd4d78c863c/src/Cafe/OS/libs/nsyshid/Skylander.cpp) and Skylander.h. Preserve original Cemu/SSimco/DFD credits; upstream NOTICE and LICENSE.txt are the reference. This module does not incorporate Fractal's GPL frame generation/HUD, full emulator or Android UI.

## Implemented in isolation
- 481 exact source ID+variant entries (not 481 distinct characters). Includes named traps, vehicles, trophies, Swap Force top/bottom and some Imaginators entries. The catalog is not a verified complete franchise database or per-game compatibility matrix.
- 1024-byte figure image, 64 x 16-byte blocks. Identity is little endian ID at 0x10, variant at 0x1c, serial at 0.
- 16 logical portal slots, attach/remove transitions 3→1 and 2→0, serial retention, duplicate prevention.
- 64-byte responses, commands A/C/J/L/M/Q/R/S/V/W, bounded response queue, validated packet lengths/block indices, serialized state with mutex. Query/write data stays in memory, explicit snapshot for future persistence. No real figure dumps bundled or generated.
- Wii U USB descriptor reference, VID 1430 PID 0150.

## Not implemented yet
The guest ABI is not wired. Fractal uses PPCInterpreter_t, OS callback scheduling and its own guest memory mapping. Skylands must adapt all nine nsyshid imports: HIDAddClient, HIDDelClient, HIDGetDescriptor, HIDSetIdle, HIDSetProtocol, HIDSetReport, HIDRead, HIDWrite, HIDDecodeError. No success stubs or Zelda hook reuse. Need attach callbacks and asynchronous completion on the guest scheduler, descriptor semantics and transfer timing validation. Fractal reads at 10ms and treats HIDWrite as 8kHz mono portal audio; audio not implemented here. Persistent .sky files, Android library, backups, trap socket UI, physical portal support and gameplay remain pending. Imported figures are user-supplied; no automatic unlock or game assets shipped.
 
Fractal's catalog only provides ID/variant/name. It does not establish each figure's element, upgrade fields, captured villain format, compatibility by game or complete progression data. These must be verified separately; do not infer them from names.

## Host test
```sh
c++ -std=c++17 -pthread -Wall -Wextra runtime/skylands/portal/portal.cpp runtime/skylands/portal/catalog.cpp runtime/skylands/portal/test_portal.cpp -o /tmp/skylands-portal-test
/tmp/skylands-portal-test
```
This is a host protocol test, not a playable Android build.
