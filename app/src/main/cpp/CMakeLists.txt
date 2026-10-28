cmake_minimum_required(VERSION 3.22.1)

project("mnn_corner_jni")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Configure MNN for minimal footprint CPU runtime
set(MNN_BUILD_SHARED_LIBS OFF CACHE BOOL "MNN build shared or static lib" FORCE)
set(MNN_BUILD_TRAIN OFF CACHE BOOL "Build MNN's training framework" FORCE)
set(MNN_BUILD_TOOLS OFF CACHE BOOL "Build tools or not" FORCE)
set(MNN_BUILD_DEMO OFF CACHE BOOL "Build demo/test or not" FORCE)
set(MNN_BUILD_TEST OFF CACHE BOOL "Build tests or not" FORCE)
set(MNN_BUILD_CONVERTER OFF CACHE BOOL "Build converter or not" FORCE)
set(MNN_BUILD_QUANTOFF OFF CACHE BOOL "Build quant tool or not" FORCE)
set(MNN_EVALUATION OFF CACHE BOOL "Build evaluation tool or not" FORCE)
set(MNN_OPENCL OFF CACHE BOOL "Build OpenCL or not" FORCE)
set(MNN_VULKAN OFF CACHE BOOL "Build Vulkan or not" FORCE)
set(MNN_OPENGL OFF CACHE BOOL "Build OpenGL or not" FORCE)
set(MNN_ARM82 ON CACHE BOOL "Enable ARM82 assembly" FORCE)
set(MNN_USE_THREAD_POOL ON CACHE BOOL "Use thread pool" FORCE)

add_subdirectory(MNN)

add_library(mnn_corner_jni SHARED
    mnn_corner_jni.cpp
)

target_include_directories(mnn_corner_jni PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/MNN/include
)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(mnn_corner_jni
    MNN
    ${log-lib}
    ${jnigraphics-lib}
)

target_compile_definitions(mnn_corner_jni PRIVATE HAVE_MNN=1)
