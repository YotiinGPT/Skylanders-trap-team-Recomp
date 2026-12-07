// SPDX-License-Identifier: MPL-2.0
// Protocol and catalog adapted from Cemu via Fractal, commit fe6cb383d46a7bbe2beed58a37e82dd4d78c863c.
// See docs/skylands-portal.md for origin and scope. Original project notices retained.
#include "portal.h"
#include <cassert>
#include <cstring>
#include <set>
#include <utility>
using namespace skylands;
int main(){
    size_t count;auto c=catalog(count);assert(count==481);
    std::set<std::pair<uint16_t,uint16_t>> seen;
    for(size_t i=0;i<count;++i)assert(seen.emplace(c[i].id,c[i].variant).second);
    assert(std::strcmp(figureName(16,0),"Spyro")==0);
    assert(std::strcmp(figureName(220,0x301e),"Kaos Trap")==0);
    assert(figureName(65535,65535)==nullptr);
    Portal p;Figure f{};f[0]=7;f[0x10]=16;
    assert(identify(f).id==16);assert(identify(f).serial==7);
    auto slot=p.attach(f);assert(slot&&*slot==0);assert(!p.attach(f));
    assert((p.read()[1]&3)==3);assert((p.read()[1]&3)==1);
    uint8_t q[]={ 'Q',0,1 };assert(p.report(q,sizeof q));auto r=p.read();
    assert(r[0]=='Q'&&r[1]==0x10&&r[3]==16);
    uint8_t w[19]={'W',0,2};w[3]=42;assert(p.report(w,sizeof w));
    assert(p.read()[0]=='W');assert(p.snapshot(0)->at(32)==42);
    assert(!p.report(w,18));q[2]=64;assert(!p.report(q,sizeof q));
    assert(!p.report(nullptr,0));assert(!p.detach(16));
    assert(p.detach(0));assert(!p.snapshot(0));assert((p.read()[1]&3)==2);assert((p.read()[1]&3)==0);
    auto s=p.attach(f);assert(s&&*s==0);
    for(size_t i=1;i<16;++i){f[0]=uint8_t(i+20);auto x=p.attach(f);assert(x&&*x==i);}
    f[0]=100;assert(!p.attach(f));
    uint8_t a[]={'A',1};assert(p.report(a,2));assert(p.read()[2]==0xff);
    assert(Portal::descriptor().size()==41);
    for(int i=0;i<128;++i)assert(p.report(a,2));assert(!p.report(a,2));
}
