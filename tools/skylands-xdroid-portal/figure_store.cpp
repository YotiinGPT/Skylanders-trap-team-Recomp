// SPDX-License-Identifier: MIT
#include "figure_store.h"

#include <algorithm>
#include <cstdio>
#include <system_error>
#include <vector>

#include "portal/figure_file.h"

namespace skylands {

bool PortalFigureStore::Load(skylanders::portal::SoftwarePortal& portal,
                             const std::filesystem::path& figures_dir) {
  namespace fs = std::filesystem;
  std::error_code ec;
  fs::path root = fs::absolute(figures_dir, ec);
  if (ec) return false;
  fs::create_directories(root, ec);
  if (ec) return false;
  root = fs::weakly_canonical(root, ec);
  if (ec) return false;

  {
    std::lock_guard lock(mutex_);
    if (loaded_) return figures_dir_ == root;
    figures_dir_ = root;
  }

  std::vector<fs::path> files;
  for (fs::recursive_directory_iterator it(
           root, fs::directory_options::skip_permission_denied, ec), end;
       !ec && it != end; it.increment(ec)) {
    const fs::file_status status = it->symlink_status(ec);
    if (ec) {
      ec.clear();
      continue;
    }
    if (fs::is_symlink(status) || !fs::is_regular_file(status)) continue;
    if (skylanders::portal::IsFigureFileName(it->path())) files.push_back(it->path());
  }
  if (ec) return false;

  std::sort(files.begin(), files.end(), [](const fs::path& a, const fs::path& b) {
    return a.generic_string() < b.generic_string();
  });

  int slot = 0;
  for (const fs::path& file : files) {
    const auto data = skylanders::portal::LoadFigureFile(file);
    if (!data) continue;  // Wrong-sized or unreadable dumps are left untouched.
    if (portal.PlaceFigure(slot, *data, file)) ++slot;
    if (slot == skylanders::portal::kMaxFigures) break;
  }

  portal.SetWriteCallback(
      [this](int slot, const skylanders::portal::FigureData& data,
             const std::optional<fs::path>& source) { Save(slot, data, source); });

  {
    std::lock_guard lock(mutex_);
    loaded_ = true;
  }
  return true;
}

bool PortalFigureStore::IsInsideFigures(const std::filesystem::path& file) const {
  namespace fs = std::filesystem;
  std::error_code ec;
  const fs::path root = fs::weakly_canonical(figures_dir_, ec);
  if (ec) return false;
  const fs::path parent = fs::weakly_canonical(file.parent_path(), ec);
  if (ec) return false;
  const fs::path relative = parent.lexically_relative(root);
  if (relative.empty() && parent != root) return false;
  return relative.empty() || *relative.begin() != "..";
}

void PortalFigureStore::Save(
    int slot, const skylanders::portal::FigureData& data,
    const std::optional<std::filesystem::path>& source) {
  namespace fs = std::filesystem;
  if (!source) return;  // Virtual figures need a user-selected path in the future UI.
  std::lock_guard lock(mutex_);
  if (!loaded_ || !IsInsideFigures(*source)) return;

  std::error_code ec;
  const fs::file_status status = fs::symlink_status(*source, ec);
  if (ec || fs::is_symlink(status) || !fs::is_regular_file(status)) return;

  const fs::path canonical = fs::weakly_canonical(*source, ec);
  if (ec) return;
  const std::string key = canonical.generic_string();

  if (!backed_up_.contains(key)) {
    const fs::path backup_dir =
        skylanders::portal::FigureBackupDir(canonical, figures_dir_);
    if (skylanders::portal::BackUpFigureFile(canonical, backup_dir).empty()) {
      std::fprintf(stderr, "Skylands portal: could not back up figure in slot %d\\n", slot);
      return;  // Never overwrite a figure when its first-write backup failed.
    }
    backed_up_.insert(key);
  }

  if (!skylanders::portal::SaveFigureFileAtomic(canonical, data)) {
    std::fprintf(stderr, "Skylands portal: atomic figure save failed in slot %d\\n", slot);
  }
}

}  // namespace skylands
