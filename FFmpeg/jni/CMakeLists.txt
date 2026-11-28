# osu!droid ONLY
cmake_minimum_required(VERSION 3.18.1)

project(osudroid_ffmpeg_video CXX)

# The FFmpeg libraries are prebuilt (see FFmpeg/scripts). Only the JNI wrapper is compiled here.
foreach (ffmpeg_lib avutil avcodec avformat swscale)
    add_library(${ffmpeg_lib} SHARED IMPORTED)
    set_target_properties(${ffmpeg_lib} PROPERTIES
            IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/../prebuilt/lib/${ANDROID_ABI}/lib${ffmpeg_lib}.so)
endforeach ()

add_library(osudroid_ffmpeg_video SHARED ffmpeg_video_player.cpp)

set_target_properties(osudroid_ffmpeg_video PROPERTIES
        CXX_STANDARD 17
        CXX_STANDARD_REQUIRED ON)

target_include_directories(osudroid_ffmpeg_video PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../prebuilt/include)

# Only JNI functions are exported
target_compile_options(osudroid_ffmpeg_video PRIVATE -fvisibility=hidden -Wall)

# 16 KB page alignment on every ABI (the NDK only defaults to it on the 64-bit ones).
target_link_options(osudroid_ffmpeg_video PRIVATE -Wl,-z,max-page-size=16384)

target_link_libraries(osudroid_ffmpeg_video avformat avcodec swscale avutil android log)
