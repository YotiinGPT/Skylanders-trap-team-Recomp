// SPDX-License-Identifier: MIT
#include "portal_boundary.h"
#include <array>
// Compile/link probe calls both directions, forcing the actual upstream portal
// and bridge objects into the shared ELF. Not a JNI or guest import export.
extern "C" __attribute__((visibility("default"))) int skylands_portal_linkcheck() {
  skylands::PortalBoundary portal;
  std::array<uint8_t,32> buffer{};
  std::array<uint8_t,4> length{0,0,0,32}, state{};
  const std::array<uint8_t,4> command{0x0B,0x14,'R',0};
  if(portal.SetRaw(5,command)) return 1;
  if(portal.GetRaw(5,buffer,length,state)) return 2;
  return buffer[2]=='R' && state[3]==1 ? 0 : 3;
}
