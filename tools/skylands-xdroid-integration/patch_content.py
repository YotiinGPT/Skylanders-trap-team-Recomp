#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text()
def replace(old,new):
    global s
    assert s.count(old)==1,old
    s=s.replace(old,new,1)
replace('#include "kernel/game_exit.h"', '#include "kernel/game_exit.h"\n#include "save_quarantine.h"')
replace('static std::unordered_map<std::string, std::string> s_savesWriting;',
        'static std::unordered_map<std::string, std::string> s_savesWriting;\n    static std::unordered_map<std::string, std::string> s_savesMounted;')
replace('            // Nor is content mounted at this root before (not closed) written into.',
        '            s_savesMounted.erase(root);\n            // Nor is content mounted at this root before (not closed) written into.')
replace('            VfsCreateSymlink(root, device);\n            // Content mounted here before',
        '            VfsCreateSymlink(root, device);\n            if (save) s_savesMounted[root] = fileName;\n            else s_savesMounted.erase(root);\n            // Content mounted here before')
replace('            // Unmounted under the lock too, so not after the same root was created again.',
        '            // Unmounted under the lock too, so not after the same root was created again.\n            s_savesMounted.erase(root);')
anchor='    uint32_t XamContentCreateEnumerator('
body=r'''    // Offline save deletion only. Never deletes DLC, active or interrupted
    // saves; keep the removed folder recoverable in userdata/deleted_saves.
    uint32_t XamContentDelete(uint32_t user, uint32_t address, uint32_t overlapped)
    {
        auto mapped = [](uint32_t a, uint32_t n) {
            return g_memory.base && a >= 0x10000 && uint64_t(a) + n <= 0x100000000ull;
        };
        if (overlapped && !mapped(overlapped, sizeof(X_XOVERLAPPED)))
            return X_ERROR_INVALID_PARAMETER;
        if (!mapped(address, sizeof(XCONTENT_DATA)))
            return Finish(overlapped, X_ERROR_INVALID_PARAMETER);
        const auto* data = g_memory.Translate<XCONTENT_DATA>(address);
        const auto name = ContentFileName(*data);
        if ((user != 0 && user != 0xFE && user != 0xFF) ||
            (data->deviceId != 0 && data->deviceId != kHddDeviceId) ||
            data->contentType != content::kContentSave || !content::IsContentName(name))
            return Finish(overlapped, X_ERROR_INVALID_PARAMETER);
        uint32_t result = X_ERROR_ACCESS_DENIED;
        {
            std::lock_guard lock(s_contentMutex);
            // Case-insensitive guest paths: conservatively compare all mounts.
            const auto lower = dao::Lower(name);
            bool active = false;
            for (const auto& [root, mounted] : s_savesMounted)
                if (dao::Lower(mounted) == lower) { active = true; break; }
            std::error_code ec;
            const bool writing = fs::exists(WritingMarker(name), ec);
            const bool markerError = bool(ec);
            const bool staged = fs::exists(StagedBackup(name), ec);
            if (!active && !writing && !markerError && !staged && !ec)
                result = skylands::QuarantineSave(VfsUserRoot(), ContentPath(content::kContentSave, name));
        }
        return Finish(overlapped, result);
    }

'''
replace(anchor,body+anchor)
replace('DAO_IMPORT_AS(XamContentClose, dao::imp::XamContentClose)',
        'DAO_IMPORT_AS(XamContentClose, dao::imp::XamContentClose)\nDAO_IMPORT_AS(XamContentDelete, dao::imp::XamContentDelete)')
p.write_text(s)
