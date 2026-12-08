#include <jni.h>
#include <array>
#include <cstdint>
#include <exception>
#include "portal/software/software_portal.h"
#include "portal/xam_bridge.h"
#include "portal/figure_catalog.h"
using namespace skylanders::portal;
extern "C" JNIEXPORT jstring JNICALL Java_dev_skylands_probe_MainActivity_testPortal(JNIEnv* env,jobject){
    try {
        SoftwarePortal portal;
        XamBridge bridge;
        std::array<uint8_t,32> packet{};
        packet[0]=0x0b; packet[1]=0x14; packet[2]='A'; packet[3]=1;
        bool ok=bridge.Write(&portal,packet)==kXamSuccess;
        bool active=false;
        for(int i=0;i<12;++i){
            uint32_t n=0;uint16_t state=0;packet.fill(0);
            ok &= bridge.Read(&portal,packet,n,state)==kXamSuccess;
            if(n==32 && state==1 && packet[0]==0x0b && packet[1]==0x14 && packet[2]=='S' && (packet[8]&1))active=true;
        }
        auto catalog=AllSkylanders();
        ok &= active && !catalog.empty();
        std::string s=std::string(ok?"PASS":"FAIL")+" | XAM: "+(active?"portal ativo":"sem status ativo")+" | catálogo: "+std::to_string(catalog.size())+" entradas. Teste isolado, sem jogo.";
        return env->NewStringUTF(s.c_str());
    } catch(const std::exception& e){return env->NewStringUTF(e.what());}
}
