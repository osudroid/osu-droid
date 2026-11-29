#include "yv12.h"

#include <algorithm>
#include <cstdint>
#include <cstring>

namespace ffmpeg {

namespace {

constexpr int alignTo(int pValue, int pAlignment) {
    return (pValue + pAlignment - 1) & ~(pAlignment - 1);
}

void copyPlane(const uint8_t* pSource, int pSourceStride, uint8_t* pDestination, int pDestinationStride,
        int pWidth, int pHeight) {
    for (int y = 0; y < pHeight; ++y) {
        std::memcpy(pDestination + static_cast<ptrdiff_t>(y) * pDestinationStride,
                pSource + static_cast<ptrdiff_t>(y) * pSourceStride, static_cast<size_t>(pWidth));
    }
}

} // namespace

bool copyFrameToYv12(const AVFrame& frame, ANativeWindow_Buffer& buffer) {
    if (frame.format != AV_PIX_FMT_YUV420P && frame.format != AV_PIX_FMT_YUVJ420P) {
        return false;
    }

    if (buffer.bits == nullptr || buffer.stride <= 0 || buffer.width <= 0 || buffer.height <= 0) {
        return false;
    }

    if (frame.data[0] == nullptr || frame.data[1] == nullptr || frame.data[2] == nullptr) {
        return false;
    }

    auto* destination = static_cast<uint8_t*>(buffer.bits);

    const int yStride = buffer.stride;
    const int chromaStride = alignTo(yStride / 2, 16);

    const int width = std::min(frame.width, buffer.width);

    // Android lays out YV12 for an even height, with c_size = c_stride * height / 2.
    // An odd frame drops its last row, so nothing is written past that layout.
    const int height = std::min(frame.height & ~1, buffer.height & ~1);

    const int chromaWidth = std::min({(frame.width + 1) / 2, (buffer.width + 1) / 2, chromaStride});
    const int chromaHeight = height / 2;

    // YV12: Y, then V, then U.
    uint8_t* yPlane = destination;
    uint8_t* vPlane = yPlane + static_cast<ptrdiff_t>(yStride) * buffer.height;
    uint8_t* uPlane = vPlane + static_cast<ptrdiff_t>(chromaStride) * (buffer.height / 2);

    copyPlane(frame.data[0], frame.linesize[0], yPlane, yStride, width, height);
    copyPlane(frame.data[2], frame.linesize[2], vPlane, chromaStride, chromaWidth, chromaHeight);
    copyPlane(frame.data[1], frame.linesize[1], uPlane, chromaStride, chromaWidth, chromaHeight);

    return true;
}

} // namespace ffmpeg
