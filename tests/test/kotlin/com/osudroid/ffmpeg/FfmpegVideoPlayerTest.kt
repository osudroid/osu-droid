package com.osudroid.ffmpeg

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FfmpegVideoPlayerTest {
    @Test
    fun `Player is unavailable when the native library cannot load`() {
        // The JVM has no osudroid_ffmpeg_video library, so loading fails.
        assertFalse(FfmpegVideoPlayer.isAvailable)
        assertFalse(FfmpegVideoPlayer.isAvailable)
    }

    @Test
    fun `Open returns null when the native library cannot load`() {
        assertNull(FfmpegVideoPlayer.open("/nonexistent.flv"))
    }
}
