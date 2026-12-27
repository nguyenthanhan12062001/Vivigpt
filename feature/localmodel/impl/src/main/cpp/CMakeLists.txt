cmake_minimum_required(VERSION 3.22.1)
project(vivi_local LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(VIVI_BUILD_LLAMA "Fetch and compile llama.cpp + optional Vulkan backend (requires NDK & glslc)" OFF)

# Cloud build environments without NDK/CMake/glslc keep externalNativeBuild disabled.
# When built locally with Android NDK, VIVI_BUILD_LLAMA=OFF produces the clean ABI-safe stub.
if(NOT VIVI_BUILD_LLAMA)
    add_library(vivi_local SHARED local_bridge_stub.cpp)
    if(ANDROID)
        target_link_libraries(vivi_local PRIVATE log)
        target_link_options(vivi_local PRIVATE "-Wl,-z,max-page-size=16384")
    endif()
    return()
endif()

if(ANDROID AND NOT ANDROID_ABI STREQUAL "arm64-v8a" AND NOT ANDROID_ABI STREQUAL "x86_64")
    add_library(vivi_local SHARED local_bridge_stub.cpp)
    target_link_libraries(vivi_local PRIVATE log)
    target_link_options(vivi_local PRIVATE "-Wl,-z,max-page-size=16384")
    return()
endif()

include(FetchContent)
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON ON CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)

if(ANDROID AND ANDROID_ABI STREQUAL "arm64-v8a")
    set(GGML_CPU_KLEIDIAI ON CACHE BOOL "" FORCE)
else()
    set(GGML_CPU_KLEIDIAI OFF CACHE BOOL "" FORCE)
endif()

find_program(HOST_GLSLC glslc NO_CMAKE_FIND_ROOT_PATH)
if(ANDROID AND HOST_GLSLC)
    FetchContent_Declare(vulkan_headers
        URL https://codeload.github.com/KhronosGroup/Vulkan-Headers/tar.gz/v1.4.363
        URL_HASH SHA256=cbaf687d3c59b9666fe080e7f8396b6b4f4d344a768ee6b337c59852f4526b68)
    FetchContent_Declare(spirv_headers
        URL https://codeload.github.com/KhronosGroup/SPIRV-Headers/tar.gz/vulkan-sdk-1.4.341.0
        URL_HASH SHA256=cab0a654c4917e16367483296b44cdb1d614e3120c721beafcd37e3a8580486c)
    FetchContent_MakeAvailable(vulkan_headers spirv_headers)
    set(Vulkan_INCLUDE_DIR "${vulkan_headers_SOURCE_DIR}/include" CACHE PATH "" FORCE)
    find_library(ANDROID_VULKAN_LIBRARY vulkan REQUIRED)
    set(Vulkan_LIBRARY "${ANDROID_VULKAN_LIBRARY}" CACHE FILEPATH "" FORCE)
    set(Vulkan_GLSLC_EXECUTABLE "${HOST_GLSLC}" CACHE FILEPATH "" FORCE)
    file(MAKE_DIRECTORY "${CMAKE_BINARY_DIR}/spirv-config")
    file(WRITE "${CMAKE_BINARY_DIR}/spirv-config/SPIRV-HeadersConfig.cmake" "set(SPIRV-Headers_FOUND TRUE)\n")
    set(SPIRV-Headers_DIR "${CMAKE_BINARY_DIR}/spirv-config")
    include_directories("${spirv_headers_SOURCE_DIR}/include")
    set(GGML_VULKAN ON CACHE BOOL "" FORCE)
endif()

set(LLAMA_REVISION 19cce6919992fdffd92e0ac152caaf1e2b8f254e)
FetchContent_Declare(llama
    BINARY_DIR "${CMAKE_BINARY_DIR}/llama-${LLAMA_REVISION}"
    URL https://codeload.github.com/ggml-org/llama.cpp/tar.gz/19cce6919992fdffd92e0ac152caaf1e2b8f254e
    URL_HASH SHA256=e16c6d1076af7a2bdb351e22176dd4b302f244ac4c3822604e2ec64a8a783d44
)
FetchContent_MakeAvailable(llama)

if(TARGET ggml-vulkan)
    target_link_options(ggml-vulkan PRIVATE "-Wl,-soname,libggml-vulkan.so" "-Wl,-z,max-page-size=16384")
endif()

add_library(vivi_local SHARED local_bridge_stub.cpp)
target_link_libraries(vivi_local PRIVATE llama llama-common)
if(ANDROID)
    target_link_libraries(vivi_local PRIVATE android log)
endif()
target_link_options(vivi_local PRIVATE "-Wl,-z,max-page-size=16384")
