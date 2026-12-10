// SPDX-License-Identifier: MIT
#pragma once
#include <filesystem>
#include <string>
#include <system_error>

namespace skylands {
// Move an inactive save out of the enumerated content tree; never recursively
// erase it. The caller holds the donor's content mutex. Private app directory
// assumed; no guarantee against concurrent external filesystem modifications.
inline uint32_t QuarantineSave(const std::filesystem::path& user,
                               const std::filesystem::path& source) {
    namespace fs=std::filesystem;
    std::error_code ec;
    const auto root=fs::canonical(user,ec);
    if(ec || root.empty()) return 5;
    const auto parent=fs::weakly_canonical(source.parent_path(),ec);
    if(ec) return 5;
    const auto relative=parent.lexically_relative(root/"content");
    if(relative.empty() || relative=="." || relative.is_absolute()) return 5;
    for(const auto& part:relative) if(part=="..") return 5;
    if(parent != (root/source.parent_path().lexically_relative(user)).lexically_normal()) return 5;
    const auto from=parent/source.filename();
    if(!fs::exists(from,ec)) return ec?5:2;
    if(ec || fs::is_symlink(fs::symlink_status(from,ec)) || ec || !fs::is_directory(from,ec) || ec)
        return 5;
    const auto trash=root/"deleted_saves";
    if(fs::weakly_canonical(trash,ec)!=trash || ec) return 5;
    fs::create_directories(trash,ec);
    if(ec || fs::canonical(trash,ec)!=trash || ec) return 5;
    for(unsigned i=0;i<4096;++i) {
        const auto slot=trash/(source.filename().string()+"-"+std::to_string(i));
        if(!fs::create_directory(slot,ec)) {
            if(ec) return 5;
            continue;
        }
        fs::rename(from,slot/"data",ec);
        if(ec) {
            std::error_code ignored;
            fs::remove(slot,ignored); // only the empty directory just created
            return 5;
        }
        const auto sidecar=parent/(source.filename().string()+".name");
        // Keep display metadata when possible; the save itself is already
        // recoverable. Do not follow symlinks or erase a failed sidecar.
        ec.clear();
        if(fs::is_regular_file(fs::symlink_status(sidecar,ec)) && !ec)
            fs::rename(sidecar,slot/"display.name",ec);
        return 0;
    }
    return 8;
}
}
