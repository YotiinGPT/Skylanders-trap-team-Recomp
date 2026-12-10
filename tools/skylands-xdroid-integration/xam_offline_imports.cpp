// SPDX-License-Identifier: MIT
// Offline launch-data and input adapter for the pinned XDroid360.
// Use actual stored data / merged physical + touchscreen pad state.
#include "stdafx.h"
#include "kernel/function.h"
#include "input/input.h"
#include "ui/keyboard.h"
#include "xam_offline_state.h"

namespace {
std::mutex launch_mutex,keys_mutex;
skylands::LaunchData launch;
skylands::PadKeys keys;
bool mapped(uint8_t* base,uint32_t addr,uint32_t n) {
    return base && base==dao::kernel::g_memory.base && addr>=0x10000u &&
        uint64_t(addr)+n<=0x100000000ull;
}
void put32(uint8_t* p,uint32_t n) {
    for(unsigned i=0;i<4;++i)p[i]=uint8_t(n>>(24-8*i));
}
uint32_t get32(const uint8_t* p) {
    return uint32_t(p[0])<<24|uint32_t(p[1])<<16|uint32_t(p[2])<<8|p[3];
}
uint32_t read_key(uint8_t* base,uint32_t user,uint32_t flags,uint32_t dst) {
    if(!mapped(base,dst,8))return 87;
    if((flags&0xff)&&!(flags&1))return 1167;
    if(user!=0 && (user&0xff)!=0xff)return 1167;
    std::lock_guard lock(keys_mutex);
    dao::input::PadState state;
    if(!dao::input::GetState(0,state)) {keys.reset();return 1167;}
    keys.poll(state.buttons,state.leftTrigger,state.rightTrigger,dao::ui::KeyboardHoldsInput());
    skylands::KeyEvent e{};
    if(!keys.pop(e)) {std::memset(base+dst,0,8);return skylands::kEmpty;}
    auto* p=base+dst;
    p[0]=uint8_t(e.key>>8);p[1]=uint8_t(e.key);
    p[2]=p[3]=0;
    p[4]=uint8_t(e.flags>>8);p[5]=uint8_t(e.flags);
    p[6]=p[7]=0; // user 0, no HID scan code
    return 0;
}
}
PPC_FUNC(__imp__XamLoaderSetLaunchData) {
    const uint32_t addr=ctx.r3.u32,n=ctx.r4.u32;
    if(n>skylands::LaunchData::kLimit || (n&&!mapped(base,addr,n))) {ctx.r3.u64=87;return;}
    std::lock_guard lock(launch_mutex);
    ctx.r3.u64=launch.set(n?std::span<const uint8_t>{base+addr,n}:std::span<const uint8_t>{});
}
PPC_FUNC(__imp__XamLoaderGetLaunchDataSize) {
    const uint32_t addr=ctx.r3.u32;
    if(!mapped(base,addr,4)){ctx.r3.u64=87;return;}
    std::lock_guard lock(launch_mutex);
    uint32_t n=0;const auto result=launch.size(n);put32(base+addr,n);ctx.r3.u64=result;
}
PPC_FUNC(__imp__XamLoaderGetLaunchData) {
    const uint32_t addr=ctx.r3.u32,n=ctx.r4.u32;
    if(n&&!mapped(base,addr,n)){ctx.r3.u64=87;return;}
    std::lock_guard lock(launch_mutex);
    ctx.r3.u64=launch.get(n?std::span<uint8_t>{base+addr,n}:std::span<uint8_t>{});
}
PPC_FUNC(__imp__XamInputGetKeystroke) {
    ctx.r3.u64=read_key(base,ctx.r3.u32,ctx.r4.u32,ctx.r5.u32);
}
PPC_FUNC(__imp__XamInputGetKeystrokeEx) {
    const uint32_t addr=ctx.r3.u32, dst=ctx.r5.u32;
    if(!mapped(base,addr,4)||!mapped(base,dst,8)||
       (uint64_t(addr)<uint64_t(dst)+8&&uint64_t(dst)<uint64_t(addr)+4)){ctx.r3.u64=87;return;}
    const auto r=read_key(base,get32(base+addr),ctx.r4.u32,dst);
    if(!r)put32(base+addr,0);
    ctx.r3.u64=r;
}
PPC_FUNC(__imp__XamUserGetDeviceContext) {
    const uint32_t user=ctx.r3.u32,addr=ctx.r5.u32;
    if(!mapped(base,addr,4)){ctx.r3.u64=0x80070057;return;}
    put32(base+addr,0);
    // Offline guest's only controller is the donor's virtual user 0.
    dao::input::PadState state;
    ctx.r3.u64=(user==0 || (user&0xff)==0xff) && dao::input::GetState(0,state) ? 0 : 0x8007048f;
}
