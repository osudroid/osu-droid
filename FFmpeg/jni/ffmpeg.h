// osu!droid ONLY
#pragma once

// The only place FFmpeg headers are included. They have no C++ guards of their own.
//
// FFmpeg macros that expand to C compound literals (av_err2str, AV_TIME_BASE_Q, (AVRational){...}) do not compile as
// C++. Use av_strerror into a buffer, av_get_time_base_q() and av_make_q() instead.
extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libswscale/swscale.h>
#include <libavutil/imgutils.h>
#include <libavutil/pixdesc.h>
}

#include <memory>

namespace ffmpeg {

struct FormatContextDeleter {
    void operator()(AVFormatContext* pContext) const { avformat_close_input(&pContext); }
};

struct CodecContextDeleter {
    void operator()(AVCodecContext* pContext) const { avcodec_free_context(&pContext); }
};

struct FrameDeleter {
    void operator()(AVFrame* pFrame) const { av_frame_free(&pFrame); }
};

struct PacketDeleter {
    void operator()(AVPacket* pPacket) const { av_packet_free(&pPacket); }
};

struct SwsContextDeleter {
    void operator()(SwsContext* pContext) const { sws_freeContext(pContext); }
};

using FormatContextPtr = std::unique_ptr<AVFormatContext, FormatContextDeleter>;
using CodecContextPtr = std::unique_ptr<AVCodecContext, CodecContextDeleter>;
using FramePtr = std::unique_ptr<AVFrame, FrameDeleter>;
using PacketPtr = std::unique_ptr<AVPacket, PacketDeleter>;
using SwsContextPtr = std::unique_ptr<SwsContext, SwsContextDeleter>;

} // namespace ffmpeg
