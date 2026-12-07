// SPDX-License-Identifier: MPL-2.0
// Protocol and catalog adapted from Cemu via Fractal, commit fe6cb383d46a7bbe2beed58a37e82dd4d78c863c.
// See docs/skylands-portal.md for origin and scope. Original project notices retained.
#pragma once
#include <array>
#include <cstdint>
#include <cstddef>
#include <deque>
#include <mutex>
#include <optional>

namespace skylands {
constexpr size_t kSlots=16, kBlockSize=16, kFigureSize=1024, kPacketSize=64;
constexpr uint16_t kVendor=0x1430, kProduct=0x0150;
using Figure=std::array<uint8_t,kFigureSize>;
using Packet=std::array<uint8_t,kPacketSize>;
struct Identity { uint16_t id,variant; uint32_t serial; };
Identity identify(const Figure& f);
struct CatalogEntry { uint16_t id,variant; const char* name; };
const CatalogEntry* catalog(size_t& count);
const char* figureName(uint16_t id,uint16_t variant);
class Portal {
    struct Slot { Figure figure{}; uint32_t serial=0; bool occupied=false,used=false;
        uint8_t status=0; std::deque<uint8_t> pending; };
    std::array<Slot,kSlots> slots_{};
    std::deque<Packet> replies_;
    std::mutex mutex_;
    bool active_=true;
    uint8_t counter_=0;
    std::array<std::array<uint8_t,3>,3> leds_{};
public:
    // Import a user's 1024-byte figure dump; caller owns original storage.
    std::optional<size_t> attach(const Figure& f);
    // Returns a complete snapshot including the guest's writes.
    std::optional<Figure> snapshot(size_t slot);
    bool detach(size_t slot);
    // Submit a HID control report. False for invalid/truncated/full queue.
    bool report(const uint8_t* bytes,size_t length);
    Packet read();
    // Guest-facing configuration descriptor, as Wii U HID expects it.
    static std::array<uint8_t,41> descriptor();
};
}
