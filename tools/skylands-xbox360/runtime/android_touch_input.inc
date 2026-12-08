// SPDX-License-Identifier: MIT
// Android touchscreen as a synthetic player-zero XInput source.
// Included by the pinned SDK input_system.cpp only on Android.
#include <jni.h>
#include <atomic>
#include <chrono>
#include <android/log.h>
#include <mutex>
#include <deque>
#include <array>
#include <cstring>
#include <rex/ui/virtual_key.h>

namespace rex::input {
namespace skylands_touch {
constexpr DeviceId kTouchDevice=static_cast<DeviceId>(0x534b5900);
struct TouchState {
  std::mutex mutex;
  bool enabled=false;
  X_INPUT_STATE state{};
  uint32_t packet=0;
  std::chrono::steady_clock::time_point guide_until{};
  std::deque<X_INPUT_KEYSTROKE> events;
};
// The Android game process owns this state; avoid destroying its mutex while JNI callbacks may still arrive.
TouchState& Shared() { static auto* value = new TouchState; return *value; }
constexpr std::array<std::pair<uint16_t,ui::VirtualKey>,14> kKeys{{
  {X_INPUT_GAMEPAD_A,ui::VirtualKey::kXInputPadA},
  {X_INPUT_GAMEPAD_B,ui::VirtualKey::kXInputPadB},
  {X_INPUT_GAMEPAD_X,ui::VirtualKey::kXInputPadX},
  {X_INPUT_GAMEPAD_Y,ui::VirtualKey::kXInputPadY},
  {X_INPUT_GAMEPAD_START,ui::VirtualKey::kXInputPadStart},
  {X_INPUT_GAMEPAD_BACK,ui::VirtualKey::kXInputPadBack},
  {X_INPUT_GAMEPAD_DPAD_UP,ui::VirtualKey::kXInputPadDpadUp},
  {X_INPUT_GAMEPAD_DPAD_DOWN,ui::VirtualKey::kXInputPadDpadDown},
  {X_INPUT_GAMEPAD_DPAD_LEFT,ui::VirtualKey::kXInputPadDpadLeft},
  {X_INPUT_GAMEPAD_DPAD_RIGHT,ui::VirtualKey::kXInputPadDpadRight},
  {X_INPUT_GAMEPAD_LEFT_SHOULDER,ui::VirtualKey::kXInputPadLShoulder},
  {X_INPUT_GAMEPAD_RIGHT_SHOULDER,ui::VirtualKey::kXInputPadRShoulder},
  {X_INPUT_GAMEPAD_LEFT_THUMB,ui::VirtualKey::kXInputPadLThumbPress},
  {X_INPUT_GAMEPAD_RIGHT_THUMB,ui::VirtualKey::kXInputPadRThumbPress},
}};
void Update(bool enabled,int buttons,int lt,int rt,int lx,int ly,int rx,int ry) {
  static std::atomic<bool> first_press{false};
  if (enabled && (buttons || lt || rt || lx || ly || rx || ry) && !first_press.exchange(true))
    __android_log_print(ANDROID_LOG_INFO,"Skylands","Touch: first non-neutral JNI input received");
  auto& s=Shared();std::lock_guard lock(s.mutex);
  X_INPUT_GAMEPAD next{};
  if(enabled) {
    next.buttons=static_cast<uint16_t>(buttons&0xf7ff);
    if ((buttons & X_INPUT_GAMEPAD_GUIDE) && !(static_cast<uint16_t>(s.state.gamepad.buttons) & X_INPUT_GAMEPAD_GUIDE))
      s.guide_until=std::chrono::steady_clock::now()+std::chrono::milliseconds(180);
    next.left_trigger=static_cast<uint8_t>(std::clamp(lt,0,255));
    next.right_trigger=static_cast<uint8_t>(std::clamp(rt,0,255));
    next.thumb_lx=static_cast<int16_t>(std::clamp(lx,-32767,32767));
    next.thumb_ly=static_cast<int16_t>(std::clamp(ly,-32767,32767));
    next.thumb_rx=static_cast<int16_t>(std::clamp(rx,-32767,32767));
    next.thumb_ry=static_cast<int16_t>(std::clamp(ry,-32767,32767));
  }
  if(!enabled) s.guide_until={};
  if(!enabled || !s.enabled) s.events.clear();
  else {
    const auto before=static_cast<uint16_t>(s.state.gamepad.buttons);
    const auto after=static_cast<uint16_t>(next.buttons);
    for(auto [bit,key]:kKeys) if((before^after)&bit) {
      X_INPUT_KEYSTROKE event{};
      event.virtual_key=static_cast<uint16_t>(key);
      event.flags=(after&bit)?X_INPUT_KEYSTROKE_KEYDOWN:X_INPUT_KEYSTROKE_KEYUP;
      if(s.events.size()>=64)s.events.pop_front();
      s.events.push_back(event);
    }
  }
  if(s.enabled!=enabled||std::memcmp(&next,&s.state.gamepad,sizeof(next))!=0)++s.packet;
  s.enabled=enabled;s.state.gamepad=next;s.state.packet_number=s.packet;
}
class TouchInputDriver final:public InputDriver {
 public:
  TouchInputDriver():InputDriver(nullptr,0){}
  X_STATUS Setup() override {return X_STATUS_SUCCESS;}
  void EnumerateDevices(std::vector<DeviceInfo>& out) override {
    auto& s=Shared();std::lock_guard lock(s.mutex);if(!s.enabled)return;
    DeviceInfo info;info.id=kTouchDevice;info.name="Skylands Touch";info.synthetic=true;out.push_back(info);
  }
  X_RESULT GetDeviceState(DeviceId id,X_INPUT_STATE* out) override {
    auto& s=Shared();std::lock_guard lock(s.mutex);
    if(id!=kTouchDevice||!s.enabled)return X_ERROR_DEVICE_NOT_CONNECTED;
    if(out){*out=s.state;
      if(std::chrono::steady_clock::now()<s.guide_until) out->gamepad.buttons=static_cast<uint16_t>(out->gamepad.buttons)|X_INPUT_GAMEPAD_GUIDE;
      if(!is_active())out->gamepad={};
      static std::atomic<bool> first_poll{false};
      if (static_cast<uint16_t>(out->gamepad.buttons) && !first_poll.exchange(true))
        __android_log_print(ANDROID_LOG_INFO,"Skylands","Touch: first non-neutral state consumed by SDL input path");
    }
    return X_ERROR_SUCCESS;
  }
  X_RESULT GetDeviceCapabilities(DeviceId id,uint32_t,X_INPUT_CAPABILITIES* out) override {
    auto& s=Shared();std::lock_guard lock(s.mutex);
    if(id!=kTouchDevice||!s.enabled)return X_ERROR_DEVICE_NOT_CONNECTED;
    if(out){*out={};out->type=1;out->sub_type=1;out->gamepad.buttons=0xf7ff;
      out->gamepad.left_trigger=out->gamepad.right_trigger=255;
      out->gamepad.thumb_lx=out->gamepad.thumb_ly=out->gamepad.thumb_rx=out->gamepad.thumb_ry=32767;}
    return X_ERROR_SUCCESS;
  }
  X_RESULT SetDeviceVibration(DeviceId id,X_INPUT_VIBRATION*) override {
    return id==kTouchDevice?X_ERROR_SUCCESS:X_ERROR_DEVICE_NOT_CONNECTED;
  }
  X_RESULT GetDeviceKeystroke(DeviceId id,uint32_t,X_INPUT_KEYSTROKE* out) override {
    auto& s=Shared();std::lock_guard lock(s.mutex);
    if(id!=kTouchDevice||!s.enabled)return X_ERROR_DEVICE_NOT_CONNECTED;
    if(!is_active())s.events.clear();
    if(s.events.empty())return X_ERROR_EMPTY;
    if(out)*out=s.events.front();s.events.pop_front();return X_ERROR_SUCCESS;
  }
};
// Same synthetic device is exposed through SDLInputDriver, so the title's
// existing portal wrapper observes presses and retains player-zero assignment.
TouchInputDriver& Device() { static auto* driver=new TouchInputDriver; return *driver; }
}
}
extern "C" JNIEXPORT void JNICALL Java_dev_skylands_nativeapp_SkylandsActivity_nativeTouchState(
    JNIEnv*,jclass,jboolean enabled,jint buttons,jint lt,jint rt,jint lx,jint ly,jint rx,jint ry) {
  rex::input::skylands_touch::Update(enabled==JNI_TRUE,buttons,lt,rt,lx,ly,rx,ry);
}
