# SPDX-License-Identifier: MIT
cmake_minimum_required(VERSION 3.25)
project(skylands_xbox_runtime LANGUAGES C CXX ASM)
set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED YES)
if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a")
  message(FATAL_ERROR "The runtime integration target requires Android arm64-v8a")
endif()
# The integration test uses the pinned virtual portal core. The game keeps
# its upstream InstallPortal handler and its full overlay target.
set(SKYLANDERS_PORTAL_TESTS OFF CACHE BOOL "")
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
add_subdirectory("${REXSDK_DIR}" sdk EXCLUDE_FROM_ALL)
add_subdirectory("${PORTAL_DIR}" portal EXCLUDE_FROM_ALL)
add_executable(skylands-runtime-check runtime_check.cpp)
target_link_libraries(skylands-runtime-check PRIVATE rex::runtime skylanders_portal_core)
add_dependencies(skylands-runtime-check rexgpu-xenos)

# Exercise the full production portal / overlay link, not only the core.
# No game code or APK is included in this test library.
add_library(skylands-portal-link-check SHARED portal_link_check.cpp)
target_link_libraries(skylands-portal-link-check PRIVATE skylanders_portal_rex skylanders_alchemy)
target_link_options(skylands-portal-link-check PRIVATE "-Wl,--no-undefined")
add_dependencies(skylands-runtime-check skylands-portal-link-check)
