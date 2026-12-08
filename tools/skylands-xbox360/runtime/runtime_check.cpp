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
 private:
  portal::SoftwarePortal portal_;
  portal::XamBridge bridge_;
};

bool check_portal(rex::memory::Memory& memory) {
  const uint32_t block = memory.SystemHeapAlloc(64);
  if (!block) return false;
  auto* base = memory.virtual_membase();
  auto* data = base + block;
  std::fill_n(data, 64, uint8_t{0});
  const uint32_t length = block + 32, state = block + 36;
  TestPortal handler;
  xam::RegisterNonControllerHandler(&handler);
  const std::array<uint8_t, 4> activate{0x0b, 0x14, 'A', 1};
  std::copy(activate.begin(), activate.end(), data);
  bool ok = xam::DispatchNonControllerSetRaw(base, 5, block, 32) == portal::kXamSuccess;
  bool active = false;
  for (unsigned i = 0; ok && !active && i < 12; ++i) {
    rex::memory::store_and_swap<uint32_t>(base + length, 32);
    rex::memory::store_and_swap<uint32_t>(base + state, 0xffffffff);
    ok = xam::DispatchNonControllerGetRaw(base, 5, block, length, state) == portal::kXamSuccess;
    active = rex::memory::load_and_swap<uint32_t>(base + length) == 32 &&
             rex::memory::load_and_swap<uint32_t>(base + state) == 1 &&
             data[0] == 0x0b && data[1] == 0x14 && data[2] == 'S' && (data[8] & 1);
  }
  ok = ok && xam::DispatchNonControllerSetRaw(base, 0, block, 32) == X_ERROR_INVALID_PARAMETER;
  xam::RegisterNonControllerHandler(nullptr);
  memory.SystemHeapFree(block);
  return ok && active;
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
  if (!check_portal(*runtime.memory())) return 8;
  runtime.Shutdown();
  std::printf("PASS Android page=%ld Xenos Vulkan provider, guest GPU, kernel and XAM portal\n", page_size);
  return 0;
}
