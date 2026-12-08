// SPDX-License-Identifier: MIT
// Measure guest VdSwap intervals after the existing frame limiter.
// No GPU timestamp or display refresh rate is represented as guest FPS.
#include <jni.h>
#include <algorithm>
#include <array>
#include <chrono>
#include <mutex>
namespace skylands_frame_stats {
using Clock=std::chrono::steady_clock;
struct Sample { Clock::time_point end{}; double ms=0; };
struct State {
    std::mutex lock;
    Clock::time_point previous{};
    std::array<Sample,120> samples{};
    size_t next=0;
};
static State& Get(){static auto* s=new State;return *s;}
static void Record(){
    auto& s=Get();std::lock_guard guard(s.lock);
    const auto now=Clock::now();
    if(s.previous!=Clock::time_point{}){
        const double ms=std::chrono::duration<double,std::milli>(now-s.previous).count();
        if(ms>0 && ms<=2000){
            s.samples[s.next]={now,ms};
            s.next=(s.next+1)%s.samples.size();
        }else{s.samples={};s.next=0;}
    }
    s.previous=now;
}
static std::array<jdouble,4> Snapshot(){
    auto& s=Get();std::lock_guard guard(s.lock);
    std::array<jdouble,4> result{-1,-1,-1,-1};
    if(s.previous==Clock::time_point{})return result;
    const auto now=Clock::now();
    result[3]=std::chrono::duration<double,std::milli>(now-s.previous).count();
    if(result[3]>2000){result[0]=0;return result;}
    std::array<double,120> values{};
    size_t n=0;double sum=0;
    for(const auto& sample:s.samples){
        if(sample.ms>0 && now-sample.end<=std::chrono::seconds(2)){
            values[n++]=sample.ms;sum+=sample.ms;
        }
    }
    if(n<2||sum<=0)return result;
    std::sort(values.begin(),values.begin()+n);
    result[0]=1000.0*n/sum;
    result[1]=sum/n;
    result[2]=values[(95*n+99)/100-1];
    return result;
}
}
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_dev_skylands_nativeapp_SkylandsActivity_nativeFrameStats(JNIEnv* env,jclass){
    auto values=skylands_frame_stats::Snapshot();
    auto out=env->NewDoubleArray(static_cast<jsize>(values.size()));
    if(out)env->SetDoubleArrayRegion(out,0,static_cast<jsize>(values.size()),values.data());
    return out;
}
