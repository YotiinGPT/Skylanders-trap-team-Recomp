// SPDX-License-Identifier: MIT
#include "portal_boundary.h"
#include <array>
#include <cstdlib>
#include <iostream>
#include <algorithm>
static void check(bool yes,const char* why) { if(!yes){std::cerr<<why<<'\n';std::exit(1);} }
int main(){
  skylands::PortalBoundary p;
  std::array<uint8_t,32> buf{};
  std::array<uint8_t,4> len{0,0,0,32}, state{255,255,255,255};
  std::array<uint8_t,4> ready{0x0B,0x14,'R',0};
  check(p.SetRaw(5,ready)==0,"ready");
  check(p.GetRaw(5,buf,len,state)==0,"get");
  check(buf[0]==0x0B && buf[1]==0x14 && buf[2]=='R',"framing");
  check(len==std::array<uint8_t,4>{0,0,0,32},"length big endian");
  check(state==std::array<uint8_t,4>{0,0,0,1},"state full word");
  check(p.GetRaw(5,buf,len,state)==0 && len[3]==0 && state[3]==0,"no new report");
  len={0,0,0,33}; check(p.GetRaw(5,buf,len,state)!=0,"oversize");
  len={0,0,0,32}; check(p.GetRaw(7,buf,len,state)!=0,"bad device");
  check(p.GetRaw(5,std::span<uint8_t>(buf).first(1),len,state)!=0,"short mapped span");
  check(p.GetRaw(5,buf,len,std::span<uint8_t>(state).first(2))!=0,"short state");
  std::array<uint8_t,65> over{}; check(p.SetRaw(5,over)!=0,"oversize write");
  skylanders::portal::FigureData figure{}; figure[0]=0x42;
  check(p.Figures().PlaceFigure(0,figure),"place figure");
  const std::array<uint8_t,4> activate{0x0B,0x14,'A',1};
  check(p.SetRaw(5,activate)==0,"activate");
  len={0,0,0,32}; check(p.GetRaw(5,buf,len,state)==0 && buf[2]=='A',"activation reply");
  len={0,0,0,32}; check(p.GetRaw(5,buf,len,state)==0 && state[3]==0,"poll gap");
  const std::array<uint8_t,5> query{0x0B,0x14,'Q',0,0};
  check(p.SetRaw(5,query)==0,"query figure");
  len={0,0,0,32}; check(p.GetRaw(5,buf,len,state)==0 && buf[2]=='Q' && buf[5]==0x42,"figure bytes");
  check(p.Figures().RemoveFigure(0),"remove");
  std::cout<<"PASS portal boundary framing, PPC endian, span limits, figure access\n";
}
