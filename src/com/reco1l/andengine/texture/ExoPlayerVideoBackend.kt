package com.reco1l.andengine.texture

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

/**
 * A [VideoBackend] backed by ExoPlayer.
 *
 * This class can be constructed from any thread. The player is prepared on the main looper.
 */
@UnstableApi
class ExoPlayerVideoBackend(
    context: Context,
    source: String,
    private val listener: VideoBackendListener
) : VideoBackend {
    // ExoPlayer's builder is thread-safe, but subsequent API calls must run on its looper (main thread here).
    private val player = ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
        .setLooper(Looper.getMainLooper())
        .build()

    private var hasReportedFallback = false

    override val currentPositionMs
        get() = player.currentPosition

    init {
        mainHandler.post {
            player.volume = 0f
            player.repeatMode = Player.REPEAT_MODE_OFF
            player.addListener(PlayerListener())
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(source))))
            player.prepare()
        }
    }

    override fun setSurface(surface: Surface?) {
        player.setVideoSurface(surface)
    }

    override fun play() = player.play()

    override fun pause() = player.pause()

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun setSpeed(speed: Float) {
        player.playbackParameters = PlaybackParameters(speed)
    }

    override fun release() {
        hasReportedFallback = true
        player.release()
    }

    private fun reportFallback(reason: VideoFallbackReason, detail: String) {
        if (hasReportedFallback) {
            return
        }

        hasReportedFallback = true
        listener.onFallbackNeeded(reason, detail)
    }

    private fun evaluateTracks(tracks: Tracks) {
        val reason = decideVideoFallback(
            player.playbackState,
            tracks.containsType(C.TRACK_TYPE_VIDEO),
            // Tracks that exceed capabilities are still selected and played by default, so they are not a fallback.
            tracks.isTypeSupported(C.TRACK_TYPE_VIDEO, true)
        ) ?: return

        val format = tracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
            ?.getTrackFormat(0)

        // Only the MIME type and codecs are reported, never anything derived from the source.
        reportFallback(reason, format?.let { "${it.sampleMimeType}/${it.codecs}" } ?: "none")
    }

    private inner class PlayerListener : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width == 0 || videoSize.height == 0) {
                return
            }

            listener.onVideoSizeKnown(videoSize.width, videoSize.height)
        }

        override fun onPlayerError(error: PlaybackException) {
            reportFallback(VideoFallbackReason.PlayerError, error.errorCodeName)
        }

        override fun onTracksChanged(tracks: Tracks) = evaluateTracks(tracks)

        override fun onPlaybackStateChanged(playbackState: Int) = evaluateTracks(player.currentTracks)
    }

    private companion object {
        val mainHandler = Handler(Looper.getMainLooper())
    }
}
