#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Skylands Android performance adaptations for the pinned SDK.
No changes to guest binaries, C++ class layouts, clock rates or thermal limits.
"""
from pathlib import Path
import sys

root=Path(sys.argv[1])
def edit(rel, pairs):
    p=root/rel
    s=p.read_text()
    for old,new in pairs:
        if s.count(old)!=1:
            raise RuntimeError("Pinned SDK anchor changed: "+rel+": "+old[:90])
        s=s.replace(old,new)
    p.write_text(s)

# Independent implementation based on the existing SDK pool/fence contract.
# Inspired by the DS2 port's measured free-page budget. Keep the first page,
# leave submitted pages untouched, and confirm completion before each deletion.
edit("src/ui/graphics_upload_buffer_pool.cpp",[
    ('#include <rex/assert.h>', '#include <rex/assert.h>\n#if defined(__ANDROID__)\n#include <rex/cvar.h>\nREXCVAR_DEFINE_INT32(skylands_upload_free_mb, 0, "GPU",\n    "Limit retained completed upload pages per pool (0: unlimited)").range(0,64);\n#endif'),
    ('''  if (!submitted_first_) {
    submitted_last_ = nullptr;
  }
}''','''  if (!submitted_first_) {
    submitted_last_ = nullptr;
  }
#if defined(__ANDROID__)
  const auto budget=REXCVAR_GET(skylands_upload_free_mb);
  if (budget>0 && writable_first_ && page_size_) {
    const size_t retained=std::max<size_t>(2,(size_t(budget)*1024*1024)/page_size_);
    size_t count=1;
    Page* keep=writable_first_;
    while (keep->next_ && count<retained) { keep=keep->next_; ++count; }
    // Limit work per reclamation so freeing a loading peak is incremental.
    for (unsigned released=0;released<4 && keep->next_;++released) {
      Page* victim=keep->next_;
      if (victim->last_submission_index_>completed_submission_index) break;
      keep->next_=victim->next_;
      if (writable_last_==victim) writable_last_=keep;
      delete victim;
    }
  }
#endif
}'''),
])

# Native guest frame telemetry.
p=root/"src/kernel/xboxkrnl/xboxkrnl_video.cpp"
(p.parent/"skylands_frame_stats.inc").write_text((Path(__file__).parent/"runtime/skylands_frame_stats.inc").read_text())
edit("src/kernel/xboxkrnl/xboxkrnl_video.cpp",[
    ('#include <rex/platform.h>', '#if defined(__ANDROID__)\n#include "skylands_frame_stats.inc"\n#endif\n\n#include <rex/platform.h>'),
    ('  ThrottleGuestTickRate();\n}', '  ThrottleGuestTickRate();\n#if defined(__ANDROID__)\n  skylands_frame_stats::Record();\n#endif\n}'),
])

# Separate Android background reason from the existing portal/menu hold.
# GuestFramesHeld() keeps its original meaning for callers of the menu API.
edit("src/system/frame_gate.cpp",[
    ('#include <atomic>', '#include <atomic>\n#if defined(__ANDROID__)\n#include <jni.h>\n#endif'),
    ('std::atomic<bool> g_held{false};','std::atomic<bool> g_held{false};\n#if defined(__ANDROID__)\nstd::atomic<bool> g_android_held{false};\n#endif'),
    ('void WaitWhileGuestFramesHeld() {\n  if (!g_held) return;', '''#if defined(__ANDROID__)
void SetAndroidFramesHeld(bool held) {
  { std::lock_guard lock(g_mutex); g_android_held.store(held,std::memory_order_release); }
  if (!held) g_released.notify_all();
}
#endif

static bool AnyHold() {
#if defined(__ANDROID__)
  return g_held.load() || g_android_held.load();
#else
  return g_held.load();
#endif
}

void WaitWhileGuestFramesHeld() {
  if (!AnyHold()) return;'''),
    ('while (g_held) g_released.wait_for','while (AnyHold()) g_released.wait_for'),
    ('}  // namespace rex::system','''}  // namespace rex::system
#if defined(__ANDROID__)
extern "C" JNIEXPORT void JNICALL
Java_dev_skylands_nativeapp_SkylandsActivity_nativeBackgroundHold(JNIEnv*,jclass,jboolean held){
  rex::system::SetAndroidFramesHeld(held==JNI_TRUE);
}
#endif''')
])

# Add phase markers around existing exit operations, rather than bypassing
# saves or shader flush. The Activity's isolated-process timeout remains.
edit("src/ui/rex_app.cpp",[
    ('void ReXApp::OnClosing(ui::UIEvent& e) {\n  (void)e;\n  REXLOG_INFO("Window closing, shutting down...");','void ReXApp::OnClosing(ui::UIEvent& e) {\n  (void)e;\n  REXLOG_INFO("Window closing, shutting down...");\n#if defined(__ANDROID__)\n  REXLOG_INFO("Skylands shutdown: begin");\n#endif'),
    ('''  if (runtime_ && runtime_->kernel_state()) {
    runtime_->kernel_state()->TerminateTitle();
  }
  if (runtime_ && runtime_->graphics_system()) {
    runtime_->graphics_system()->FlushShaderStorage();
  }
  // Hard-exit''','''  if (runtime_ && runtime_->kernel_state()) {
    REXLOG_INFO("Skylands shutdown: terminating title");
    runtime_->kernel_state()->TerminateTitle();
    REXLOG_INFO("Skylands shutdown: title terminated");
  }
  if (runtime_ && runtime_->graphics_system()) {
    REXLOG_INFO("Skylands shutdown: flushing shaders");
    runtime_->graphics_system()->FlushShaderStorage();
    REXLOG_INFO("Skylands shutdown: shader flush complete");
  }
  // Hard-exit'''),
])


# Android Vulkan WSI lifetime. SDL clears the window property before releasing
# its ANativeWindow reference in onNativeSurfaceDestroyed. Acquire our own
# reference while the property lock is held; only release after presenter detach.
edit("include/rex/ui/surface_android.h", [
    ("  // \x60window\x60 is borrowed: SDL3 owns the ANativeWindow and the SDL_Window.",
     "  // Own an additional ANativeWindow reference acquired by WindowSDL."),
    ("      : sdl_window_(sdl_window), window_(window) {}",
     "      : sdl_window_(sdl_window), window_(window) {}\n  ~AndroidNativeWindowSurface() override;"),
])
edit("src/ui/surface_android.cpp", [
    ("#include <SDL3/SDL_video.h>",
     "#include <SDL3/SDL_video.h>\n#include <android/native_window.h>"),
    ("bool AndroidNativeWindowSurface::GetSizeImpl(uint32_t& width_out, uint32_t& height_out) const {",
     """AndroidNativeWindowSurface::~AndroidNativeWindowSurface() {
  if (window_) ANativeWindow_release(window_);
}

