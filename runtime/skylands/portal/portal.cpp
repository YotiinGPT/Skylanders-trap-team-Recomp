// SPDX-License-Identifier: MPL-2.0
// Protocol and catalog adapted from Cemu via Fractal, commit fe6cb383d46a7bbe2beed58a37e82dd4d78c863c.
// See docs/skylands-portal.md for origin and scope. Original project notices retained.
#include "portal.h"
#include <algorithm>
namespace skylands {
namespace {
uint16_t le16(const Figure& f,size_t off){return uint16_t(f[off])|uint16_t(f[off+1])<<8;}
constexpr size_t kMaxReplies=128;
}
Identity identify(const Figure& f){
    uint32_t serial=0;for(size_t i=0;i<4;++i)serial|=uint32_t(f[i])<<(8*i);
    return {le16(f,0x10),le16(f,0x1c),serial};
}
std::optional<size_t> Portal::attach(const Figure& f){
    std::lock_guard<std::mutex> lock(mutex_);
    uint32_t serial=identify(f).serial;
    std::optional<size_t> free;
    for(size_t i=0;i<kSlots;++i){
        auto& s=slots_[i];
        if(s.occupied&&s.serial==serial)return {};
        // Do not overwrite pending removal notifications.
        if(s.occupied||!s.pending.empty())continue;
        if(!free)free=i;
        if(s.used&&s.serial==serial){free=i;break;}
    }
    if(!free)return {};
    auto& s=slots_[*free];s.figure=f;s.serial=serial;s.used=s.occupied=true;
    s.status=3;s.pending={3,1};return free;
}
std::optional<Figure> Portal::snapshot(size_t slot){
    std::lock_guard<std::mutex> lock(mutex_);
    if(slot>=kSlots||!slots_[slot].occupied)return {};
    return slots_[slot].figure;
}
bool Portal::detach(size_t slot){
    std::lock_guard<std::mutex> lock(mutex_);
    if(slot>=kSlots||!slots_[slot].occupied)return false;
    auto& s=slots_[slot];s.occupied=false;s.status=2;s.pending={2,0};return true;
}
bool Portal::report(const uint8_t* b,size_t n){
    if(!b||n==0||n>kPacketSize)return false;
    std::lock_guard<std::mutex> lock(mutex_);
    Packet r{};
    auto led=[&](uint8_t side,uint8_t red,uint8_t green,uint8_t blue){
        std::array<uint8_t,3> color{red,green,blue};
        if(side==0||side==1)leds_[0]=color;
        if(side==1||side==2)leds_[1]=color;
        if(side==3)leds_[2]=color;
    };
    switch(b[0]){
    case 'A': if(n<2||replies_.size()>=kMaxReplies)return false;active_=true;r[0]='A';r[1]=b[1];r[2]=0xff;r[3]=0x77;break;
    case 'C': if(n<4)return false;led(1,b[1],b[2],b[3]);return true;
    case 'J': if(n<5||replies_.size()>=kMaxReplies)return false;led(b[1],b[2],b[3],b[4]);r[0]='J';break;
    case 'L': if(n<5)return false;led(b[1]==2?4:b[1],b[2],b[3],b[4]);return true;
    case 'M': if(n<2||replies_.size()>=kMaxReplies)return false;r[0]='M';r[1]=b[1];r[3]=0x19;break;
    case 'R': if(replies_.size()>=kMaxReplies)return false;r[0]='R';r[1]=2;r[2]=0x1b;break;
    case 'S':case 'V':return true;
    case 'Q':case 'W': {
        if(n<(b[0]=='W'?19u:3u)||b[2]>=64||replies_.size()>=kMaxReplies)return false;
        size_t slot=b[1]&15,off=size_t(b[2])*kBlockSize;
        auto& s=slots_[slot];r[0]=b[0];r[1]=uint8_t(slot);r[2]=b[2];
        if(s.occupied){
            r[1]|=0x10;
            if(b[0]=='Q')std::copy_n(s.figure.begin()+off,kBlockSize,r.begin()+3);
            else std::copy_n(b+3,kBlockSize,s.figure.begin()+off);
        }
        break;
    }
    default:return false;
    }
    replies_.push_back(r);return true;
}
Packet Portal::read(){
    std::lock_guard<std::mutex> lock(mutex_);
    if(!replies_.empty()){Packet r=replies_.front();replies_.pop_front();return r;}
    uint32_t status=0;
    for(size_t i=0;i<kSlots;++i){
        auto& s=slots_[i];if(!s.pending.empty()){s.status=s.pending.front();s.pending.pop_front();}
        status|=uint32_t(s.status)<<(i*2);
    }
    Packet r{};r[0]='S';for(size_t i=0;i<4;++i)r[i+1]=uint8_t(status>>(8*i));
    r[5]=counter_++;r[6]=active_?1:0;return r;
}
std::array<uint8_t,41> Portal::descriptor(){
    return {9,2,0,0x29,1,1,0,0x80,0xfa,
            9,4,0,0,2,3,0,0,0,
            9,0x21,1,0x11,0,1,0x22,0,0x1d,
            7,5,0x81,3,0,0x40,1,7,5,2,3,0,0x40,1};
}
}
