// SPDX-License-Identifier: MIT
#include "apc_record.h"
#include <array>
using skylands::ApcRecord;
int main(){
    std::array<uint8_t,42> buf;
    buf.fill(0xa5);
    auto* p=buf.data()+1;
    ApcRecord::initialize(p,0x81234567,0x82000000,0x82010000,0x82020000,1,0xaabbccdd);
    if(buf.front()!=0xa5||buf.back()!=0xa5||!ApcRecord::valid(p)||ApcRecord::queued(p))return 1;
    if(p[2]!=1||p[4]!=0x81||p[7]!=0x67||ApcRecord::read(p,4)!=0x81234567)return 2;
    if(ApcRecord::read(p,16)!=0x82000000||ApcRecord::read(p,20)!=0x82010000||
       ApcRecord::read(p,24)!=0x82020000||ApcRecord::read(p,28)!=0xaabbccdd)return 3;
    ApcRecord::arguments(p,0x01020304,0xfeedface);
    ApcRecord::set_queued(p,true);
    if(!ApcRecord::queued(p)||ApcRecord::read(p,32)!=0x01020304||ApcRecord::read(p,36)!=0xfeedface)return 4;
    ApcRecord::set_queued(p,false);
    if(ApcRecord::queued(p))return 5;
    ApcRecord::initialize(p,1,2,3,0,1,4);
    if(p[2]!=0||ApcRecord::read(p,28)!=0||!ApcRecord::valid(p))return 6;
    return 0;
}
