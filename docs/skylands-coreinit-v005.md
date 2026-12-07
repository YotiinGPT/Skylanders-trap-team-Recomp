# Skylands v0.0.5 — coreinit atomic64 first integration

Four actual Trap Team imports now have HLE implementations in the inherited coreinit memory module:
OSAddAtomic64, OSAndAtomic64, OSOrAtomic64, OSCompareAndSwapAtomic64.

Reference behavior:
- Fractal/Cemu [coreinit_Atomic.cpp](https://github.com/dfdx047/Fractal/blob/fe6cb383d46a7bbe2beed58a37e82dd4d78c863c/src/Cafe/OS/libs/coreinit/coreinit_Atomic.cpp): old-value return, unsigned wraparound, big-endian guest values, unaligned ARM64 fallback.
- Smash4PC [coreinit_misc.cpp](https://github.com/josiahg2502-glitch/Smash4PC/blob/f145e7fc14d0be2caf712cc4080f9deb3e7ab6aa/runtime/src/os/coreinit_misc.cpp): big-endian atomic compare/exchange pattern.
Independent implementation with MPL-2.0 header; no external code or game data copied.

Aligned accesses use sequentially consistent hardware atomics; misaligned accesses share a mutex and memcpy. Assumes little-endian host. Does not synchronize overlapping distinct atomic objects or plain guest memory accesses. The HLE wrapper uses EABI aligned register pairs r5:r6 and r7:r8 and checks mapped region limits, not per-page permissions. Runtime ABI, guest scheduling interactions and actual game startup remain unverified. Host tests cover big endian encoding, old-value return, CAS failure/success, wraparound and 40,000 increments on each alignment (80,000 total). Test success does not prove Android runtime build or gameplay.

Remaining synchronization APIs must be integrated with the existing scheduler, rather than pasted from a runtime with different thread layouts. Full LLVM compilation and guest entry point execution remain separate blockers.
