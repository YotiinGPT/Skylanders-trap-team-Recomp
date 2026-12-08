#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Use the pinned Xenos shared-memory locked path on Android."""
import pathlib
import sys

p = pathlib.Path(sys.argv[1]) / "src/graphics/shared_memory.cpp"
source = p.read_text(encoding="utf-8")
start = "  // Almost every draw asks for pages that are valid already (nothing to upload), and the global"
end = "  upload_ranges_.clear();\n  auto append_upload_range"
assert source.count(start) == 1 and source.count(end) == 1
a, b = source.index(start), source.index(end)
assert a < b
fast = source[a:b]
assert fast.count("std::atomic_ref<uint64_t>") == 1
assert "if (all_valid)" in fast
assert "auto global_lock = global_critical_region_.Acquire();" in source[b:]
assert "uint64_t block_valid = system_page_flags_valid_[i];" in source[b:]
assert "if (upload_ranges_.empty())" in source[b:]
# NDK r28 libc++ has no atomic_ref. Writers already use the global
# critical region. Reuse the existing locked scan rather than introducing
# mixed atomic/non-atomic accesses or an unlocked plain read on Android.
p.write_text(source[:a] + "#if !defined(__ANDROID__)\n" + fast +
             "#endif  // !defined(__ANDROID__)\n\n" + source[b:], encoding="utf-8")
print("Android uses the existing locked Xenos validity scan; desktop fast path preserved.")
