// SPDX-License-Identifier: MPL-2.0
// Standalone object compiler: not linked to or executed by the game runtime.
#include "recomp/compile.h"
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <iterator>
#include <string>
int main(int argc,char** argv) {
    if(argc!=4) {
        std::fprintf(stderr,"usage: skylands-llvm RPX OPS_BC NEW_OUTPUT_DIR\n");
        return 2;
    }
    std::error_code ec;
    if(!std::filesystem::create_directory(argv[3],ec)) {
        std::fprintf(stderr,"Output must be a new directory (no reused object cache).\n");
        return 2;
    }
    std::ifstream file(argv[2],std::ios::binary);
    recomp::CompileOptions opt;
    opt.rpxPath=argv[1];
    opt.opsBitcode.assign(std::istreambuf_iterator<char>(file),{});
    if(opt.opsBitcode.empty()){std::fprintf(stderr,"Missing Android-targeted ops.bc\n");return 2;}
    opt.outDir=argv[3];
    opt.trapTeamResearch=true;
    opt.cpu="generic";
    opt.optLevel=2;
    opt.perModule=300;
    opt.jobs=2;
    opt.baseKey="skylands-usa-v16-standalone-research-v1";
    recomp::CompileResult r;std::string err;
    bool ok=recomp::compile_game(opt,r,err);
    std::printf("functions=%zu modules=%zu generated=%zu instructions=%zu unhandled=%zu seconds=%.2f\n",
        r.functions,r.modules,r.compiled,r.instructions,r.unhandled,r.seconds);
    if(!ok){std::fprintf(stderr,"%s\n",err.c_str());return 1;}
    if(r.compiled!=r.modules||r.unhandled){std::fprintf(stderr,"Incomplete translation; not runtime-ready.\n");return 1;}
    std::puts("Object generation only: no linking or gameplay verified.");
    return 0;
}
