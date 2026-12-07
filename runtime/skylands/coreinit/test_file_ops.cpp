// SPDX-License-Identifier: MPL-2.0
#include "file_ops.h"
#include <cassert>
#include <cstring>
int main() {
    using namespace skylands::fs;
    FILE* f = tmpfile();
    assert(f);
    uint32_t n = 0, pos = 0, done = 0;
    assert(transfer_size(2, 3, n) && n == 6);
    assert(!transfer_size(UINT32_MAX, 2, n));
    assert(!transfer_size(1, UINT32_MAX, n));
    assert(write_at(f, "abcdef", 0, 2, 6) == 3);
    assert(position(f, pos) && pos == 6);
    assert(write_at(f, "XY", 2, 1, 2) == 2);
    assert(position(f, pos) && pos == 4);
    char data[8] = {};
    assert(read_at(f, data, 1, 2, 6, done) == 2 && done == 5);
    assert(!memcmp(data, "bXYef", 5));
    assert(position(f, pos) && pos == 6);
    assert(fseeko(f, 4, SEEK_SET) == 0 && truncate_here(f));
    assert(read_at(f, data, 0, 1, 8, done) == 4 && done == 4);
    assert(!memcmp(data, "abXY", 4));
    assert(read_at(f, data, 4, 1, 1, done) == 0 && done == 0);
    assert(read_at(f, data, 1, 0, 0, done) == 0);
    assert(position(f, pos) && pos == 1);
    fclose(f);
    puts("Skylands file operations: all checks passed");
}
