#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Add read-only direct disc mount to the pinned SDK. No proprietary data."""
from pathlib import Path
import sys

def edit(root, path, fn):
    file = root / path
    old = file.read_text()
    new = fn(old)
    if new != old:
        file.write_text(new)

def once(s, old, new):
    if s.count(old) != 1:
        raise RuntimeError("Pinned SDK anchor changed: " + old[:100])
    return s.replace(old, new)

def runtime(s):
    s = once(s, '#include <rex/filesystem/devices/host_path_device.h>',
             '#include <rex/filesystem/devices/host_path_device.h>\n#include <rex/filesystem/devices/disc_image_device.h>')
    s = once(s, 'REXCVAR_DEFINE_STRING(game_data_root, "", "Runtime", "Override game data path");',
             'REXCVAR_DEFINE_STRING(skylands_iso_path, "", "Runtime", "Read-only Xbox 360 disc image path");\n'
             'REXCVAR_DEFINE_STRING(game_data_root, "", "Runtime", "Override game data path");')
    start = s.index('  auto device = std::make_unique<rex::filesystem::HostPathDevice>(',
                    s.index('bool Runtime::SetupVfs()'))
    end = s.index('  // Register symbolic links for game: and D:', start)
    old = s[start:end]
    new = r'''  const auto iso_path = REXCVAR_GET(skylands_iso_path);
  if (!iso_path.empty()) {
    if (REXCVAR_GET(allow_game_relative_writes) || !REXCVAR_GET(vfs_overlay_roots).empty()) {
      REXSYS_ERROR("Direct ISO is read-only; host-folder overlays are not supported yet");
      return false;
    }
    auto disc = std::make_unique<rex::filesystem::DiscImageDevice>(
        mount_path, rex::to_path(iso_path));
    if (!disc->Initialize() || !disc->ResolvePath("default.xex")) {
      REXSYS_ERROR("Direct ISO: invalid disc image or missing default.xex");
      return false;
    }
    REXSYS_INFO("Direct ISO: mounted {} files, {} bytes", disc->file_count(), disc->total_file_size());
    if (!file_system_->RegisterDevice(std::move(disc))) {
      REXSYS_ERROR("Direct ISO: device registration failed");
      return false;
    }
  } else {
''' + ''.join('  '+line+'\n' if line else '\n' for line in old.splitlines()) + '  }\n\n'
    return s[:start] + new + s[end:]

def header(s):
    s = once(s, '#include <string>', '#include <string>\n#include <set>\n#include <unordered_set>')
    s = once(s, '    size_t root_size;    // Size (bytes) of root.',
             '    size_t root_size;    // Size (bytes) of root.\n'
             '    std::set<size_t> directory_offsets;\n'
             '    size_t entry_count = 0;')
    return once(s, 'DiscImageEntry* parent);',
                'DiscImageEntry* parent, size_t directory_size,\n'
                '                 std::unordered_set<size_t>& visited, size_t depth);')

def parser(s):
    s = once(s, '  if (state->size < state->game_offset + (32 * kXESectorSize)) {',
             '  if (state->game_offset + (32 * kXESectorSize) > state->size ||\n'
             '      state->size - (state->game_offset + (32 * kXESectorSize)) < 28) {')
    s = once(s, '  if (state->root_size < 13 || state->root_size > 32_MiB) {',
             '  if (state->root_size < 14 || state->root_size > 32_MiB ||\n'
             '      state->root_offset > state->size || state->root_size > state->size - state->root_offset) {')
    s = once(s, '  if (offset >= state->size) {',
             '  if (offset > state->size || state->size - offset < 20) {')
    s = once(s, '  if (!ReadEntry(state, root_buffer, 0, root_entry)) {',
             '  std::unordered_set<size_t> visited;\n'
             '  state->directory_offsets.insert(state->root_offset);\n'
             '  if (!ReadEntry(state, root_buffer, 0, root_entry, state->root_size, visited, 0)) {')
    s = once(s, 'DiscImageEntry* parent) {\n  const uint8_t* p = buffer + (entry_ordinal * 4);',
             'DiscImageEntry* parent, size_t directory_size,\n'
             '                                std::unordered_set<size_t>& visited, size_t depth) {\n'
             '  const size_t offset = size_t(entry_ordinal) * 4;\n'
             '  if (depth > 512 || ++state->entry_count > 1000000 ||\n'
             '      offset > directory_size || directory_size - offset < 14 ||\n'
             '      !visited.insert(offset).second) return false;\n'
             '  const uint8_t* p = buffer + offset;')
    s = once(s, '  auto name_buffer = reinterpret_cast<const char*>(p + 14);',
             '  if (!name_length || name_length > directory_size - offset - 14) return false;\n'
             '  const size_t data_offset = state->game_offset + sector * kXESectorSize;\n'
             '  if (data_offset > state->size || length > state->size - data_offset) return false;\n'
             '  auto name_buffer = reinterpret_cast<const char*>(p + 14);')
    s = once(s, 'ReadEntry(state, buffer, node_l, parent)', 'ReadEntry(state, buffer, node_l, parent, directory_size, visited, depth + 1)')
    s = once(s, 'ReadEntry(state, buffer, node_r, parent)', 'ReadEntry(state, buffer, node_r, parent, directory_size, visited, depth + 1)')
    s = once(s, '  auto name = std::string(name_buffer, name_length);',
             r'''  auto name = std::string(name_buffer, name_length);
  if (name == "." || name == ".." || name.find('/') != std::string::npos ||
      name.find('\\') != std::string::npos || name.find(char(0)) != std::string::npos)
    return false;''')
    s = once(s, '      if (state->size < state->game_offset + (sector * kXESectorSize)) {',
             '      if (length < 14 || length > 32_MiB || !state->directory_offsets.insert(data_offset).second) {')
    s = once(s, '      if (!ReadEntry(state, folder_ptr, 0, entry.get())) {',
             '      std::unordered_set<size_t> children;\n'
             '      if (!ReadEntry(state, folder_ptr, 0, entry.get(), length, children, depth + 1)) {')
    return s

def mapped_entry(s):
    return once(s, '  size_t real_offset = data_offset_ + offset;\n  size_t real_length = length ? std::min(length, data_size_) : data_size_;',
                '  if (offset >= data_size_) return nullptr;\n'
                '  size_t real_offset = data_offset_ + offset;\n'
                '  size_t real_length = length ? std::min(length, data_size_ - offset) : data_size_ - offset;')

def main(root):
    edit(root, "src/system/runtime.cpp", runtime)
    edit(root, "include/rex/filesystem/devices/disc_image_device.h", header)
    edit(root, "src/filesystem/devices/disc_image_device.cpp", parser)
    edit(root, "src/filesystem/devices/disc_image_entry.cpp", mapped_entry)

if __name__ == "__main__":
    main(Path(sys.argv[1]))
