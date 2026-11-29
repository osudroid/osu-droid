package com.reco1l.andengine.texture

import androidx.media3.common.Player

/**
 * The reason a video cannot be shown by ExoPlayer and needs another player.
 */
enum class VideoFallbackReason {
    /**
     * ExoPlayer reported a playback error.
     */
    PlayerError,

    /**
     * The media has no video track.
     */
    NoVideoTrack,

    /**
     * The media has a video track, but no decoder on the device can play it.
     */
    UnsupportedVideoTrack
}

/**
 * Decides whether a video needs to fall back to another player.
 *
 * @param playbackState The current ExoPlayer state, as a [Player] `STATE_*` constant.
 * @param hasVideoTrack Whether the media has a video track.
 * @param isVideoTrackSupported Whether the video track can be played on this device.
 * @return The reason to fall back, or `null` if ExoPlayer should keep playing the video.
 */
fun decideVideoFallback(
    playbackState: Int,
    hasVideoTrack: Boolean,
    isVideoTrackSupported: Boolean
): VideoFallbackReason? = when {
    hasVideoTrack && !isVideoTrackSupported -> VideoFallbackReason.UnsupportedVideoTrack

    // Tracks are only known for sure once the player has prepared.
    !hasVideoTrack && playbackState == Player.STATE_READY -> VideoFallbackReason.NoVideoTrack

    else -> null
}
