#include <jni.h>

#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#include <algorithm>
#include <cerrno>
#include <chrono>
#include <condition_variable>
#include <cstdarg>
#include <memory>
#include <mutex>
#include <new>
#include <string>
#include <thread>

#include "ffmpeg.h"
#include "yv12.h"

namespace {

constexpr char LOG_TAG[] = "FfmpegVideoPlayer";

constexpr int DECODER_THREAD_COUNT = 2;

// WINDOW_FORMAT_YV12 is not exposed by the NDK headers.
constexpr int32_t WINDOW_FORMAT_YV12 = 0x32315659;

// A frame is always presented if nothing has been shown for this long, so a decoder that is slower than real time
// still updates at about 4 fps instead of dropping every frame.
constexpr std::chrono::milliseconds MAX_RENDER_GAP{250};

constexpr int64_t FALLBACK_FRAME_DURATION_US = 33333;

// Longest single timed wait. Clock updates wake the thread anyway, this only bounds a stale deadline.
constexpr int64_t MAX_WAIT_US = 1000000;

// After this many consecutive demuxer read errors, or window render failures, the player stops decoding and waits for
// a seek (or a new window), like it does at the end of the file.
constexpr int MAX_CONSECUTIVE_ERRORS = 32;

// Logs a reason and the FFmpeg error message. Does not log the path of the opened file.
void logError(const char* pReason, int pErrorCode) {
    char message[AV_ERROR_MAX_STRING_SIZE] = {};
    av_strerror(pErrorCode, message, sizeof(message));
    __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "%s: %s", pReason, message);
}

struct WindowDeleter {
    void operator()(ANativeWindow* pWindow) const { ANativeWindow_release(pWindow); }
};

using WindowPtr = std::unique_ptr<ANativeWindow, WindowDeleter>;

struct ClockSnapshot {
    jlong positionUs = 0;
    jlong timeNs = 0;
    jfloat speed = 1.0f;
    bool isPlaying = false;
};

int64_t steadyNowNs() {
    return std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
}

// The player object. Fields are grouped by which threads touch them:
//
// - Immutable after start(): format, codec, videoStreamIndex, containerName, codecName.
// - Guarded by mutex (any thread): released, failed, rendering, window, windowGeneration, renderedGeneration, renderStopped, renderStoppedGeneration, clock, seekPending, seekTargetUs, and the frameShown/showNext/lastRender trio written after a render.
// - Decode thread only (no lock needed): everything under "Decode thread state", and the packet/frame/sws members.
struct Player {
    std::mutex mutex;
    std::condition_variable condition;   // Wakes the decode thread.
    std::condition_variable renderIdle;  // Wakes whoever waits for an in-progress render to end.

    // Destruction runs bottom to top: window, sws, frames and packets, codec, format.
    ffmpeg::FormatContextPtr format;
    ffmpeg::CodecContextPtr codec;
    int videoStreamIndex = -1;

    std::string containerName;
    std::string codecName;

    ffmpeg::PacketPtr packet;
    ffmpeg::FramePtr frame;
    ffmpeg::FramePtr lastFrame;  // Reference to the frame on screen, for re-presenting on a new window.
    ffmpeg::FramePtr swsFrame;   // Reusable YUV420P conversion target.
    ffmpeg::SwsContextPtr sws;
    WindowPtr window;

    std::thread thread;

    bool released = false;
    bool failed = false;
    bool renderStopped = false;            // Rendering kept failing. Decoding resumes on a new window or a seek.
    uint64_t renderStoppedGeneration = 0;  // The window generation the last failing render used.
    bool rendering = false;
    uint64_t windowGeneration = 0;    // Incremented whenever the window is replaced.
    uint64_t renderedGeneration = 0;  // The generation the on-screen content was last drawn to.
    ClockSnapshot clock;
    bool seekPending = false;
    int64_t seekTargetUs = 0;

