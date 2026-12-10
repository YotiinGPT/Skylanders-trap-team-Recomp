// SPDX-License-Identifier: MIT
#pragma once
#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <span>
namespace skylands {
inline int CompareAnsiPrefix(std::span<const uint8_t> a,std::span<const uint8_t> b,bool insensitive) {
    const auto fold=[insensitive](uint8_t x)->int {
        return insensitive && x>='a' && x<='z' ? x-'a'+'A' : x;
    };
    for(size_t i=0;i<std::min(a.size(),b.size());++i) {
        const int x=fold(a[i]), y=fold(b[i]);
        if(x!=y) return x-y;
        if(x==0) break;
    }
    return 0;
}
}
