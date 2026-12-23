# XDroid360 portal boundary (integration stage)

User authorizes removal of expanded widescreen if necessary. Initial target: original 16:9, 1280x720 internal target, 30 FPS, no expanded FOV, no forced ultrawide, no frame generation. Preserve donor defaults and display aspect; actual Trap Team render dimensions remain to be verified. Do not apply old ultrawide hook.

Build unmodified upstream SoftwarePortal, XamBridge, G726, Xbox frame and audio protocol core, plus a typed span boundary based on the pinned portal SDK: devices 5/6, maximum read 32 bytes, maximum write 64 bytes, BE32 length and full-word state. The XAM ABI adapter validates mapped guest ranges and rejects overlapping output/input buffers before constructing spans.

Existing figure dumps are loaded lazily from the shared data folder derived with the pinned portal SharedBase helper from the install root (VfsUserRoot().parent_path()), under Figures/, on the first valid non-controller XAM call. Up to 16 regular 1024-byte \`.dump\`, \`.sky\`, \`.bin\` or \`.dmp\` files are loaded in stable path order. Game writes are backed up before the first overwrite under \`Backups/Figures/\` and saved by the pinned portal's atomic file writer. Malformed files and symlinks are ignored and left untouched. This does not yet provide a figure-selection UI or SAF import flow for new virtual figures; a missing source path is not silently invented.

Host tests cover the original SoftwarePortal/XamBridge behavior, figure-file helpers, PPC framing/endian/buffer limits, and first-write backup plus subsequent atomic saves. Cross-compile the ARM64 static archive and 16KiB-aligned link-check ELF with XDroid360's exact NDK r27d. A successful build is not proof of game integration. The link-check ELF is not \`libgame.so\`. Actual title imports, dynamic import resolution, figure-selection UI, save lifecycle, launcher/JNI and shader hooks remain pending. Portal speaker output is still not attached at this stage.

Preserve original saves and figure files; no device tests are requested. Existing figure data is never deleted by this adapter. No old runtime or game assets are included.
