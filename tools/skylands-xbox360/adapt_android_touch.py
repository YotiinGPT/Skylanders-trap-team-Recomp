#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Expose touchscreen through the SDL driver used by Trap Team's portal factory.

Do not register only in CreateDefaultInputSystem: the title injects its own
CreatePortalMenuInputSystem and wraps SDLInputDriver. This patch keeps the title
binary ABI and physical SDL pads unchanged, including portal-menu routing.
"""
from pathlib import Path
import sys

root=Path(sys.argv[1])
source=Path(__file__).with_name("runtime")/"android_touch_input.inc"
p=root/"src/input/sdl/sdl_input_driver.cpp"
s=p.read_text()
def once(old,new):
    global s
    assert s.count(old)==1, "Pinned SDL input source changed: "+old
    s=s.replace(old,new)
once('REXCVAR_DEFINE_STRING(hid_mappings_file,',
     '#if defined(__ANDROID__)\n#include "skylands_android_touch.inc"\n#endif\n\nREXCVAR_DEFINE_STRING(hid_mappings_file,')
once('void SDLInputDriver::EnumerateDevices(std::vector<DeviceInfo>& out) {',
     '''void SDLInputDriver::EnumerateDevices(std::vector<DeviceInfo>& out) {
#if defined(__ANDROID__)
  skylands_touch::Device().EnumerateDevices(out);
#endif''')
for signature, call in [
    ('X_RESULT SDLInputDriver::GetDeviceCapabilities(DeviceId id, uint32_t flags,\n                                               X_INPUT_CAPABILITIES* out_caps) {',
     'return skylands_touch::Device().GetDeviceCapabilities(id, flags, out_caps);'),
    ('X_RESULT SDLInputDriver::GetDeviceState(DeviceId id, X_INPUT_STATE* out_state) {',
     'auto result = skylands_touch::Device().GetDeviceState(id, out_state);\n    if (out_state && result == X_ERROR_SUCCESS && !is_active()) out_state->gamepad = {};\n    return result;'),
    ('X_RESULT SDLInputDriver::SetDeviceVibration(DeviceId id, X_INPUT_VIBRATION* vibration) {',
     'return skylands_touch::Device().SetDeviceVibration(id, vibration);'),
    ('X_RESULT SDLInputDriver::GetDeviceKeystroke(DeviceId id, uint32_t flags,\n                                            X_INPUT_KEYSTROKE* out_keystroke) {',
     'return skylands_touch::Device().GetDeviceKeystroke(id, flags, out_keystroke);'),
]:
    once(signature,signature+'\n#if defined(__ANDROID__)\n  if (id == skylands_touch::kTouchDevice) {\n    '+call+'\n  }\n#endif')
(p.parent/"skylands_android_touch.inc").write_text(source.read_text())
p.write_text(s)