    // Decode thread state.
    bool isEof = false;
    bool isDraining = false;
    bool showNext = true;
    bool frameShown = false;
    bool hasLastPts = false;
    bool hasLastFrame = false;
    int64_t lastPtsUs = 0;
    int64_t discardBeforeUs = 0;
    std::chrono::steady_clock::time_point lastRender{};
    uint64_t configuredGeneration = 0;
    int configuredWidth = 0;
    int configuredHeight = 0;
    bool swsFailureLogged = false;
    int consecutiveReadErrors = 0;
    int consecutiveRenderFailures = 0;
    bool readErrorLogged = false;
    bool decodeErrorLogged = false;
    bool renderErrorLogged = false;

    Player() = default;
    Player(const Player&) = delete;
    Player& operator=(const Player&) = delete;

    // Allocates the working objects and starts the decode thread. Throws on failure.
    void start() {
        packet.reset(av_packet_alloc());
        frame.reset(av_frame_alloc());
        lastFrame.reset(av_frame_alloc());
        swsFrame.reset(av_frame_alloc());

        if (!packet || !frame || !lastFrame || !swsFrame) {
            throw std::bad_alloc();
        }

        thread = std::thread([this] { run(); });
    }

    // Blocks until the decode thread has exited. Idempotent.
    void stop() {
        {
            std::lock_guard<std::mutex> lock(mutex);
            released = true;
        }

        condition.notify_all();

        if (thread.joinable()) {
            thread.join();
        }
    }

    void setWindow(WindowPtr pWindow) {
        WindowPtr old;

        {
            std::unique_lock<std::mutex> lock(mutex);
            old = std::move(window);
            window = std::move(pWindow);
            ++windowGeneration;

            // The old window must not be drawn to once this returns.
            renderIdle.wait_for(lock, std::chrono::seconds(1), [this] { return !rendering; });
        }

        condition.notify_all();
        // old is released here, outside the lock.
    }

    void setClock(const ClockSnapshot& pClock) {
        {
            std::lock_guard<std::mutex> lock(mutex);
            clock = pClock;
        }

        condition.notify_all();
    }

    void requestSeek(int64_t pPositionUs) {
        {
            std::lock_guard<std::mutex> lock(mutex);
            seekTargetUs = pPositionUs;
            seekPending = true;
        }

        condition.notify_all();
    }

private:
    void fail(const char* pReason, const int pErrorCode) {
        logError(pReason, pErrorCode);

        std::lock_guard<std::mutex> lock(mutex);
        failed = true;
    }

    // Requires the lock.
    int64_t clockPositionUs(int64_t pNowNs) const {
        if (!clock.isPlaying) {
            return clock.positionUs;
        }

        return clock.positionUs +
               static_cast<int64_t>(static_cast<double>(pNowNs - clock.timeNs) / 1000.0 * clock.speed);
    }

    // Requires the lock. Only called by the decode thread.
    bool shouldWake() const {
        if (released) return true;
        if (failed) return false;
        if (seekPending) return true;
        if (!window) return false;
        if (hasLastFrame && windowGeneration != renderedGeneration) return true;
        if (renderStopped) return windowGeneration != renderStoppedGeneration;
        if (isEof) return false;
        if (!clock.isPlaying && frameShown) return false;
        return true;
    }

    void run() {
        try {
            loop();
        } catch (const std::exception&) {
            // Nothing may cross the thread boundary. Keep the thread idle until release.
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Decode thread stopped by an exception");

            std::unique_lock<std::mutex> lock(mutex);
            failed = true;
            condition.wait(lock, [this] { return released; });
        }
    }

