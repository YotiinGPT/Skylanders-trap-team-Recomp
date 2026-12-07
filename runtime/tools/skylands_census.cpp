// SPDX-License-Identifier: MPL-2.0
#include "recomp/program.h"
#include "recomp/decode.h"
#include <iostream>
#include <map>
int main(int argc,char** argv){
    if(argc!=2){std::cerr<<"usage: skylands-census RPX\n";return 2;}
    recomp::Program p;p.patch=nullptr;p.seedDefinedFunctions=true;p.referencedImportsOnly=true;
    std::string err;if(!p.load(argv[1],err)){std::cerr<<err<<"\n";return 1;}
    size_t unknown=0;std::map<uint32_t,size_t> unhandled;
    for(auto w:p.words){
        auto d=recomp::decode(w);
        if(d.kind==recomp::Kind::Unhandled||(d.op&&std::string(d.op)=="unimplemented")){++unknown;++unhandled[w>>26];}
    }
    size_t funcs=0,data=0;for(auto& [slot,i]:p.imports){if(i.function)++funcs;else ++data;}
    std::cout<<"entries="<<p.entries.size()<<" function_imports="<<funcs<<" data_imports="<<data
             <<" text_words="<<p.words.size()<<" unclassified_or_explicit_traps="<<unknown<<"\n";
    for(auto& [op,n]:unhandled)std::cout<<"primary_opcode="<<op<<" count="<<n<<"\n";
}
