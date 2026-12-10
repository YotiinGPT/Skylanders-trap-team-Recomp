// SPDX-License-Identifier: MIT
#include "save_quarantine.h"
#include <fstream>
#include <cstdlib>
#include <unistd.h>
int main(){
    namespace fs=std::filesystem;
    char tmp[]="/tmp/skylands-save-test-XXXXXX";
    char* path=mkdtemp(tmp);
    if(!path) return 1;
    const fs::path root=fs::canonical(path), parent=root/"content"/"41560911"/"00000001", save=parent/"test";
    struct Cleanup{fs::path p;~Cleanup(){std::error_code e;fs::remove_all(p,e);}} cleanup{root};
    fs::create_directories(save);
    std::ofstream(save/"progress")<<"first";
    std::ofstream(parent/"test.name")<<"display";
    if(skylands::QuarantineSave(root,save)!=0 || fs::exists(save) ||
       !fs::exists(root/"deleted_saves/test-0/data/progress") ||
       !fs::exists(root/"deleted_saves/test-0/display.name")) return 2;
    if(skylands::QuarantineSave(root,save)!=2) return 3;
    fs::create_directories(save);
    std::ofstream(save/"progress")<<"second";
    if(skylands::QuarantineSave(root,save)!=0 || !fs::exists(root/"deleted_saves/test-1/data/progress") ||
       !fs::exists(root/"deleted_saves/test-0/data/progress")) return 4;
    fs::create_directories(root/"outside");
    fs::create_directory_symlink(root/"outside",save);
    if(skylands::QuarantineSave(root,save)!=5 || !fs::exists(root/"outside"))return 5;
    if(skylands::QuarantineSave(root,root/"outside")!=5)return 6;
    return 0;
}
