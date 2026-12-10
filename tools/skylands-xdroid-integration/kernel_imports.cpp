// SPDX-License-Identifier: MIT
// Title-independent missing Xbox kernel imports for the pinned XDroid360 ABI.
// Pool layout follows the already working ReXGlue title runtime's observed ABI.
// Use XDroid360's existing allocator and TinySHA1; no fake success stubs.
#include "stdafx.h"
#include "kernel/function.h"
#include <TinySHA1.hpp>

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
