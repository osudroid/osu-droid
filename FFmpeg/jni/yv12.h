#pragma once

#include <android/native_window.h>

#include "ffmpeg.h"

namespace ffmpeg {

// Copies a planar 4:2:0 frame into a locked ANativeWindow buffer of format YV12. The frame must be
// AV_PIX_FMT_YUV420P or AV_PIX_FMT_YUVJ420P. Returns true on success.
//
// This is a pure function.
bool copyFrameToYv12(const AVFrame& frame, ANativeWindow_Buffer& buffer);

} // namespace ffmpeg
