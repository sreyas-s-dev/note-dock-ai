cmake_minimum_required(VERSION 3.22.1)

project("notedock_vision")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(notedock_vision SHARED
    notedock_jni.cpp
    pipeline/image_preprocess.cpp
    pipeline/contour_quad.cpp
    pipeline/line_fit.cpp
    pipeline/corner_classify.cpp
    pipeline/temporal_filter.cpp
    pipeline/document_detector.cpp
)

target_include_directories(notedock_vision PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/pipeline
)

find_library(log-lib log)

target_link_libraries(notedock_vision
    ${log-lib}
)
