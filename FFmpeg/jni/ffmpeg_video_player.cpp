// osu!droid ONLY
#include <jni.h>

#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#include <atomic>
#include <cerrno>
#include <memory>
#include <new>
#include <string>

#include "ffmpeg.h"

namespace {

constexpr char LOG_TAG[] = "FfmpegVideoPlayer";

constexpr int DECODER_THREAD_COUNT = 2;

// Logs a reason and the FFmpeg error message. Does not log the path of the opened file.
void logError(const char* pReason, int pErrorCode) {
    char message[AV_ERROR_MAX_STRING_SIZE] = {};
    av_strerror(pErrorCode, message, sizeof(message));
    __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "%s: %s", pReason, message);
}

struct ClockSnapshot {
    jlong positionUs = 0;
    jlong timeNs = 0;
    jfloat speed = 1.0f;
    bool isPlaying = false;
};

struct Player {
    ffmpeg::FormatContextPtr format;
    ffmpeg::CodecContextPtr codec;
    int videoStreamIndex = -1;

    std::string containerName;
    std::string codecName;

    // Only stored for now. Decoding consumes them later.
    ANativeWindow* window = nullptr;
    ClockSnapshot clock;
    std::atomic<jlong> seekTargetUs{0};

    Player() = default;
    Player(const Player&) = delete;
    Player& operator=(const Player&) = delete;

    ~Player() {
        if (window != nullptr) {
            ANativeWindow_release(window);
        }
    }
};

Player* fromHandle(jlong pHandle) {
    return reinterpret_cast<Player*>(pHandle);
}

// Returns null on failure. The smart pointers free whatever was allocated.
Player* openPlayer(const char* pPath) {
    AVFormatContext* rawFormat = nullptr;
    int result = avformat_open_input(&rawFormat, pPath, nullptr, nullptr);
    if (result < 0) {
        logError("Cannot open input", result);
        return nullptr;
    }

    auto player = std::make_unique<Player>();
    player->format.reset(rawFormat);

    result = avformat_find_stream_info(player->format.get(), nullptr);
    if (result < 0) {
        logError("Cannot read stream info", result);
        return nullptr;
    }

    const AVCodec* decoder = nullptr;
    const int streamIndex = av_find_best_stream(player->format.get(), AVMEDIA_TYPE_VIDEO, -1, -1, &decoder, 0);
    if (streamIndex < 0) {
        logError("No decodable video stream", streamIndex);
        return nullptr;
    }

    player->codec.reset(avcodec_alloc_context3(decoder));
    if (!player->codec) {
        logError("Cannot allocate codec context", AVERROR(ENOMEM));
        return nullptr;
    }

    result = avcodec_parameters_to_context(player->codec.get(), player->format->streams[streamIndex]->codecpar);
    if (result < 0) {
        logError("Cannot copy codec parameters", result);
        return nullptr;
    }

    player->codec->thread_count = DECODER_THREAD_COUNT;
    player->codec->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;

    result = avcodec_open2(player->codec.get(), decoder, nullptr);
    if (result < 0) {
        logError("Cannot open decoder", result);
        return nullptr;
    }

    // Video is always muted, so every other stream is ignored.
    for (unsigned int i = 0; i < player->format->nb_streams; ++i) {
        if (static_cast<int>(i) != streamIndex) {
            player->format->streams[i]->discard = AVDISCARD_ALL;
        }
    }

    player->videoStreamIndex = streamIndex;

    if (player->format->iformat != nullptr && player->format->iformat->name != nullptr) {
        player->containerName = player->format->iformat->name;
    }

    if (decoder->name != nullptr) {
        player->codecName = decoder->name;
    }

    __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "Opened %s video with %s decoder",
            player->containerName.c_str(), player->codecName.c_str());

    return player.release();
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeOpen(JNIEnv* pEnv, jclass, jstring pPath) {
    if (pPath == nullptr) {
        return 0;
    }

    const char* path = pEnv->GetStringUTFChars(pPath, nullptr);
    if (path == nullptr) {
        return 0;
    }

    Player* player = nullptr;

    try {
        player = openPlayer(path);
    } catch (const std::bad_alloc&) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Out of memory while opening");
    }

    pEnv->ReleaseStringUTFChars(pPath, path);

    return reinterpret_cast<jlong>(player);
}

JNIEXPORT jint JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetWidth(JNIEnv*, jclass, jlong pHandle) {
    return fromHandle(pHandle)->codec->width;
}

JNIEXPORT jint JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetHeight(JNIEnv*, jclass, jlong pHandle) {
    return fromHandle(pHandle)->codec->height;
}

JNIEXPORT jstring JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetContainerName(JNIEnv* pEnv, jclass, jlong pHandle) {
    return pEnv->NewStringUTF(fromHandle(pHandle)->containerName.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetCodecName(JNIEnv* pEnv, jclass, jlong pHandle) {
    return pEnv->NewStringUTF(fromHandle(pHandle)->codecName.c_str());
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSetSurface(JNIEnv* pEnv, jclass, jlong pHandle, jobject pSurface) {
    Player* player = fromHandle(pHandle);

    if (player->window != nullptr) {
        ANativeWindow_release(player->window);
        player->window = nullptr;
    }

    if (pSurface != nullptr) {
        player->window = ANativeWindow_fromSurface(pEnv, pSurface);
    }
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSetClock(
        JNIEnv*, jclass, jlong pHandle, jlong pPositionUs, jlong pTimeNs, jfloat pSpeed, jboolean pIsPlaying) {
    fromHandle(pHandle)->clock = {pPositionUs, pTimeNs, pSpeed, pIsPlaying == JNI_TRUE};
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSeek(JNIEnv*, jclass, jlong pHandle, jlong pPositionUs) {
    fromHandle(pHandle)->seekTargetUs.store(pPositionUs);
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeRelease(JNIEnv*, jclass, jlong pHandle) {
    delete fromHandle(pHandle);
}

} // extern "C"
