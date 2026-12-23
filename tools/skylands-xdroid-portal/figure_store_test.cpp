// SPDX-License-Identifier: MIT
#include "figure_store.h"

#include <array>
#include <chrono>
#include <filesystem>
#include <fstream>
#include <string>

#include "portal/figure_file.h"
#include "portal/data_folder.h"

int main() {
  namespace fs = std::filesystem;
  using namespace skylanders::portal;

  const fs::path root = fs::temp_directory_path() /
      ("skylands-portal-store-" + std::to_string(
          std::chrono::steady_clock::now().time_since_epoch().count()));
  const fs::path figures = root / "Figures";
  struct Cleanup {
    fs::path path;
    ~Cleanup() {
      std::error_code ec;
      fs::remove_all(path, ec);
    }
  } cleanup{root};

  std::error_code ec;
  fs::create_directories(figures, ec);
  if (ec) return 1;
  if (skylanders::SharedBase(root / "Trap Team") != root) return 11;
  if (skylanders::SharedBase(root / "trapteamrecomp") != root / "Skylanders") return 12;

  FigureData original{};
  original[0] = 0x11;
  original[0x10] = 0x42;
  const fs::path file = figures / "Existing.dump";
  if (!SaveFigureFileAtomic(file, original)) return 2;

  // A malformed dump must be ignored, not rewritten or removed.
  {
    std::ofstream bad(figures / "WrongSize.dump", std::ios::binary);
    const std::array<char, kFigureSize - 1> bytes{};
    bad.write(bytes.data(), static_cast<std::streamsize>(bytes.size()));
    if (!bad.good()) return 3;
  }

  SoftwarePortal portal;
  skylands::PortalFigureStore store;
  if (!store.Load(portal, figures)) return 4;
  if (!portal.HasFigure(0) || portal.HasFigure(1)) return 5;

  Report write{};
  write[0] = 'W';
  write[1] = 0;
  write[2] = 0;
  for (size_t i = 0; i < kBlockSize; ++i) write[3 + i] = 0xA5;
  portal.Write(write);

  auto saved = LoadFigureFile(file);
  if (!saved || (*saved)[0] != 0xA5 || (*saved)[15] != 0xA5 ||
      (*saved)[16] != original[16]) return 6;

  const fs::path backup_dir = FigureBackupDir(file, figures);
  auto backups = ListFigureBackups(backup_dir);
  if (backups.size() != 1) return 7;
  const auto backup = LoadFigureFile(backups.front());
  if (!backup || *backup != original) return 8;

  // Later game writes update the same file without replacing the first-write backup.
  write[3] = 0x5A;
  portal.Write(write);
  saved = LoadFigureFile(file);
  if (!saved || (*saved)[0] != 0x5A) return 9;
  backups = ListFigureBackups(backup_dir);
  if (backups.size() != 1) return 10;

  return 0;
}
