package com.reco1l.andengine.texture

import android.view.Surface

/**
 * A player that renders a muted video to a [Surface]. All members must be called from the main looper.
 */
interface VideoBackend {
    /**
     * The current playback position, in milliseconds.
     */
    val currentPositionMs: Long

    /**
     * Sets the [Surface] that frames are rendered to. Passing `null` detaches the current one.
     */
    fun setSurface(surface: Surface?)

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    /**
     * Releases the backend. No callbacks are made afterwards.
     */
    fun release()
}

/**
 * Receives events from a [VideoBackend], on the main looper.
 */
interface VideoBackendListener {
    /**
     * Called when the dimensions of the video are known.
     */
    fun onVideoSizeKnown(width: Int, height: Int)

    /**
     * Called, at most once, when the [VideoBackend] cannot show the video.
     *
     * [detail] is an error code name or a track MIME type or codecs string.
     */
    fun onFallbackNeeded(reason: VideoFallbackReason, detail: String)
}
