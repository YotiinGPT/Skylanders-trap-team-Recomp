// SPDX-License-Identifier: MIT
#pragma once

#include <filesystem>
#include <mutex>
#include <optional>
#include <string>
#include <unordered_set>

#include "portal/software/software_portal.h"

namespace skylands {

// Loads existing 1 KB figure dumps into the software portal and persists game writes.
// The store never creates, renames or deletes a user's existing figure file.
class PortalFigureStore {
 public:
  bool Load(skylanders::portal::SoftwarePortal& portal,
            const std::filesystem::path& figures_dir);

 private:
  void Save(int slot, const skylanders::portal::FigureData& data,
            const std::optional<std::filesystem::path>& source);
  bool IsInsideFigures(const std::filesystem::path& file) const;

  mutable std::mutex mutex_;
  std::filesystem::path figures_dir_;
  std::unordered_set<std::string> backed_up_;
  bool loaded_ = false;
};

}  // namespace skylands
