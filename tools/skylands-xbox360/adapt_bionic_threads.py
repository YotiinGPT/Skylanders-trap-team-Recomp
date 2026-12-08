#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Adapt the pinned SDK's existing condition waits to Bionic, without replacing MultiWaiter."""
import pathlib
import sys

path = pathlib.Path(sys.argv[1]) / "src/core/threading_posix.cpp"
source = path.read_text(encoding="utf-8")
start = source.index("class PosixConditionBase {")
end = source.index("// There really is no native POSIX handle", start)
body = source[start:end]
guard = "#if REX_PLATFORM_LINUX\n"
assert body.count(guard) == 4, "Expected four Linux robust-mutex branches"
assert body.count("pthread_mutex_consistent(native_mutex);") == 3
assert body.count("pthread_mutexattr_setrobust(") == 1
assert "MultiWaiter waiter;" in body and "NotifyWaiters()" in body and "LockMutex()" in body
# Bionic lacks robust mutexes. Use the existing portable std::mutex paths
# for construction, Wait, WaitMultiple and LockMutex; keep desktop recovery.
body = body.replace(guard, "#if REX_PLATFORM_LINUX && !REX_PLATFORM_ANDROID\n")
path.write_text(source[:start] + body + source[end:], encoding="utf-8")
print("Adapted four robust-mutex guards; pinned SDK MultiWaiter retained.")
