#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
from pathlib import Path
import sys

root=Path(sys.argv[1])
source=Path(__file__).with_name("runtime")/"android_touch_input.inc"
p=root/"src/input/input_system.cpp"
s=p.read_text()
anchor='REXCVAR_DEFINE_STRING(input_backend,'
assert s.count(anchor)==1, "Pinned SDK input source changed"
s=s.replace(anchor,'#if defined(__ANDROID__)\n#include "skylands_android_touch.inc"\n#endif\n\n'+anchor)
anchor='    // MnK driver (keyboard/mouse -> controller emulation)'
assert s.count(anchor)==1
s=s.replace(anchor,'#if defined(__ANDROID__)\n    auto touch_driver=std::make_unique<skylands_touch::TouchInputDriver>();\n    if(touch_driver->Setup()==X_STATUS_SUCCESS)input->AddDriver(std::move(touch_driver));\n#endif\n\n'+anchor)
(p.parent/"skylands_android_touch.inc").write_text(source.read_text())
p.write_text(s)