    void loop() {
        for (;;) {
            bool doSeek = false;
            bool redraw = false;
            int64_t target = 0;

            {
                std::unique_lock<std::mutex> lock(mutex);
                // A failed player only wakes for release.
                condition.wait(lock, [this] { return shouldWake(); });

                if (released) return;

                if (seekPending) {
                    doSeek = true;
                    target = seekTargetUs;
                    seekPending = false;
                } else if (hasLastFrame && windowGeneration != renderedGeneration) {
                    redraw = true;
                }

                // A new window gets a fresh chance to render.
                if (renderStopped && windowGeneration != renderStoppedGeneration) {
                    renderStopped = false;
                    consecutiveRenderFailures = 0;
                    renderErrorLogged = false;
                }
            }

            if (doSeek) {
                performSeek(target);
            } else if (redraw) {
                render(*lastFrame);
            } else {
                decodeStep();
            }
        }
    }

    void performSeek(int64_t pTargetUs) {
        const AVStream* stream = format->streams[videoStreamIndex];
        const int64_t clampedUs = std::max<int64_t>(pTargetUs, 0);

        int64_t timestamp = av_rescale_q(clampedUs, av_get_time_base_q(), stream->time_base);
        if (stream->start_time != AV_NOPTS_VALUE) {
            timestamp += stream->start_time;
        }

        const int result = av_seek_frame(format.get(), videoStreamIndex, timestamp, AVSEEK_FLAG_BACKWARD);
        if (result < 0) {
            logError("Cannot seek", result);
        }

        avcodec_flush_buffers(codec.get());
        av_frame_unref(frame.get());
        av_frame_unref(lastFrame.get());

        {
            // Shared with render(), which runs on this thread too, but the predicate reads them under the lock.
            std::lock_guard<std::mutex> lock(mutex);
            showNext = true;
            frameShown = false;
            renderStopped = false;
        }

        consecutiveReadErrors = 0;
        consecutiveRenderFailures = 0;
        readErrorLogged = false;
        decodeErrorLogged = false;
        renderErrorLogged = false;

        hasLastFrame = false;
        hasLastPts = false;
        isEof = false;
        isDraining = false;
        discardBeforeUs = clampedUs;
    }

    // Logs the first error of a run only, so a damaged file cannot flood the log.
    static void logFirstError(bool& pLogged, const char* pReason, const int pErrorCode) {
        if (!pLogged) {
            pLogged = true;
            logError(pReason, pErrorCode);
        }
    }

    // Everything but running out of memory loses a single frame, so decoding goes on.
    static bool isFatalDecodeError(int pErrorCode) {
        return pErrorCode == AVERROR(ENOMEM);
    }

    void decodeStep() {
        const int received = avcodec_receive_frame(codec.get(), frame.get());

        if (received == 0) {
            consecutiveReadErrors = 0;
            decodeErrorLogged = false;
            present();
            av_frame_unref(frame.get());
        } else if (received == AVERROR(EAGAIN)) {
            feedDecoder();
        } else if (received == AVERROR_EOF) {
            isEof = true;
        } else if (isFatalDecodeError(received)) {
            fail("Decode error", received);
        } else {
            logFirstError(decodeErrorLogged, "Decode error, skipping", received);
        }
    }

    void beginDrain() {
        avcodec_send_packet(codec.get(), nullptr);
        isDraining = true;
    }

    void feedDecoder() {
        if (isDraining) {
            // The decoder asked for input after the drain started. Nothing is left.
            isEof = true;
            return;
        }

        const int result = av_read_frame(format.get(), packet.get());

        if (result == AVERROR_EOF) {
            beginDrain();
            return;
        }

        if (result < 0) {
            logFirstError(readErrorLogged, "Read error, skipping", result);

            if (++consecutiveReadErrors >= MAX_CONSECUTIVE_ERRORS) {
                // Treat as EOF.
                // Drain the decoder, then the last frame stays on screen.
                logError("Too many read errors, stopping", result);
                beginDrain();
            }

            return;
        }

        consecutiveReadErrors = 0;
        readErrorLogged = false;

        if (packet->stream_index == videoStreamIndex) {
            const int sent = avcodec_send_packet(codec.get(), packet.get());

            // EAGAIN cannot happen as frames are drained first. Any other error loses the packet.
            if (sent < 0 && sent != AVERROR(EAGAIN)) {
                av_packet_unref(packet.get());

                if (isFatalDecodeError(sent)) {
                    fail("Decoder rejected packet", sent);
                } else {
                    logFirstError(decodeErrorLogged, "Decoder rejected packet, skipping", sent);
                }

                return;
            }
        }

        av_packet_unref(packet.get());
    }

