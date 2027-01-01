cmake_minimum_required(VERSION 3.22.1)
project(voiceeasy_tinyasr C)

set(TINYASR_INCLUDE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/include")
set(TINYASR_PREBUILT_LIB "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}/libtinyasr.a")

if(NOT EXISTS "${TINYASR_PREBUILT_LIB}")
    message(FATAL_ERROR "Missing prebuilt TinyASR static library: ${TINYASR_PREBUILT_LIB}. Build libtinyasr.a with Rust for ${ANDROID_ABI} first.")
endif()

add_library(tinyasr STATIC IMPORTED)
set_target_properties(tinyasr PROPERTIES
    IMPORTED_LOCATION "${TINYASR_PREBUILT_LIB}"
    INTERFACE_INCLUDE_DIRECTORIES "${TINYASR_INCLUDE_DIR}"
)

add_library(voiceeasy_tinyasr SHARED
    jni/tinyasr_jni.c
)

target_include_directories(voiceeasy_tinyasr PRIVATE
    "${TINYASR_INCLUDE_DIR}"
)

target_compile_options(voiceeasy_tinyasr PRIVATE
    -O3
    -Wall
    -Wextra
    -Wno-unused-parameter
    -D_GNU_SOURCE
)

# Link Rust staticlib + Android system libs required by Rust std on Android.
target_link_libraries(voiceeasy_tinyasr
    tinyasr
    log
    android
    m
    dl
    c
)

# Ensure 16 KB page-size alignment compatibility on Android 15+ devices.
target_link_options(voiceeasy_tinyasr PRIVATE
    "-Wl,-z,max-page-size=16384"
)
