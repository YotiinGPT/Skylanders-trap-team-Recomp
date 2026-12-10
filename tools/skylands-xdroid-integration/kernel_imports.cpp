// SPDX-License-Identifier: MIT
// Title-independent missing Xbox kernel imports for the pinned XDroid360 ABI.
// Pool layout follows the already working ReXGlue title runtime's observed ABI.
// Use XDroid360's existing allocator and TinySHA1; no fake success stubs.
#include "stdafx.h"
#include "kernel/function.h"
#include <TinySHA1.hpp>
#include "kernel/objects.h"
#include "ansi_compare.h"

namespace skylands {
namespace {
std::mutex pool_mutex;
std::unordered_map<uint32_t,uint32_t> pool_blocks;

uint32_t pool_alloc(uint32_t size,uint32_t tag) {
    if (!dao::kernel::g_memory.base || size > UINT32_MAX-4096u) return 0;
    const bool small=size<=0xFD8;
    const uint32_t bytes=small ? size+8u : size;
    const uint32_t raw=dao::kernel::KernelAlloc(bytes,small?64u:4096u);
    if (!raw) return 0;
    const uint32_t guest=raw+(small?8u:0u);
    if(small) {
        auto* h=dao::kernel::g_memory.Translate<uint8_t>(raw);
        h[2]=170;
        for(unsigned i=0;i<4;++i) h[4+i]=uint8_t(tag>>(24-8*i));
    }
    try {
        std::lock_guard lock(pool_mutex);
        if(pool_blocks.emplace(guest,raw).second) return guest;
    } catch(const std::bad_alloc&) {
        // Guest allocation failed at host bookkeeping; release it.
    }
    dao::kernel::KernelFree(raw);
    return 0;
}
void pool_free(uint32_t guest) {
    uint32_t raw=0;
    {
        std::lock_guard lock(pool_mutex);
        auto i=pool_blocks.find(guest);
        if(i==pool_blocks.end()) return;
        raw=i->second;
        pool_blocks.erase(i);
    }
    dao::kernel::KernelFree(raw);
}
bool mapped(uint8_t* base,uint32_t addr,uint32_t size) {
    return base && base==dao::kernel::g_memory.base &&
           addr>=0x10000u && uint64_t(addr)+size<=0x100000000ull;
}
void sha(uint8_t* base,uint32_t a,uint32_t an,uint32_t b,uint32_t bn,
         uint32_t c,uint32_t cn,uint32_t dst,uint32_t dn) {
    if ((an && !mapped(base,a,an)) || (bn && !mapped(base,b,bn)) ||
        (cn && !mapped(base,c,cn)) || (dn && !mapped(base,dst,std::min(dn,20u)))) return;
    sha1::SHA1 hash;
    if(an) hash.processBytes(base+a,an);
    if(bn) hash.processBytes(base+b,bn);
    if(cn) hash.processBytes(base+c,cn);
    sha1::SHA1::digest8_t digest;
    hash.finalize(digest);
    if(dn) std::memcpy(base+dst,digest,std::min(dn,20u));
}
} // namespace
} // namespace skylands

PPC_FUNC(__imp__ExAllocatePoolTypeWithTag) {
    ctx.r3.u64=skylands::pool_alloc(ctx.r3.u32,ctx.r4.u32);
}
PPC_FUNC(__imp__ExAllocatePoolWithTag) {
    ctx.r3.u64=skylands::pool_alloc(ctx.r3.u32,ctx.r4.u32);
}
PPC_FUNC(__imp__ExFreePool) {
    skylands::pool_free(ctx.r3.u32);
}
PPC_FUNC(__imp__XeCryptSha) {
    skylands::sha(base,ctx.r3.u32,ctx.r4.u32,ctx.r5.u32,ctx.r6.u32,
        ctx.r7.u32,ctx.r8.u32,ctx.r9.u32,ctx.r10.u32);
}

// Same register ordering as the donor's NtSetEvent; delegate the pulse to its
// existing Event::Pulse implementation (which is explicitly approximate).
PPC_FUNC(__imp__NtPulseEvent) {
    using namespace dao::kernel;
    const uint32_t addr=ctx.r4.u32;
    if(addr && !skylands::mapped(base,addr,4)) {ctx.r3.u64=X_STATUS_INVALID_PARAMETER;return;}
    auto e=LookupHandle<Event>(ctx.r3.u32,ObjectType::Event);
    if(!e) {ctx.r3.u64=X_STATUS_INVALID_HANDLE;return;}
    const uint32_t previous=uint32_t(e->Pulse());
    if(addr) {
        for(unsigned i=0;i<4;++i) base[addr+i]=uint8_t(previous>>(24-8*i));
    }
    ctx.r3.u64=X_STATUS_SUCCESS;
}

// Bounded guest ANSI string comparison. ReXGlue's RtlCompareStringN uses
// prefix comparison and a 0xffff sentinel for NUL-terminated strings.
// Deliberately cap sentinel scanning at 65535 bytes; do not walk arbitrary
// unmapped guest memory. ASCII case folding, not full Xbox code page support.
PPC_FUNC(__imp__RtlCompareStringN) {
    const uint32_t a=ctx.r3.u32,b=ctx.r5.u32;
    uint32_t an=ctx.r4.u32,bn=ctx.r6.u32;
    const bool fold=ctx.r7.u32!=0;
    auto read=[base](uint32_t addr,uint32_t n)->std::optional<std::span<const uint8_t>> {
        if(!n) return std::span<const uint8_t>{};
        if(!skylands::mapped(base,addr,1)) return std::nullopt;
        if(n==0xffffu) {
            const size_t cap=size_t(std::min<uint64_t>(n,0x100000000ull-addr));
            const auto* start=base+addr;
            const auto* end=static_cast<const uint8_t*>(std::memchr(start,0,cap));
            if(!end) return std::nullopt;
            n=uint32_t(end-start);
        } else if(!skylands::mapped(base,addr,n)) return std::nullopt;
        return std::span<const uint8_t>{base+addr,n};
    };
    auto av=read(a,an),bv=read(b,bn);
    if(!av || !bv) {
        // The native comparison has no error status; use a non-equal result
        // for invalid spans rather than reading out of range.
        ctx.r3.s64=-1;
        return;
    }
    ctx.r3.s64=skylands::CompareAnsiPrefix(*av,*bv,fold);
}
