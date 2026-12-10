// SPDX-License-Identifier: MIT
#include "xam_offline_state.h"
using namespace skylands;
int main() {
    LaunchData d;uint32_t n=1;
    if(d.size(n)!=kNotFound||n) return 1;
    const std::array<uint8_t,3> data{1,2,3};std::array<uint8_t,2> out{};
    if(d.set(data)||d.size(n)||n!=3||d.get(out)||out[0]!=1||out[1]!=2) return 2;
    if(d.set({})||d.get(out)!=kNotFound) return 3;
    PadKeys p;KeyEvent e{};
    p.poll(0x1000,0,0,false);if(!p.pop(e)||e.key!=0x5800||e.flags!=1||p.pop(e))return 4;
    p.poll(0x1000,0,0,false);if(p.pop(e))return 5;
    p.poll(0,0,0,false);if(!p.pop(e)||e.flags!=2)return 6;
    p.poll(0,50,0,false);if(!p.pop(e)||e.key!=0x5806||e.flags!=1)return 7;
    p.poll(0,50,0,true);if(!p.pop(e)||e.flags!=2)return 8;
    p.poll(0,50,0,false);if(p.pop(e))return 9;
    p.poll(0,0,0,false);if(p.pop(e))return 10;
    p.poll(0,50,0,false);if(!p.pop(e)||e.flags!=1)return 11;
    return 0;
}
