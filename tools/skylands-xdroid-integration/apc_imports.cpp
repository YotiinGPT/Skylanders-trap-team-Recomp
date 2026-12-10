// SPDX-License-Identifier: MIT
// Diagnostic APC bridge: reuse XDroid360's dispatcher and guest callback queue.
// Delivery remains at donor alertable waits; full kernel-mode preemption,
// IRQL, guest list traversal and rundown callbacks are not implemented.
#include "stdafx.h"
#include "kernel/function.h"
#include "kernel/thread.h"
#include "apc_record.h"

namespace {
using skylands::ApcRecord;
using namespace dao::kernel;
bool range(uint8_t* base,uint32_t addr) {
    return base && base==g_memory.base && addr>=0x10000u &&
        uint64_t(addr)+ApcRecord::size<=0x100000000ull;
}
bool routine(uint32_t addr) {return !addr||g_memory.FindFunction(addr)!=nullptr;}
}

PPC_FUNC(__imp__KeInitializeApc) {
    const uint32_t addr=ctx.r3.u32,mode=ctx.r8.u32;
    if(!range(base,addr)||mode>1) return;
    auto lock=dao::kernel::LockDispatcher();
    ApcRecord::initialize(base+addr,ctx.r4.u32,ctx.r5.u32,ctx.r6.u32,ctx.r7.u32,mode,ctx.r9.u32);
}

PPC_FUNC(__imp__KeInsertQueueApc) {
    using namespace dao::kernel;
    const uint32_t addr=ctx.r3.u32,arg1=ctx.r4.u32,arg2=ctx.r5.u32;
    ctx.r3.u64=0;
    if(!range(base,addr)) return;
    auto* p=base+addr;
    uint32_t target=0;
    {
        auto lock=LockDispatcher();
        if(!ApcRecord::valid(p)||ApcRecord::queued(p))return;
        target=ApcRecord::read(p,4);
    }
    auto thread=ThreadFromKThread(target);
    if(!thread)return;
    auto lock=LockDispatcher();
    if(thread->terminated||!ApcRecord::valid(p)||ApcRecord::queued(p)||
       ApcRecord::read(p,4)!=target||thread->apcQueue.size()>=4096)return;
    const uint32_t kernel=ApcRecord::read(p,16),normal=ApcRecord::read(p,24);
    if((!kernel&&!normal)||!routine(kernel)||!routine(normal))return;
    const Apc apc{kernel,normal,ApcRecord::read(p,28),arg1,arg2,addr};
    try {
        if(!normal) {
            auto pos=std::find_if(thread->apcQueue.begin(),thread->apcQueue.end(),
                [](const Apc& a){return a.normalRoutine!=0;});
            thread->apcQueue.insert(pos,apc);
        } else thread->apcQueue.push_back(apc);
    } catch(const std::bad_alloc&) {return;}
    ApcRecord::arguments(p,arg1,arg2);
    ApcRecord::set_queued(p,true);
    NotifyDispatcher(*thread);
    ctx.r3.u64=1;
}

PPC_FUNC(__imp__KeRemoveQueueApc) {
    using namespace dao::kernel;
    const uint32_t addr=ctx.r3.u32;
    ctx.r3.u64=0;
    if(!range(base,addr))return;
    auto* p=base+addr;
    uint32_t target;
    {
        auto lock=LockDispatcher();
        if(!ApcRecord::valid(p)||!ApcRecord::queued(p))return;
        target=ApcRecord::read(p,4);
    }
    auto thread=ThreadFromKThread(target);
    if(!thread)return;
    auto lock=LockDispatcher();
    if(!ApcRecord::valid(p)||!ApcRecord::queued(p)||ApcRecord::read(p,4)!=target)return;
    auto i=std::find_if(thread->apcQueue.begin(),thread->apcQueue.end(),
        [addr](const Apc& a){return a.guestApc==addr;});
    if(i==thread->apcQueue.end())return;
    thread->apcQueue.erase(i);
    ApcRecord::set_queued(p,false);
    ctx.r3.u64=1;
}
