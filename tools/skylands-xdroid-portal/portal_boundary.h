// SPDX-License-Identifier: MIT
#pragma once
#include <cstdint>
#include <filesystem>
#include <mutex>
#include <span>
#include "figure_store.h"
#include "portal/software/software_portal.h"
#include "portal/xam_bridge.h"

namespace skylands {
// Boundary for already validated, mapped guest buffers. The XDroid HLE
// adapter supplies these spans; never turn arbitrary PPC pointers into host pointers.
// FigureStore loads existing dumps and owns first-write backup/atomic persistence.
class PortalBoundary {
 public:
  uint32_t GetRaw(uint32_t device, std::span<uint8_t> buffer,
                  std::span<uint8_t> length_be, std::span<uint8_t> state_be);
  uint32_t SetRaw(uint32_t device, std::span<const uint8_t> buffer);
  bool InitializeFigures(const std::filesystem::path& figures_dir) {
    return figure_store_.Load(portal_, figures_dir);
  }
  skylanders::portal::SoftwarePortal& Figures() { return portal_; }
 private:
  std::mutex poll_mutex_;
  skylanders::portal::SoftwarePortal portal_;
  skylanders::portal::XamBridge bridge_;
  PortalFigureStore figure_store_;
};
}