    // Decides what to do with the decoded frame (drop it, or wait for its time and render it).
    void present() {
        AVStream* stream = format->streams[videoStreamIndex];

        int64_t durationUs = FALLBACK_FRAME_DURATION_US;
        const AVRational frameRate = av_guess_frame_rate(format.get(), stream, frame.get());
        if (frameRate.num > 0 && frameRate.den > 0) {
            durationUs = av_rescale(1000000, frameRate.den, frameRate.num);
        }

        int64_t timestamp = frame->best_effort_timestamp;
        if (timestamp == AV_NOPTS_VALUE) {
            timestamp = frame->pts;
        }

        int64_t ptsUs;
        if (timestamp != AV_NOPTS_VALUE) {
            if (stream->start_time != AV_NOPTS_VALUE) {
                timestamp -= stream->start_time;
            }
            ptsUs = av_rescale_q(timestamp, stream->time_base, av_get_time_base_q());
        } else if (hasLastPts) {
            ptsUs = lastPtsUs + durationUs;
        } else {
            ptsUs = discardBeforeUs;
        }

        lastPtsUs = ptsUs;
        hasLastPts = true;

        if (ptsUs < discardBeforeUs) {
            return;
        }

        {
            std::unique_lock<std::mutex> lock(mutex);

            for (;;) {
                if (released || seekPending || failed) return;

                if (!window) {
                    condition.wait(lock);
                    continue;
                }

                if (!clock.isPlaying) {
                    // A paused clock only releases the frame the screen is waiting for.
                    if (showNext || !frameShown) break;

                    condition.wait(lock);
                    continue;
                }

                const auto now = std::chrono::steady_clock::now();
                const int64_t positionUs = clockPositionUs(steadyNowNs());

                if (!showNext && positionUs > ptsUs + durationUs && now - lastRender < MAX_RENDER_GAP) {
                    return;  // Late. Drop it.
                }

                if (positionUs >= ptsUs) break;

                int64_t waitUs = MAX_WAIT_US;
                if (clock.speed > 0.0f) {
                    waitUs = std::min<int64_t>(MAX_WAIT_US,
                            static_cast<int64_t>(static_cast<double>(ptsUs - positionUs) / clock.speed) + 1);
                }

                condition.wait_until(lock, now + std::chrono::microseconds(waitUs));
            }
        }

        if (render(*frame)) {
            consecutiveRenderFailures = 0;
            renderErrorLogged = false;

            av_frame_unref(lastFrame.get());
            hasLastFrame = av_frame_ref(lastFrame.get(), frame.get()) == 0;
        } else if (++consecutiveRenderFailures >= MAX_CONSECUTIVE_ERRORS) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Rendering keeps failing, waiting for a new window");

            std::lock_guard<std::mutex> lock(mutex);
            renderStopped = true;
            renderStoppedGeneration = renderedGeneration;
        }
    }

    // Draws the frame to the current window. Returns whether it reached the window.
    bool render(const AVFrame& pFrame) {
        WindowPtr target;
        uint64_t generation;

        {
            std::lock_guard<std::mutex> lock(mutex);

            if (!window) return false;

            // The local reference keeps the window alive if setWindow() replaces it mid-render.
            ANativeWindow_acquire(window.get());
            target.reset(window.get());
            generation = windowGeneration;
            rendering = true;
        }

        const bool success = draw(pFrame, target.get(), generation);

        {
            std::lock_guard<std::mutex> lock(mutex);
            rendering = false;

            // Set even on failure so a broken window cannot make the loop spin.
            renderedGeneration = generation;

            if (success) {
                frameShown = true;
                showNext = false;
                lastRender = std::chrono::steady_clock::now();
            }
        }

        renderIdle.notify_all();
        target.reset();

        return success;
    }

    // Logs the first failure of a run only. A successful render starts a new run.
    void logRenderError(const char* pReason) {
        if (!renderErrorLogged) {
            renderErrorLogged = true;
            __android_log_print(ANDROID_LOG_WARN, LOG_TAG, "%s", pReason);
        }
    }

    bool draw(const AVFrame& pFrame, ANativeWindow* pWindow, uint64_t pGeneration) {
        // YV12 buffers are laid out for an even height, so an odd video drops its last row.
        const int bufferHeight = pFrame.height & ~1;

        if (bufferHeight <= 0) {
            logRenderError("Video is too small to show");
            return false;
        }

        if (configuredGeneration != pGeneration || configuredWidth != pFrame.width ||
            configuredHeight != pFrame.height) {
            if (ANativeWindow_setBuffersGeometry(pWindow, pFrame.width, bufferHeight, WINDOW_FORMAT_YV12) != 0) {
                logRenderError("Cannot set buffer geometry");
                return false;
            }

            configuredGeneration = pGeneration;
            configuredWidth = pFrame.width;
            configuredHeight = pFrame.height;
        }

        const AVFrame* source = &pFrame;

        if (pFrame.format != AV_PIX_FMT_YUV420P && pFrame.format != AV_PIX_FMT_YUVJ420P) {
            source = convert(pFrame);
            if (source == nullptr) return false;
        }

        ANativeWindow_Buffer buffer;
        if (ANativeWindow_lock(pWindow, &buffer, nullptr) != 0) {
            // The window may be gone. Force the geometry to be set again on the next attempt.
            configuredGeneration = 0;
            logRenderError("Cannot lock the window");
            return false;
        }

        bool copied = false;
        if (buffer.format == WINDOW_FORMAT_YV12) {
            copied = ffmpeg::copyFrameToYv12(*source, buffer);
        } else {
            logRenderError("Unexpected window buffer format");
        }

        ANativeWindow_unlockAndPost(pWindow);
        return copied;
    }

    // Converts to YUV420P. Returns null, and stops the player, if the format is unsupported.
    const AVFrame* convert(const AVFrame& pFrame) {
        if (swsFrame->width != pFrame.width || swsFrame->height != pFrame.height ||
            swsFrame->format != AV_PIX_FMT_YUV420P) {
            av_frame_unref(swsFrame.get());
            swsFrame->width = pFrame.width;
            swsFrame->height = pFrame.height;
            swsFrame->format = AV_PIX_FMT_YUV420P;

            if (av_frame_get_buffer(swsFrame.get(), 0) < 0) {
                fail("Cannot allocate conversion frame", AVERROR(ENOMEM));
                return nullptr;
            }
        }

        SwsContext* context = sws_getCachedContext(sws.get(), pFrame.width, pFrame.height,
                static_cast<AVPixelFormat>(pFrame.format), pFrame.width, pFrame.height, AV_PIX_FMT_YUV420P,
                SWS_BILINEAR, nullptr, nullptr, nullptr);

        if (context == nullptr) {
            if (!swsFailureLogged) {
                swsFailureLogged = true;
                const char* name = av_get_pix_fmt_name(static_cast<AVPixelFormat>(pFrame.format));
                __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Cannot convert pixel format %s",
                        name != nullptr ? name : "unknown");
            }

            // sws_getCachedContext has already freed the old context on failure.
            sws.release();

            std::lock_guard<std::mutex> lock(mutex);
            failed = true;
            return nullptr;
        }

        if (context != sws.get()) {
            // The old context was freed by sws_getCachedContext. Do not free it again.
            sws.release();
            sws.reset(context);
        }

        if (av_frame_make_writable(swsFrame.get()) < 0) {
            fail("Cannot write conversion frame", AVERROR(ENOMEM));
            return nullptr;
        }

        sws_scale(sws.get(), pFrame.data, pFrame.linesize, 0, pFrame.height, swsFrame->data, swsFrame->linesize);
        return swsFrame.get();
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

    // The object is fully built, so the thread can start. If this throws, the smart pointers free everything.
    player->start();

    return player.release();
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) {
    // FFmpeg messages can contain file paths, so none are ever emitted.
    av_log_set_level(AV_LOG_QUIET);
    av_log_set_callback([](void*, int, const char*, va_list) {});

    return JNI_VERSION_1_6;
}

