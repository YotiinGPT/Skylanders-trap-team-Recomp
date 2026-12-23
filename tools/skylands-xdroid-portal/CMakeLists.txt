cmake_minimum_required(VERSION 3.22)
project(SkylandsXDroidPortal LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if(NOT EXISTS "\${PORTAL_ROOT}/src/portal/software/software_portal.cpp")
  message(FATAL_ERROR "Pass the pinned skylanders-portal checkout as PORTAL_ROOT")
endif()
add_library(skylands-portal STATIC
  "\${PORTAL_ROOT}/src/portal/software/software_portal.cpp"
  "\${PORTAL_ROOT}/src/portal/xam_bridge.cpp"
  "\${PORTAL_ROOT}/src/portal/xbox_frame.cpp"
  "\${PORTAL_ROOT}/src/portal/g726.cpp"
  "\${PORTAL_ROOT}/src/portal/audio.cpp"
  "\${PORTAL_ROOT}/src/portal/figure_file.cpp"
  figure_store.cpp
  portal_boundary.cpp)
target_include_directories(skylands-portal PUBLIC "\${PORTAL_ROOT}/src" "\${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_features(skylands-portal PUBLIC cxx_std_23)
# Link-check ELF, not a standalone game library or APK.
add_library(skylands-portal-linkcheck SHARED linkcheck.cpp)
target_link_libraries(skylands-portal-linkcheck PRIVATE skylands-portal)
if(ANDROID)
  target_link_options(skylands-portal-linkcheck PRIVATE -Wl,--no-undefined -Wl,-z,max-page-size=16384)
else()
  find_package(Threads REQUIRED)
  target_link_libraries(skylands-portal PUBLIC Threads::Threads)
  enable_testing()
  foreach(t software_portal_test xam_bridge_test figure_file_test)
    add_executable(\${t} "\${PORTAL_ROOT}/tests/\${t}.cpp")
    target_include_directories(\${t} PRIVATE "\${PORTAL_ROOT}/tests")
    target_link_libraries(\${t} PRIVATE skylands-portal)
    add_test(NAME \${t} COMMAND \${t})
  endforeach()
  add_executable(portal-boundary-test boundary_test.cpp)
  target_link_libraries(portal-boundary-test PRIVATE skylands-portal)
  add_test(NAME portal-boundary-test COMMAND portal-boundary-test)
  add_executable(portal-figure-store-test figure_store_test.cpp)
  target_link_libraries(portal-figure-store-test PRIVATE skylands-portal)
  add_test(NAME portal-figure-store-test COMMAND portal-figure-store-test)
endif()
