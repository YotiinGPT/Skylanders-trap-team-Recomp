# XAM runtime compile integration

The integration workflow builds the pinned XDroid360 runtime and links the pinned SoftwarePortal/XamBridge objects into its runtime archive. The portal-core CI independently runs five host tests and cross-compiles the same figure-store implementation for arm64-v8a; the donor-runtime integration job still has to verify the combined archive. The four non-controller imports are compiled as real PPC entry points; the host-side ABI test checks the register decoders used by those entry points, guest-range overflow/overlap rules and BE32 capacity reads. The separate portal-core workflow covers packet framing, original SoftwarePortal/XamBridge tests, figure-file helpers and the ARM64 archive/link-check ELF. The portal target uses C++23 because the pinned figure-file writer uses exclusive temporary-file creation before atomic rename.

Register contract:
- GetRaw: r3=state pointer, r4=BE32 buffer capacity pointer, r5=buffer pointer; legacy device 5.
- GetRawEx: r3=device, r4=buffer pointer, r5=BE32 buffer capacity pointer, r6=state pointer.
- SetRaw: r3=buffer byte count, r4=buffer pointer; legacy device 5.
- SetRawEx: r3=device, r4=buffer pointer, r5=buffer byte count.

The bridge uses XDroid360's contiguous host mapping with a null guard and checks bounds/overlap, not complete guest logical memory permissions. It assumes GuestMemory::Init completed and the guest uses the confirmed synchronous polling ABI. Existing figure dumps are loaded lazily from SharedBase(VfsUserRoot().parent_path())/Figures, matching the pinned portal's shared-data layout; the first game write is backed up and saved atomically. New virtual-figure selection/UI and SAF import remain pending. This does not prove Trap Team invokes these imports: the prior private generated-object inventory found no direct XamInputNonController* undefined imports, so the title's actual portal path and dynamic import resolution still require evidence from the owner's private XEX.

GuestMemory::Init in the pinned donor currently rejects host page sizes above 4 KiB because of its 0xE0000000 alias offset; 16 KiB ELF alignment does not prove 16 KiB host-page runtime support. Do not run repeated stress tests on the POCO F7. The target remains 720p, 16:9, 30 FPS, with expanded widescreen and frame generation disabled.

No generated game code, XEX, proprietary assets or private signing material is part of this public build. Do not package a donor DAO binary as Trap Team.
