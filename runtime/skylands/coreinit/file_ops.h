// SPDX-License-Identifier: MPL-2.0
#pragma once
#include <cstdio>
#include <cstdint>
#include <unistd.h>
namespace skylands::fs {
inline bool transfer_size(uint32_t size, uint32_t count, uint32_t& bytes) {
    const uint64_t total = uint64_t(size) * count;
    if (total > UINT32_MAX || count > INT32_MAX) return false;
    bytes = uint32_t(total);
    return true;
}
inline bool position(FILE* f, uint32_t& pos) {
    const auto n = ftello(f);
    if (n < 0 || uint64_t(n) > UINT32_MAX) return false;
    pos = uint32_t(n);
    return true;
}
inline bool truncate_here(FILE* f) {
    const auto pos = ftello(f);
    return pos >= 0 && fflush(f) == 0 && ftruncate(fileno(f), pos) == 0;
}
// WithPos updates the stream cursor and then transfers whole or partial elements.
inline int32_t read_at(FILE* f, void* dst, uint32_t pos, uint32_t size,
                       uint32_t bytes, uint32_t& done) {
    done = 0;
    if (fseeko(f, pos, SEEK_SET) != 0) return -10;
    if (!size || !bytes) return 0;
    clearerr(f);
    done = uint32_t(fread(dst, 1, bytes, f));
    return ferror(f) ? -10 : int32_t(done / size);
}
inline int32_t write_at(FILE* f, const void* src, uint32_t pos,
                        uint32_t size, uint32_t bytes) {
    if (fseeko(f, pos, SEEK_SET) != 0) return -10;
    if (!size || !bytes) return 0;
    clearerr(f);
    const auto done = fwrite(src, 1, bytes, f);
    if (ferror(f) || fflush(f) != 0) return -10;
    return int32_t(done / size);
}
}
