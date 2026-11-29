package com.reco1l.andengine.texture

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VideoTracksTest {
    @Test
    fun `Supported video track counts as supported`() {
        val status = evaluateVideoTracks(
            Tracks(listOf(createGroup(MimeTypes.VIDEO_H264, C.FORMAT_HANDLED)))
        )

        assertTrue(status.hasVideoTrack)
        assertTrue(status.isVideoTrackSupported)
    }

    @Test
    fun `Video track exceeding capabilities counts as supported`() {
        val status = evaluateVideoTracks(
            Tracks(listOf(createGroup(MimeTypes.VIDEO_H264, C.FORMAT_EXCEEDS_CAPABILITIES)))
        )

        assertTrue(status.hasVideoTrack)
        assertTrue(status.isVideoTrackSupported)
    }

    @Test
    fun `Video track with unsupported type counts as unsupported`() {
        val status = evaluateVideoTracks(
            Tracks(listOf(createGroup(MimeTypes.VIDEO_H264, C.FORMAT_UNSUPPORTED_TYPE)))
        )

        assertTrue(status.hasVideoTrack)
        assertFalse(status.isVideoTrackSupported)
    }

    @Test
    fun `Video track with unsupported subtype counts as unsupported`() {
        val status = evaluateVideoTracks(
            Tracks(listOf(createGroup(MimeTypes.VIDEO_H264, C.FORMAT_UNSUPPORTED_SUBTYPE)))
        )

        assertTrue(status.hasVideoTrack)
        assertFalse(status.isVideoTrackSupported)
    }

    @Test
    fun `Media without a video group has no video track`() {
        val status = evaluateVideoTracks(
            Tracks(listOf(createGroup(MimeTypes.AUDIO_AAC, C.FORMAT_HANDLED)))
        )

        assertFalse(status.hasVideoTrack)
    }

    @Test
    fun `Empty tracks have no video track`() {
        assertFalse(evaluateVideoTracks(Tracks.EMPTY).hasVideoTrack)
    }

    private fun createGroup(mimeType: String, @C.FormatSupport support: Int) = Tracks.Group(
        TrackGroup(Format.Builder().setSampleMimeType(mimeType).build()),
        false,
        intArrayOf(support),
        booleanArrayOf(true)
    )
}
