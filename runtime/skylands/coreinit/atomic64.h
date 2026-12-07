// SPDX-License-Identifier: MPL-2.0
// Cafe OS atomic64 semantics cross-checked against Fractal/Cemu coreinit_Atomic.cpp
// and Smash4PC coreinit_misc.cpp. Independent implementation for Skylands.
// Guest bytes are big endian on the little-endian ARM64 and x86-64 hosts.
#pragma once
#include <cstdint>
#include <cstring>
#include <mutex>

namespace skylands::atomic64 {
inline std::mutex unaligned_mutex;
inline uint64_t from_raw(uint64_t v) { return __builtin_bswap64(v); }
inline uint64_t to_raw(uint64_t v) { return __builtin_bswap64(v); }
inline bool aligned(const void* p) { return (reinterpret_cast<uintptr_t>(p)&7)==0; }
enum class Op { Add, And, Or, Swap };
inline uint64_t next(uint64_t old,uint64_t value,Op op) {
    switch(op) {
    case Op::Add: return old+value;
    case Op::And: return old&value;
    case Op::Or: return old|value;
    case Op::Swap: return value;
    }
    return old;
}
inline uint64_t get(const void* ptr) {
    if(aligned(ptr))return from_raw(__atomic_load_n(static_cast<const uint64_t*>(ptr),__ATOMIC_SEQ_CST));
    std::lock_guard<std::mutex> lock(unaligned_mutex);
    uint64_t raw;std::memcpy(&raw,ptr,8);return from_raw(raw);
}
inline uint64_t update(void* ptr,uint64_t value,Op op) {
    if(!aligned(ptr)){
        // ARM64 may trap on unaligned hardware atomics. All unaligned HLE operations
        // share a lock. Overlapping aligned/unaligned guest objects are not supported.
        std::lock_guard<std::mutex> lock(unaligned_mutex);
        uint64_t raw;std::memcpy(&raw,ptr,8);
        uint64_t old=from_raw(raw);
        raw=to_raw(next(old,value,op));std::memcpy(ptr,&raw,8);return old;
    }
    auto* p=static_cast<uint64_t*>(ptr);
    uint64_t raw=__atomic_load_n(p,__ATOMIC_SEQ_CST);
    for(;;){
        uint64_t old=from_raw(raw);
        uint64_t desired=to_raw(next(old,value,op));
        if(__atomic_compare_exchange_n(p,&raw,desired,false,__ATOMIC_SEQ_CST,__ATOMIC_SEQ_CST))return old;
    }
}
inline bool compare_exchange(void* ptr,uint64_t expected,uint64_t desired) {
    if(!aligned(ptr)){
        std::lock_guard<std::mutex> lock(unaligned_mutex);
        uint64_t raw;std::memcpy(&raw,ptr,8);
        if(from_raw(raw)!=expected)return false;
        raw=to_raw(desired);std::memcpy(ptr,&raw,8);return true;
    }
    uint64_t raw=to_raw(expected);
    return __atomic_compare_exchange_n(static_cast<uint64_t*>(ptr),&raw,to_raw(desired),false,__ATOMIC_SEQ_CST,__ATOMIC_SEQ_CST);
}
}
