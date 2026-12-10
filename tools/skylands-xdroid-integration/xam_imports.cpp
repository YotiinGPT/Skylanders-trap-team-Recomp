// SPDX-License-Identifier: MIT
// Compile-stage adapter for the pinned XDroid360/DAO import ABI.
// The protocol is delegated to the original SoftwarePortal and XamBridge.
#include "stdafx.h"
#include "kernel/function.h"
#include "portal_boundary.h"

namespace skylands {
namespace {
constexpr uint32_t kInvalidParameter=87;
constexpr uint64_t kGuestLimit=0x100000000ull;
PortalBoundary& portal() {
  static PortalBoundary instance;
  return instance;
}
// The pinned Android GuestMemory::Init maps the whole 4 GiB reservation
// read/write except the null 64 KiB. This validates the host mapping range,
// not guest allocation ownership or logical Xbox page permissions.
bool range(uint8_t* base, uint32_t address, uint32_t bytes) {
  return base && base==dao::kernel::g_memory.base && address>=0x10000u &&
         bytes && uint64_t(address)+bytes<=kGuestLimit;
}
bool overlap(uint32_t a,uint32_t an,uint32_t b,uint32_t bn) {
  return uint64_t(a)<uint64_t(b)+bn && uint64_t(b)<uint64_t(a)+an;
}
uint32_t get(uint8_t* base,uint32_t dev,uint32_t buf,uint32_t len,uint32_t state) {
  if ((dev!=5 && dev!=6) || !range(base,len,4) || !range(base,state,4)) return kInvalidParameter;
  const auto* l=base+len;
  const uint32_t n=(uint32_t(l[0])<<24)|(uint32_t(l[1])<<16)|(uint32_t(l[2])<<8)|l[3];
  if (!n || n>32 || !range(base,buf,n) || overlap(len,4,state,4) ||
      overlap(buf,n,len,4) || overlap(buf,n,state,4)) return kInvalidParameter;
  return portal().GetRaw(dev,{base+buf,n},{base+len,4},{base+state,4});
}
uint32_t set(uint8_t* base,uint32_t dev,uint32_t buf,uint32_t n) {
  if ((dev!=5 && dev!=6) || !n || n>64 || !range(base,buf,n)) return kInvalidParameter;
  return portal().SetRaw(dev,{base+buf,n});
}
} // namespace
} // namespace skylands

// Register order from pinned ReXGlue xam_noncontroller.cpp; use the donor's
// PPC_FUNC convention, as DAO_IMPORT_AS does. No per-poll logging.
PPC_FUNC(__imp__XamInputNonControllerGetRaw) {
  ctx.r3.u64=skylands::get(base,5,ctx.r5.u32,ctx.r4.u32,ctx.r3.u32);
}
PPC_FUNC(__imp__XamInputNonControllerGetRawEx) {
  ctx.r3.u64=skylands::get(base,ctx.r3.u32,ctx.r4.u32,ctx.r5.u32,ctx.r6.u32);
}
PPC_FUNC(__imp__XamInputNonControllerSetRaw) {
  ctx.r3.u64=skylands::set(base,5,ctx.r4.u32,ctx.r3.u32);
}
PPC_FUNC(__imp__XamInputNonControllerSetRawEx) {
  ctx.r3.u64=skylands::set(base,ctx.r3.u32,ctx.r4.u32,ctx.r5.u32);
}
