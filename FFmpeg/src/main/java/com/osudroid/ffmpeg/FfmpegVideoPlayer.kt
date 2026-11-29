package com.osudroid.ffmpeg

import android.util.Log
import android.view.Surface
import androidx.annotation.WorkerThread

/**
 * A software video player backed by FFmpeg.
 *
 * The player is muted and has no clock of its own. Its owner pushes clock snapshots through [setClock].
 *
 * All members must be called from the main looper, except [open].
 */
class FfmpegVideoPlayer private constructor(private var handle: Long) {
    /**
     * The width of the video, in pixels.
     */
    val videoWidth = nativeGetWidth(handle)

    /**
     * The height of the video, in pixels.
     */
    val videoHeight = nativeGetHeight(handle)

    /**
     * The name of the container format, such as `flv`.
     */
    val containerName = nativeGetContainerName(handle)

    /**
     * The name of the video decoder, such as `vp6f`.
     */
    val codecName = nativeGetCodecName(handle)

    /**
     * Sets the [Surface] that frames are rendered to. Passing `null` detaches the current one.
     */
    fun setSurface(surface: Surface?) {
        if (handle != 0L) {
            nativeSetSurface(handle, surface)
        }
    }

    /**
     * Pushes a clock snapshot. The position was [positionUs] at [timeNs] (in the [System.nanoTime] domain), and
     * advances at [speed] while [isPlaying].
     */
    fun setClock(positionUs: Long, timeNs: Long, speed: Float, isPlaying: Boolean) {
        if (handle != 0L) {
            nativeSetClock(handle, positionUs, timeNs, speed, isPlaying)
        }
    }

    /**
     * Seeks the decoder to [positionUs]. The owner also pushes [setClock] with the new position.
     */
    fun seekTo(positionUs: Long) {
        if (handle != 0L) {
            nativeSeek(handle, positionUs)
        }
    }

    /**
     * Releases the player. This is idempotent, and blocks until the native thread has exited.
     */
    fun release() {
        if (handle == 0L) {
            return
        }

        nativeRelease(handle)
        handle = 0L
    }

    companion object {
        private const val LIBRARY_NAME = "osudroid_ffmpeg_video"

        private const val LOG_TAG = "FfmpegVideoPlayer"

        /**
         * Whether the native library is loaded. It is loaded once, on first access.
         */
        val isAvailable by lazy {
            try {
                System.loadLibrary(LIBRARY_NAME)
                true
            } catch (e: Throwable) {
                // android.util.Log is not available in JVM unit tests.
                runCatching { Log.w(LOG_TAG, "Native library cannot be loaded: ${e.javaClass.simpleName}") }
                false
            }
        }

        /**
         * Opens the video at [path] and probes its video stream. Returns `null` if the native library is
         * unavailable or the video cannot be opened.
         */
        @WorkerThread
        fun open(path: String): FfmpegVideoPlayer? {
            if (!isAvailable) {
                return null
            }

            // Real UTF-8, because the JNI string encoding cannot represent every character in a file name.
            val handle = nativeOpen(path.toByteArray(Charsets.UTF_8))

            return if (handle != 0L) FfmpegVideoPlayer(handle) else null
        }

        @JvmStatic
        private external fun nativeOpen(path: ByteArray): Long

        @JvmStatic
        private external fun nativeGetWidth(handle: Long): Int

        @JvmStatic
        private external fun nativeGetHeight(handle: Long): Int

        @JvmStatic
        private external fun nativeGetContainerName(handle: Long): String

        @JvmStatic
        private external fun nativeGetCodecName(handle: Long): String

        @JvmStatic
        private external fun nativeSetSurface(handle: Long, surface: Surface?)

        @JvmStatic
        private external fun nativeSetClock(
            handle: Long,
            positionUs: Long,
            timeNs: Long,
            speed: Float,
            isPlaying: Boolean
        )

        @JvmStatic
        private external fun nativeSeek(handle: Long, positionUs: Long)

        @JvmStatic
        private external fun nativeRelease(handle: Long)
    }
}
