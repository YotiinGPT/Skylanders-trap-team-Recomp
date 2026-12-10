// SPDX-License-Identifier: MIT
#pragma once
#include <cstdint>
#include <mutex>
#include <span>
#include "portal/software/software_portal.h"
#include "portal/xam_bridge.h"

namespace skylands {
// Boundary for already validated, mapped guest buffers. The XDroid HLE
// adapter will supply these spans; never turn arbitrary PPC pointers into
// host pointers here. Preserve the pinned upstream protocol implementation.
class PortalBoundary {
 public:
  uint32_t GetRaw(uint32_t device, std::span<uint8_t> buffer,
                  std::span<uint8_t> length_be, std::span<uint8_t> state_be);
  uint32_t SetRaw(uint32_t device, std::span<const uint8_t> buffer);
  skylanders::portal::SoftwarePortal& Figures() { return portal_; }
 private:
  std::mutex poll_mutex_;
  skylanders::portal::SoftwarePortal portal_;
  skylanders::portal::XamBridge bridge_;
};
}
