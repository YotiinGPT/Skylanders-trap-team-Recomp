// SPDX-License-Identifier: MIT
#pragma once
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstring>
#include <deque>
#include <span>
#include <vector>

namespace skylands {
constexpr uint32_t kNotFound=1168, kInvalid=87, kEmpty=4306, kNoMemory=8;
class LaunchData {
    std::vector<uint8_t> bytes_;
public:
    static constexpr size_t kLimit=64*1024;
    uint32_t set(std::span<const uint8_t> data) {
        if(data.size()>kLimit) return kInvalid;
        try { std::vector<uint8_t> copy(data.begin(),data.end()); bytes_.swap(copy); }
        catch(const std::bad_alloc&) {return kNoMemory;}
        return 0;
    }
    uint32_t size(uint32_t& n) const {
        n=uint32_t(bytes_.size());
        return n?0:kNotFound;
    }
    uint32_t get(std::span<uint8_t> out) const {
        if(bytes_.empty()) return kNotFound;
        if(!out.empty()) std::memcpy(out.data(),bytes_.data(),std::min(out.size(),bytes_.size()));
        return 0;
    }
};
struct KeyEvent {uint16_t key,flags;};
// Only digital gamepad transitions and trigger thresholds. Stick navigation,
// autorepeat and fast taps between polls require a future SDL event queue.
class PadKeys {
    struct Key {uint16_t mask,key;};
    static constexpr std::array<Key,16> keys_={{
        {0x1000,0x5800},{0x2000,0x5801},{0x4000,0x5802},{0x8000,0x5803},
        {0x0200,0x5804},{0x0100,0x5805},{0x0800,0x5806},{0x0400,0x5807},
        {1,0x5810},{2,0x5811},{4,0x5812},{8,0x5813},
        {0x10,0x5814},{0x20,0x5815},{0x40,0x5816},{0x80,0x5817}
    }};
    uint16_t prior_=0, held_=0;
    std::deque<KeyEvent> events_;
public:
    void reset() {prior_=held_=0;events_.clear();}
    void poll(uint16_t buttons,uint8_t lt,uint8_t rt,bool hidden) {
        // Guide is not a standard key event; reuse its masked bit internally for RT.
        uint16_t now=(buttons&0xF3FF)|(lt>30?0x0800:0)|(rt>30?0x0400:0);
        if(hidden) {held_=now;now=0;events_.clear();}
        else {held_&=now;now&=~held_;}
        const uint16_t changes=prior_^now;
        for(auto k:keys_) if(changes&k.mask) {
            // Bound queue memory. On overflow, discard oldest event (diagnostic).
            if(events_.size()>=128) events_.pop_front();
            events_.push_back({k.key,uint16_t(now&k.mask?1:2)});
        }
        prior_=now;
    }
    bool pop(KeyEvent& out) {
        if(events_.empty()) return false;
        out=events_.front();events_.pop_front();return true;
    }
};
}
