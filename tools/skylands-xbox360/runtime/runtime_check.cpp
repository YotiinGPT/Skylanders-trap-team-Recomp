// SPDX-License-Identifier: MIT
// Runs on Android with an empty, writable test directory. No guest image required.
#include <algorithm>
#include <array>
#include <cstdio>
#include <filesystem>
#include <span>
#include <unistd.h>

#include <rex/filesystem.h>
#include <rex/kernel/init.h>
#include <rex/kernel/xam/noncontroller.h>
#include <rex/logging.h>
#include <rex/runtime.h>
#include <rex/system/gpu_plugin.h>
#include <rex/thread.h>
#include <rex/ui/presenter.h>
#include "portal/software/software_portal.h"
#include "portal/figure_file.h"
#include "portal/figure_catalog.h"
#include "portal/trap_villain.h"
#include "portal/xam_bridge.h"

using rex::X_RESULT;
using rex::X_STATUS;  // type used by the SDK status macros

namespace {
namespace xam = rex::kernel::xam;
namespace portal = skylanders::portal;

// A test fixture for the real kernel dispatcher, which owns no handler.
// The title's production handler is installed by TrapTeamRecomp itself.
class TestPortal final : public xam::NonControllerHandler {
 public:
  uint32_t Read(uint32_t, std::span<uint8_t> data, uint32_t& size, uint16_t& state) override {
    return bridge_.Read(&portal_, data, size, state);
  }
  uint32_t Write(uint32_t, std::span<const uint8_t> data) override {
    return bridge_.Write(&portal_, data);
  }
  portal::SoftwarePortal& device() { return portal_; }
 private:
  portal::SoftwarePortal portal_;
  portal::XamBridge bridge_;
};

bool check_portal(rex::memory::Memory& memory, const std::filesystem::path& root) {
  const uint32_t block = memory.SystemHeapAlloc(64);
  if (!block) return false;
  auto* base = memory.virtual_membase();
  auto* data = base + block;
  std::fill_n(data, 64, uint8_t{0});
  const uint32_t length = block + 32, state = block + 36;
  TestPortal handler;
  xam::RegisterNonControllerHandler(&handler);
  struct Cleanup {
    rex::memory::Memory& memory;
    uint32_t block;
    ~Cleanup() {
      xam::RegisterNonControllerHandler(nullptr);
      memory.SystemHeapFree(block);
    }
  } cleanup{memory, block};

  auto send = [&](const portal::Report& command) {
    std::fill_n(data, 32, uint8_t{0});
    data[0] = 0x0b; data[1] = 0x14;
    std::copy_n(command.begin(), 20, data + 2);
    return xam::DispatchNonControllerSetRaw(base, 5, block, 32) == portal::kXamSuccess;
  };
  auto receive = [&](uint8_t command, portal::Report& report) {
    for (unsigned i = 0; i < 32; ++i) {
      rex::memory::store_and_swap<uint32_t>(base + length, 32);
      rex::memory::store_and_swap<uint32_t>(base + state, 0xffffffff);
      if (xam::DispatchNonControllerGetRaw(base, 5, block, length, state) != portal::kXamSuccess)
        return false;
      const auto n = rex::memory::load_and_swap<uint32_t>(base + length);
      const auto status = rex::memory::load_and_swap<uint32_t>(base + state);
      if (!status && !n) continue;
      if (status != 1 || n != 32 || data[0] != 0x0b || data[1] != 0x14) return false;
      if (data[2] == command) {
        report.fill(0);
        std::copy_n(data + 2, 20, report.begin());
        return true;
      }
    }
    return false;
  };

  auto& device = handler.device();
  // Empty traps for every element; confirm the upstream encodings can be read.
  for (uint16_t id = 210; id <= 220; ++id) {
    auto shape = portal::DefaultTrapVariant(id);
    auto contents = portal::ReadTrapVillain(portal::CreateBlankFigure(id, shape));
    if (!shape || !contents || contents->villain_id != 0) return false;
  }
  // Use catalog data rather than hard-coded toy variants.
  const auto catalog = portal::AllSkylanders();
  const auto character = std::find_if(catalog.begin(), catalog.end(), [](const auto& entry) {
    return entry.name == "Snap Shot";
  });
  if (character == catalog.end()) return false;
  const auto figure = portal::CreateBlankFigure(character->id, character->variant);
  const auto empty = portal::CreateBlankFigure(212, portal::DefaultTrapVariant(212));
  const auto* villain = portal::FindTrapVillain(10, false); // Kaos
  if (!villain || villain->trap_id != 220) return false;
  const auto occupied = portal::CreateTrapWithVillain(220, portal::DefaultTrapVariant(220), *villain);
  if (!occupied || portal::CreateTrapWithVillain(212, portal::DefaultTrapVariant(212), *villain))
    return false;
  const auto test_dir = root / "skylands-trap-check";
  std::error_code ec;
  if (!std::filesystem::create_directory(test_dir, ec)) return false;
  const auto trap_file = test_dir / "kaos.dump";
  if (!portal::SaveFigureFileAtomic(trap_file, *occupied)) return false;
  bool saved = false;
  device.SetWriteCallback([&](int slot, const portal::FigureData& bytes,
                              const std::optional<std::filesystem::path>& source) {
    if (slot == 2 && source && *source == trap_file)
      saved = portal::SaveFigureFileAtomic(*source, bytes);
  });
  if (!device.PlaceFigure(0, figure) || !device.PlaceFigure(1, empty) ||
      !device.PlaceFigure(2, *occupied, trap_file)) return false;
  portal::Report reply{};
  if (!send(portal::Report{'A', 1}) || !receive('A', reply) ||
      !receive('S', reply) || !(reply[6] & 1) || (reply[1] & 0x3f) != 0x3f)
    return false;
  // Read all 64 blocks through the actual Xbox kernel dispatch and reconstruct
  // the trap data the guest receives (including the encoded villain).
  for (int slot = 0; slot < 3; ++slot) {
    portal::FigureData reconstructed{};
    for (uint8_t index = 0; index < portal::kBlockCount; ++index) {
      if (!send(portal::Report{'Q', uint8_t(slot), index}) || !receive('Q', reply) ||
          reply[1] != uint8_t(0x10 | slot) || reply[2] != index) return false;
      std::copy_n(reply.begin() + 3, portal::kBlockSize,
                  reconstructed.begin() + index * portal::kBlockSize);
    }
    const auto& expected = slot == 0 ? figure : slot == 1 ? empty : *occupied;
    if (reconstructed != expected) return false;
    if (slot == 2) {
      const auto contents = portal::ReadTrapVillain(reconstructed);
      if (!contents || contents->villain_id != villain->id) return false;
    }
  }
  // Replay an unchanged data block: checks W acknowledgement and persistence
  // without inventing game capture bytes or corrupting the save checksum.
  portal::Report write{'W', 2, 8};
  std::copy_n(occupied->begin() + 8 * portal::kBlockSize, portal::kBlockSize, write.begin() + 3);
  if (!send(write) || !receive('W', reply) || reply[1] != 0x12 || reply[2] != 8 || !saved)
    return false;
  auto persisted = portal::LoadFigureFile(trap_file);
  if (!persisted || *persisted != *occupied) return false;
  if (!device.RemoveFigure(2) || !receive('S', reply) || ((reply[1] >> 4) & 3) != 2 ||
      !receive('S', reply) || ((reply[1] >> 4) & 3) != 0) return false;
  return xam::DispatchNonControllerSetRaw(base, 0, block, 32) == X_ERROR_INVALID_PARAMETER;
}
}