JNIEXPORT jlong JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeOpen(JNIEnv* pEnv, jclass, jbyteArray pPath) {
    if (pPath == nullptr) {
        return 0;
    }

    // The path arrives as real UTF-8 bytes. JNI strings use modified UTF-8, which cannot name every file.
    const jsize length = pEnv->GetArrayLength(pPath);

    Player* player = nullptr;

    try {
        // std::string keeps its own terminator behind c_str(), so the bytes need none.
        std::string path(static_cast<size_t>(length), '\0');
        pEnv->GetByteArrayRegion(pPath, 0, length, reinterpret_cast<jbyte*>(&path[0]));

        if (!pEnv->ExceptionCheck()) {
            player = openPlayer(path.c_str());
        }
    } catch (const std::exception&) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Exception while opening");
    }

    return reinterpret_cast<jlong>(player);
}

JNIEXPORT jint JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetWidth(JNIEnv*, jclass, jlong pHandle) {
    Player* player = fromHandle(pHandle);
    return player != nullptr ? player->codec->width : 0;
}

JNIEXPORT jint JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetHeight(JNIEnv*, jclass, jlong pHandle) {
    Player* player = fromHandle(pHandle);
    return player != nullptr ? player->codec->height : 0;
}

JNIEXPORT jstring JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetContainerName(JNIEnv* pEnv, jclass, jlong pHandle) {
    Player* player = fromHandle(pHandle);
    return pEnv->NewStringUTF(player != nullptr ? player->containerName.c_str() : "");
}

