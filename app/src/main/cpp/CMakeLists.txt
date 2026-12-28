cmake_minimum_required(VERSION 3.22.1)

project(dsvpn_charm C)

set(CMAKE_C_STANDARD 99)

add_library(dsvpn_charm SHARED
        charm.c
        charm_jni.c)

target_compile_options(dsvpn_charm PRIVATE
        -O3
        -fvisibility=hidden
        -Wall
        -Wextra)

# NEON is baseline on arm64-v8a; charm.c picks it up via __aarch64__. On
# armeabi-v7a it has to be asked for explicitly, otherwise the scalar path
# is used (correct, just slower).
if (ANDROID_ABI STREQUAL "armeabi-v7a")
    target_compile_options(dsvpn_charm PRIVATE -mfpu=neon)
endif ()

find_library(log-lib log)
target_link_libraries(dsvpn_charm ${log-lib})
