// SPDX-License-Identifier: MIT
#pragma once
#include <cstdint>

namespace skylands::xam_abi {
constexpr uint64_t kGuestLimit = 0x100000000ull;
constexpr uint32_t kFirstMappedGuestAddress = 0x10000u;
constexpr uint32_t kLegacyPortalDevice = 5u;

struct GetRawArgs {
    uint32_t device;
    uint32_t buffer;
    uint32_t capacity;
    uint32_t state;
};

struct SetRawArgs {
    uint32_t device;
    uint32_t buffer;
    uint32_t size;
};

// Register layouts from the pinned non-controller XAM ABI. Keep these decoders
// separate from pointer translation so the PPC register contract can be tested
// on the host without constructing XDroid360's 4 GiB guest address space.
constexpr GetRawArgs get_raw(uint32_t r3, uint32_t r4, uint32_t r5) noexcept {
    return {kLegacyPortalDevice, r5, r4, r3};
}
constexpr GetRawArgs get_raw_ex(uint32_t r3, uint32_t r4, uint32_t r5,
                                uint32_t r6) noexcept {
    return {r3, r4, r5, r6};
}
constexpr SetRawArgs set_raw(uint32_t r3, uint32_t r4) noexcept {
    return {kLegacyPortalDevice, r4, r3};
}
constexpr SetRawArgs set_raw_ex(uint32_t r3, uint32_t r4, uint32_t r5) noexcept {
    return {r3, r4, r5};
}

constexpr bool valid_guest_range(uint32_t address, uint32_t bytes) noexcept {
    return bytes != 0 && address >= kFirstMappedGuestAddress &&
           uint64_t(address) + bytes <= kGuestLimit;
}
constexpr bool overlaps(uint32_t a, uint32_t a_size,
                        uint32_t b, uint32_t b_size) noexcept {
    return uint64_t(a) < uint64_t(b) + b_size &&
           uint64_t(b) < uint64_t(a) + a_size;
}
inline uint32_t read_be32(const uint8_t* p) noexcept {
    return (uint32_t(p[0]) << 24) | (uint32_t(p[1]) << 16) |
           (uint32_t(p[2]) << 8) | uint32_t(p[3]);
}
} // namespace skylands::xam_abi