JNIEXPORT jstring JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeGetCodecName(JNIEnv* pEnv, jclass, jlong pHandle) {
    Player* player = fromHandle(pHandle);
    return pEnv->NewStringUTF(player != nullptr ? player->codecName.c_str() : "");
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSetSurface(JNIEnv* pEnv, jclass, jlong pHandle, jobject pSurface) {
    Player* player = fromHandle(pHandle);
    if (player == nullptr) {
        return;
    }

    WindowPtr window;
    if (pSurface != nullptr) {
        window.reset(ANativeWindow_fromSurface(pEnv, pSurface));
    }

    player->setWindow(std::move(window));
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSetClock(
        JNIEnv*, jclass, jlong pHandle, jlong pPositionUs, jlong pTimeNs, jfloat pSpeed, jboolean pIsPlaying) {
    Player* player = fromHandle(pHandle);
    if (player == nullptr) {
        return;
    }

    player->setClock({pPositionUs, pTimeNs, pSpeed, pIsPlaying == JNI_TRUE});
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeSeek(JNIEnv*, jclass, jlong pHandle, jlong pPositionUs) {
    Player* player = fromHandle(pHandle);
    if (player != nullptr) {
        player->requestSeek(pPositionUs);
    }
}

JNIEXPORT void JNICALL
Java_com_osudroid_ffmpeg_FfmpegVideoPlayer_nativeRelease(JNIEnv*, jclass, jlong pHandle) {
    Player* player = fromHandle(pHandle);
    if (player == nullptr) {
        return;
    }

    player->stop();
    delete player;
}

} // extern "C"