int main(int argc, char** argv) {
  if (argc != 2 || !std::filesystem::is_directory(argv[1])) return 2;
  rex::memory::AndroidInitialize();
  rex::thread::AndroidInitialize();
  rex::filesystem::AndroidInitialize();
  struct ShutdownPlatform {
    ~ShutdownPlatform() {
      rex::filesystem::AndroidShutdown();
      rex::thread::AndroidShutdown();
      rex::memory::AndroidShutdown();
    }
  } platform;
  rex::InitLogging();
  const long page_size = sysconf(_SC_PAGESIZE);
  if (page_size <= 0 || size_t(page_size) != rex::memory::page_size()) return 3;
  auto gpu = rex::system::LoadGpuPlugin("xenos", "vulkan");
  if (!gpu) return 4;
  // Create a presentation-capable Vulkan device *before* guest GPU setup.
  // This CLI has no Activity window. Surface connection is a separate test.
  if (gpu->SetupPresentation(nullptr) != X_STATUS_SUCCESS || !gpu->has_presentation() ||
      !gpu->presenter() || !(gpu->presenter()->GetSupportedSurfaceTypes() &
                            rex::ui::Surface::kTypeFlag_AndroidNativeWindow)) return 5;
  rex::RuntimeConfig config;
  config.graphics = std::move(gpu);
  config.kernel_init = rex::kernel::InitializeKernel;
  const std::filesystem::path root(argv[1]);
  rex::Runtime runtime(root, root, {}, root);
  if (runtime.Setup(std::move(config)) != X_STATUS_SUCCESS) return 6;
  if (!runtime.kernel_state()->IsKernelModule("xam.xex") ||
      !runtime.kernel_state()->IsKernelModule("xboxkrnl.exe")) return 7;
  if (!check_portal(*runtime.memory(), root)) return 8;
  runtime.Shutdown();
  std::printf("PASS Android page=%ld Xenos Vulkan provider, guest GPU, kernel and XAM character/traps/persistence\n", page_size);
  return 0;
}
