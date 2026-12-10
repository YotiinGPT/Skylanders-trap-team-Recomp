// SPDX-License-Identifier: MIT
#include "portal_boundary.h"
namespace skylands {
namespace {
constexpr uint32_t kInvalidParameter = 87;
bool valid_device(uint32_t d) { return d == 5 || d == 6; }
uint32_t get_be32(std::span<const uint8_t> p) {
  return (uint32_t(p[0]) << 24) | (uint32_t(p[1]) << 16) |
         (uint32_t(p[2]) << 8) | uint32_t(p[3]);
}
void put_be32(std::span<uint8_t> p, uint32_t n) {
  for (int i=0;i<4;++i) p[i]=uint8_t(n >> (24-8*i));
}
}
uint32_t PortalBoundary::GetRaw(uint32_t device, std::span<uint8_t> buffer,
                               std::span<uint8_t> length_be, std::span<uint8_t> state_be) {
  if (!valid_device(device) || length_be.size()<4 || state_be.size()<4)
    return kInvalidParameter;
  const uint32_t length=get_be32(length_be);
  if (!length || length>32 || length>buffer.size()) return kInvalidParameter;
  std::lock_guard lock(poll_mutex_);
  uint32_t n=0; uint16_t state=0;
  const auto status=bridge_.Read(&portal_, buffer.first(length), n, state);
  if (status==skylanders::portal::kXamSuccess) {
    put_be32(length_be,n);
    // Trap Team reads a full PPC word, per pinned SDK's xam_noncontroller.cpp.
    put_be32(state_be,state);
  }
  return status;
}
uint32_t PortalBoundary::SetRaw(uint32_t device, std::span<const uint8_t> buffer) {
  if (!valid_device(device) || buffer.empty() || buffer.size()>64) return kInvalidParameter;
  std::lock_guard lock(poll_mutex_);
  return bridge_.Write(&portal_,buffer);
}
}
