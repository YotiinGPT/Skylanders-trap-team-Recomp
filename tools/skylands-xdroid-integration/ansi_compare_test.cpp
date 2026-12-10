// SPDX-License-Identifier: MIT
#include "ansi_compare.h"
#include <array>
#include <cstdlib>
using skylands::CompareAnsiPrefix;
int main(){
    const std::array<uint8_t,3> a{'a','b','c'}, b{'A','B','C'}, c{'a','b','d'};
    const std::array<uint8_t,4> d{'a','b','c','d'}, e{'a',0,'c','d'}, f{'a',0,'e','f'};
    if(CompareAnsiPrefix(a,b,true)!=0 || CompareAnsiPrefix(a,b,false)<=0 ||
       CompareAnsiPrefix(a,c,false)>=0 || CompareAnsiPrefix(a,d,false)!=0 ||
       CompareAnsiPrefix(e,f,false)!=0 || CompareAnsiPrefix({},a,false)!=0) return EXIT_FAILURE;
    return EXIT_SUCCESS;
}
