// SPDX-License-Identifier: MIT
#include "xam_noncontroller_abi.h"
#include <array>
#include <cstdlib>
#include <iostream>

using namespace skylands::xam_abi;
static void check(bool value, const char* message) {
    if (!value) {
        std::cerr << message << '\n';
        std::exit(1);
    }
}

int main() {
    constexpr auto get = get_raw(0x11111111u, 0x22222222u, 0x33333333u);
    static_assert(get.device == 5u && get.buffer == 0x33333333u &&
                  get.capacity == 0x22222222u && get.state == 0x11111111u);
    constexpr auto get_ex = get_raw_ex(6u, 0x44444444u, 32u, 0x55555555u);
    static_assert(get_ex.device == 6u && get_ex.buffer == 0x44444444u &&
                  get_ex.capacity == 32u && get_ex.state == 0x55555555u);

    constexpr auto set = set_raw(64u, 0x66666666u);
    static_assert(set.device == 5u && set.buffer == 0x66666666u && set.size == 64u);
    constexpr auto set_ex = set_raw_ex(6u, 0x77777777u, 48u);
    static_assert(set_ex.device == 6u && set_ex.buffer == 0x77777777u &&
                  set_ex.size == 48u);

    check(valid_guest_range(0x10000u, 1u), "first mapped byte");
    check(valid_guest_range(0xFFFFFFF0u, 16u), "last guest byte");
    check(!valid_guest_range(0xFFFFu, 1u), "null guard");
    check(!valid_guest_range(0x10000u, 0u), "zero length");
    check(!valid_guest_range(0xFFFFFFF0u, 17u), "4 GiB overflow");
    check(overlaps(0x10000u, 4u, 0x10002u, 4u), "overlap detected");
    check(!overlaps(0x10000u, 4u, 0x10004u, 4u), "adjacent ranges allowed");

    constexpr std::array<uint8_t, 4> little_capacity{0, 0, 0, 32};
    constexpr std::array<uint8_t, 4> mixed{0x12, 0x34, 0x56, 0x78};
    check(read_be32(little_capacity.data()) == 32u, "BE32 capacity");
    check(read_be32(mixed.data()) == 0x12345678u, "BE32 word");
    std::cout << "PASS XAM NonController PPC register maps, guest ranges and BE32\n";
}
