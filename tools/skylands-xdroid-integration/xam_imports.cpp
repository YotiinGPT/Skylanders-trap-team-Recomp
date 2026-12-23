// SPDX-License-Identifier: MIT
// Compile-stage adapter for the pinned XDroid360/DAO import ABI.
// The protocol is delegated to the original SoftwarePortal and XamBridge.
#include "stdafx.h"
#include "kernel/function.h"
#include "kernel/vfs.h"
#include "portal/data_folder.h"
#include "portal_boundary.h"
#include "xam_noncontroller_abi.h"

namespace skylands {
namespace {
constexpr uint32_t kInvalidParameter = 87;
PortalBoundary& portal() {
  static PortalBoundary instance;
  // The first guest portal call occurs after VfsInit. Load existing figure dumps
  // from the same user-data root that owns this game's saves.
  static const bool initialized = [] {
    if (!instance.InitializeFigures(skylanders::SharedBase(dao::kernel::VfsUserRoot().parent_path()) / "Figures"))
      LOGE("Skylands portal: figure store initialization failed");
    return true;
  }();
  (void)initialized;
  return instance;
}
// The pinned Android GuestMemory::Init maps the whole 4 GiB reservation read/write
// except the null 64 KiB. This validates the host mapping range, not guest allocation
// ownership or logical Xbox page permissions.
bool range(uint8_t* base, uint32_t address, uint32_t bytes) {
  return base && base == dao::kernel::g_memory.base &&
         xam_abi::valid_guest_range(address, bytes);
}
uint32_t get(uint8_t* base, uint32_t device, uint32_t buffer,
             uint32_t capacity, uint32_t state) {
  if ((device != 5 && device != 6) || !range(base, capacity, 4) ||
      !range(base, state, 4)) return kInvalidParameter;
  const uint32_t n = xam_abi::read_be32(base + capacity);
  if (!n || n > 32 || !range(base, buffer, n) ||
      xam_abi::overlaps(capacity, 4, state, 4) ||
      xam_abi::overlaps(buffer, n, capacity, 4) ||
      xam_abi::overlaps(buffer, n, state, 4)) return kInvalidParameter;
  return portal().GetRaw(device, {base + buffer, n},
                         {base + capacity, 4}, {base + state, 4});
}
uint32_t set(uint8_t* base, uint32_t device, uint32_t buffer, uint32_t size) {
  if ((device != 5 && device != 6) || !size || size > 64 ||
      !range(base, buffer, size)) return kInvalidParameter;
  return portal().SetRaw(device, {base + buffer, size});
}
} // namespace
} // namespace skylands

// Register order follows the pinned non-controller XAM ABI. The non-Ex
// variants target the legacy portal device; Ex takes the device explicitly.
PPC_FUNC(__imp__XamInputNonControllerGetRaw) {
  const auto a = skylands::xam_abi::get_raw(ctx.r3.u32, ctx.r4.u32, ctx.r5.u32);
  ctx.r3.u64 = skylands::get(base, a.device, a.buffer, a.capacity, a.state);
}
PPC_FUNC(__imp__XamInputNonControllerGetRawEx) {
  const auto a = skylands::xam_abi::get_raw_ex(ctx.r3.u32, ctx.r4.u32,
                                               ctx.r5.u32, ctx.r6.u32);
  ctx.r3.u64 = skylands::get(base, a.device, a.buffer, a.capacity, a.state);
}
PPC_FUNC(__imp__XamInputNonControllerSetRaw) {
  const auto a = skylands::xam_abi::set_raw(ctx.r3.u32, ctx.r4.u32);
  ctx.r3.u64 = skylands::set(base, a.device, a.buffer, a.size);
}
PPC_FUNC(__imp__XamInputNonControllerSetRawEx) {
  const auto a = skylands::xam_abi::set_raw_ex(ctx.r3.u32, ctx.r4.u32, ctx.r5.u32);
  ctx.r3.u64 = skylands::set(base, a.device, a.buffer, a.size);
}
