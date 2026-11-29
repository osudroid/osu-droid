package com.reco1l.andengine.texture

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoFallbackTest {
    @Test
    fun `No fallback before tracks are known`() {
        assertNull(decideVideoFallback(Player.STATE_BUFFERING, hasVideoTrack = false, isVideoTrackSupported = false))
    }

    @Test
    fun `No fallback while idle`() {
        assertNull(decideVideoFallback(Player.STATE_IDLE, hasVideoTrack = false, isVideoTrackSupported = false))
    }

    @Test
    fun `Falls back when ready without a video track`() {
        assertEquals(
            VideoFallbackReason.NoVideoTrack,
            decideVideoFallback(Player.STATE_READY, hasVideoTrack = false, isVideoTrackSupported = false)
        )
    }

    @Test
    fun `Falls back when the video track is unsupported`() {
        assertEquals(
            VideoFallbackReason.UnsupportedVideoTrack,
            decideVideoFallback(Player.STATE_BUFFERING, hasVideoTrack = true, isVideoTrackSupported = false)
        )
    }

    @Test
    fun `Unsupported video track wins over state`() {
        assertEquals(
            VideoFallbackReason.UnsupportedVideoTrack,
            decideVideoFallback(Player.STATE_READY, hasVideoTrack = true, isVideoTrackSupported = false)
        )
    }

    @Test
    fun `No fallback when the video track is supported`() {
        assertNull(decideVideoFallback(Player.STATE_READY, hasVideoTrack = true, isVideoTrackSupported = true))
    }
}
