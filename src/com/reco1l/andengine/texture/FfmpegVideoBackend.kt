package com.reco1l.andengine.texture

import android.view.Surface
import com.osudroid.ffmpeg.FfmpegVideoPlayer
import com.rian.andengine.timing.StopwatchClock

/**
 * A [VideoBackend] backed by an opened [FfmpegVideoPlayer]. It owns the player and releases it with [release].
 */
class FfmpegVideoBackend(private val player: FfmpegVideoPlayer) : VideoBackend {
    private val clock = StopwatchClock()

    val videoWidth
        get() = player.videoWidth

    val videoHeight
        get() = player.videoHeight

    val containerName
        get() = player.containerName

    val codecName
        get() = player.codecName

    override val currentPositionMs
        get() = (clock.currentTime * 1000).toLong()

    init {
        pushClock()
    }

    override fun setSurface(surface: Surface?) = player.setSurface(surface)

    override fun play() {
        clock.start()
        pushClock()
    }

    override fun pause() {
        clock.stop()
        pushClock()
    }

    override fun seekTo(positionMs: Long) {
        clock.seek(positionMs / 1000f)
        player.seekTo(positionMs * 1000)
        pushClock()
    }

    override fun setSpeed(speed: Float) {
        clock.rate = speed
        pushClock()
    }

    override fun release() {
        // Detaching first keeps the native release's thread join short.
        player.setSurface(null)
        player.release()
    }

    private fun pushClock() = player.setClock(
        (clock.currentTime * 1e6).toLong(),
        System.nanoTime(),
        clock.rate,
        clock.isRunning
    )
}
