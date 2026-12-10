#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Reuse the donor's existing PPC vararg formatter and MSVC bounded writer."""
from pathlib import Path
import sys
p=Path(sys.argv[1])
s=p.read_text()
anchor="    int32_t _vsnprintf(PPCContext& ctx, char* buffer, uint32_t count, const char* format, uint32_t vaList)"
export="DAO_IMPORT_AS(_vsnprintf, dao::imp::_vsnprintf)"
assert s.count(anchor)==1 and s.count(export)==1
assert "DAO_IMPORT_AS(_snprintf," not in s
new="""    int32_t _snprintf(PPCContext& ctx, char* buffer, uint32_t count, const char* format)
    {
        if (!format || (!buffer && count))
            return -1;
        const std::string text = FormatGuest(format, { ctx, 3, 0 });
        if (!count)
            return text.empty() ? 0 : -1;
        return WriteBounded(buffer, count, text);
    }

"""
p.write_text(s.replace(anchor,new+anchor,1).replace(export,export+"\nDAO_IMPORT_AS(_snprintf, dao::imp::_snprintf)",1))
