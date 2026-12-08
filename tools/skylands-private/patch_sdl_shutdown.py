#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Apply only to a private copy of pinned SDL Android Java sources."""
import sys
from pathlib import Path
p=Path(sys.argv[1])/"org/libsdl/app/SDLActivity.java"
s=p.read_text()
start=s.index("    protected void onDestroy() {")
end=s.index("\n    @Override",start)
old=s[start:end]
assert old.count("SDLActivity.nativeQuit();")==1
assert old.count("SDLActivity.mSDLThread.join(1000);")==1
assert old.count("SDLAudioManager.release(this);")==1
new="""    protected void onDestroy() {
        Log.v(TAG, "onDestroy() — Skylands guarded teardown");

        if (!SDLActivity.mBrokenLibraries) {
            Thread gameThread = SDLActivity.mSDLThread;
            if (gameThread != null && gameThread.isAlive()) {
                SDLActivity.nativeSendQuit();
                try {
                    gameThread.join(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (gameThread.isAlive()) {
                    // The isolated :game process watchdog handles the timeout.
                    // Never destroy SDL native synchronization objects under a live game thread.
                    Log.e(TAG, "Skylands: SDL thread still active; deferring nativeQuit and device release");
                    super.onDestroy();
                    return;
                }
            }
        }
        if (mHIDDeviceManager != null) {
            HIDDeviceManager.release(mHIDDeviceManager);
            mHIDDeviceManager = null;
        }
        SDLAudioManager.release(this);
        if (!SDLActivity.mBrokenLibraries) SDLActivity.nativeQuit();
        super.onDestroy();
    }
"""
p.write_text(s[:start]+new+s[end:])
print("SDL Android: protected nativeQuit against live SDLMain")
