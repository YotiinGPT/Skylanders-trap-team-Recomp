// SPDX-License-Identifier: MPL-2.0
#include "atomic64.h"
#include <array>
#include <cassert>
#include <thread>
#include <vector>
using namespace skylands::atomic64;
int main(){
    alignas(8) uint64_t raw=0;
    alignas(8) std::array<uint8_t,16> buffer{};
    for(void* p:{static_cast<void*>(&raw),static_cast<void*>(buffer.data()+1)}){
        assert(update(p,0x0123456789abcdefull,Op::Swap)==0);
        auto* b=static_cast<uint8_t*>(p);
        assert(b[0]==1&&b[7]==0xef);
        assert(update(p,1,Op::Add)==0x0123456789abcdefull);
        assert(get(p)==0x0123456789abcdf0ull);
        assert(update(p,0xff,Op::And)==0x0123456789abcdf0ull);
        assert(update(p,0x100,Op::Or)==0xf0);
        assert(!compare_exchange(p,0,9));
        assert(get(p)==0x1f0);
        assert(compare_exchange(p,0x1f0,~uint64_t(0)));
        assert(update(p,1,Op::Add)==~uint64_t(0));
        assert(get(p)==0);
        std::vector<std::thread> workers;
        for(int i=0;i<4;++i)workers.emplace_back([&]{for(int j=0;j<10000;++j)update(p,1,Op::Add);});
        for(auto& t:workers)t.join();
        assert(get(p)==40000);
    }
}