bool AndroidNativeWindowSurface::GetSizeImpl(uint32_t& width_out, uint32_t& height_out) const {
  // A retained window may be alive but no longer presentable. Do not recreate
  // a swapchain using the window of a destroyed/replaced Android Surface.
  const auto props = SDL_GetWindowProperties(sdl_window_);
  if (SDL_GetPointerProperty(props, SDL_PROP_WINDOW_ANDROID_WINDOW_POINTER, nullptr) != window_) {
    return false;
  }"""),
])
edit("src/ui/window_sdl.cpp", [
    ("#elif REX_PLATFORM_ANDROID\n#include <rex/ui/surface_android.h>",
     "#elif REX_PLATFORM_ANDROID\n#include <android/native_window.h>\n#include <rex/ui/surface_android.h>"),
    ("""    auto* native_window = static_cast<ANativeWindow*>(SDL_GetPointerProperty(
        SDL_GetWindowProperties(sdl_window_), SDL_PROP_WINDOW_ANDROID_WINDOW_POINTER, nullptr));
    if (native_window) {
      return std::make_unique<AndroidNativeWindowSurface>(sdl_window_, native_window);
    }""",
     """    const auto props = SDL_GetWindowProperties(sdl_window_);
    if (!SDL_LockProperties(props)) return nullptr;
    auto* native_window = static_cast<ANativeWindow*>(SDL_GetPointerProperty(
        props, SDL_PROP_WINDOW_ANDROID_WINDOW_POINTER, nullptr));
    if (native_window) ANativeWindow_acquire(native_window);
    SDL_UnlockProperties(props);
    if (native_window) {
      return std::make_unique<AndroidNativeWindowSurface>(sdl_window_, native_window);
    }"""),
    ("""    case SDL_EVENT_WINDOW_EXPOSED:
      // The platform cannot retain the previous image; force the paint.""",
     """    case SDL_EVENT_WINDOW_EXPOSED:
#if REX_PLATFORM_ANDROID
      // A resumed Android activity may have a new native surface.
      if (!HasSurface()) OnSurfaceChanged(true);
#endif
      // The platform cannot retain the previous image; force the paint."""),
    ("""    case SDL_EVENT_WINDOW_RESTORED:
      OnRestored(destruction_receiver);""",
     """    case SDL_EVENT_WINDOW_RESTORED:
#if REX_PLATFORM_ANDROID
      OnSurfaceChanged(true);
#endif
      OnRestored(destruction_receiver);"""),
])
# Log precise VkResult instead of treating all errors as indistinguishable.
edit("src/ui/vulkan/vulkan_presenter.cpp", [
    ("""  if (ifn.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physical_device, surface,
                                                    &surface_capabilities) != VK_SUCCESS) {
    REXLOG_ERROR("VulkanPresenter: Failed to get Vulkan surface capabilities");""",
     """  const VkResult capabilities_result = ifn.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(
      physical_device, surface, &surface_capabilities);
  if (capabilities_result != VK_SUCCESS) {
    REXLOG_ERROR("VulkanPresenter: Failed to get Vulkan surface capabilities (VkResult {})",
                 static_cast<int>(capabilities_result));"""),
])
# Explicit app close requests should not impersonate Android lifecycle DESTROY.
# Use SDL's thread-safe event queue, and process quit on the owning UI loop.
edit("src/ui/windowed_app_context_sdl.cpp", [
    ("#include <SDL3/SDL.h>", """#include <SDL3/SDL.h>
#if defined(__ANDROID__)
#include <jni.h>
extern "C" JNIEXPORT jboolean JNICALL
Java_dev_skylands_nativeapp_SkylandsActivity_nativeRequestGameClose(JNIEnv*, jclass) {
  SDL_Event event{};
  event.type = SDL_EVENT_QUIT;
  return SDL_PushEvent(&event) ? JNI_TRUE : JNI_FALSE;
}
#endif"""),
    ("""  if (event->type == SDL_EVENT_QUIT && SDL_IsMainThread() && context->IsInUIThread()) {""",
     """#if defined(__ANDROID__)
  // The synchronous Cocoa hook is unnecessary on Android and may run inside
  // SDL lifecycle pumping. Let the owning loop consume the queued quit.
  (void)context;
  (void)event;
  return true;
#else
  if (event->type == SDL_EVENT_QUIT && SDL_IsMainThread() && context->IsInUIThread()) {"""),
    ("""    context->ProcessQuitRequest();
  }
  return true;
}""",
     """    context->ProcessQuitRequest();
  }
  return true;
#endif
}"""),
])
# The storage writer used to sleep after consuming a flush flag and before
# performing fflush. If no new work arrived the requested flush stayed pending.
edit("src/graphics/vulkan/pipeline_cache.cpp", [
    ("""      if (!shader && !write_pipeline) {
        storage_write_request_cond_.wait(lock);
        continue;
      }""",
     """      if (!shader && !write_pipeline) {
        if (!flush_shaders && !flush_pipelines) {
          storage_write_request_cond_.wait(lock);
        }
        continue;
      }"""),
    ("  // Translate shader modifications needed for stored pipelines.",
     """#if defined(__ANDROID__)
  REXGPU_INFO("Skylands shader preload: {} valid pipeline descriptions, {} translations requested",
              pipeline_stored_descriptions.size(), shader_translations_needed.size());
#endif
  // Translate shader modifications needed for stored pipelines."""),
    ("  // Start the storage writing thread.",
     """#if defined(__ANDROID__)
  // Publish valid headers before starting the writer; preserve normal cache format.
  fflush(shader_storage_file_);
  fflush(pipeline_storage_file_);
#endif
  // Start the storage writing thread."""),
])
