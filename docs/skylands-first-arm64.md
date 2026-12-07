# Skylands Native v0.0.3 — first AArch64 objects

Local test on the user's exact Trap Team USA update v16 RPX. The isolated integer-leaf probe translated 2,877 symbol ranges, including 1,614 plain returns and 1,263 nontrivial ranges. Clang 17 produced a 130,600-byte relocatable ELF64 object (EM_AARCH64, target aarch64-linux-android30). The same generated C was compiled for the host, and the actual game portal access-control block classifier passed 4,352 test inputs. These are not 2,877 proven gameplay functions; only the classifier was executed and checked. Neither ARM64 execution nor linking against the full runtime has been verified.

The probe refuses other hashes, functions containing relocations, branches other than the final return, memory operations, record-form instructions and unsupported instructions. It covers a small integer subset only; no guest scheduler, condition register updates, memory, floating-point state, imports or runtime linkage. All game-derived C and object files are temporary local files, never committed or published.

Reproduce with your own dump:
```
python tools/skylands/leaf_compile.py path/to/update.zip --output leaf-report.json
```

The upstream Python translation path now optionally seeds valid STT_FUNC symbols alongside its original discovery heuristic and compares the two sets. The Trap Team probe opts in, with Zelda hooks disabled. Default Zelda behavior is unchanged. The full upstream translator still needs a real-dump run and validation of symbol boundaries, relocation handling and unsupported instructions. The LLVM runtime's Zelda version guard has not been removed.

See tools/skylands/leaf-local-report.json for the measured aggregate result. No game binaries or generated code in the repository. CI uses a synthetic fixture only.
