// SPDX-License-Identifier: MIT
#pragma once
#include <cstdint>
#include <cstring>

namespace skylands {
// Xbox 360 40-byte KAPC layout, cross-checked with the pinned ReXGlue
// xthread.h and XDroid's GuestThread::DeliverApcs (queued byte at +3).
// The guest type bytes match ReXGlue's uint16_t type=18 on little-endian hosts.
struct ApcRecord {
    static constexpr uint32_t size=40;
    static constexpr uint8_t type=18;
    static uint32_t read(const uint8_t* p,unsigned off) noexcept {
        return uint32_t(p[off])<<24|uint32_t(p[off+1])<<16|
               uint32_t(p[off+2])<<8|p[off+3];
    }
    static void write(uint8_t* p,unsigned off,uint32_t value) noexcept {
        for(unsigned i=0;i<4;++i) p[off+i]=uint8_t(value>>(24-i*8));
    }
    static bool valid(const uint8_t* p) noexcept {
        return p[0]==type && p[1]==0 && p[2]<=1;
    }
    static bool queued(const uint8_t* p) noexcept {return p[3]!=0;}
    static void set_queued(uint8_t* p,bool yes) noexcept {p[3]=yes?1:0;}
    static void initialize(uint8_t* p,uint32_t thread,uint32_t kernel,
                           uint32_t rundown,uint32_t normal,uint32_t mode,
                           uint32_t context) noexcept {
        std::memset(p,0,size);
        p[0]=type;
        p[2]=normal?uint8_t(mode):0;
        write(p,4,thread);write(p,16,kernel);write(p,20,rundown);
        write(p,24,normal);write(p,28,normal?context:0);
    }
    static void arguments(uint8_t* p,uint32_t a,uint32_t b) noexcept {
        write(p,32,a);write(p,36,b);
    }
};
}
