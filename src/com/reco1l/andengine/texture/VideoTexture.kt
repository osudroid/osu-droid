package com.reco1l.andengine.texture

import android.graphics.*
import android.opengl.*
import android.os.Looper
import android.util.Log
import android.view.*
import androidx.media3.common.util.UnstableApi
import android.os.Handler
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.osudroid.ffmpeg.FfmpegVideoPlayer
import org.anddev.andengine.opengl.texture.*
import com.rian.andengine.timing.StopwatchClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.nsu.ccfit.zuev.osu.GlobalManager
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.opengles.*
import javax.microedition.khronos.opengles.GL10.*

/**
 * A texture that plays a muted video. ExoPlayer plays it first; if ExoPlayer cannot show it, an FFmpeg player takes
 * over.
 *
 * [play], [pause], [seekTo] and [setPlaybackSpeed] must be called from the main looper.
 */
@UnstableApi
class VideoTexture(val source: String) : Texture(
    PixelFormat.UNDEFINED,
    TextureOptions(
        GL_NEAREST,
        GL_LINEAR,
        GL_CLAMP_TO_EDGE,
        GL_CLAMP_TO_EDGE,
        false
    ),
    null
) {

    private val onReadyRef = AtomicReference<Runnable?>()

    /**
     * The callback that is invoked when the video dimensions are available. This is necessary because the dimensions
     * are not known until the video is prepared, which happens asynchronously.
     *
     * The callback will be invoked on the main thread exactly once.
     */
    var onReady
        get() = onReadyRef.get()
        set(value) {
            onReadyRef.set(value)

            // Handle the race where dimensions arrived before the callback was registered.
            // Uses getAndSet(null) so only one caller (this path or onVideoSizeChanged) wins.
            if (videoWidth > 0) {
                mainHandler.post { onReadyRef.getAndSet(null)?.run() }
            }
        }

    @Volatile
    var videoWidth = 0
        private set

    @Volatile
    var videoHeight = 0
        private set

    private var surfaceTexture: SurfaceTexture? = null

    @Volatile
    private var surface: Surface? = null

    /**
     * Set when the texture is deleted. It is read on the main looper by the FFmpeg open that can be in flight.
     */
    @Volatile
    private var isReleased = false

    // The members below are only accessed on the main looper.
    private var activeBackend: VideoBackend? = null
    private var hasFallenBack = false
    private var isPlaying = false
    private var speed = 1f

    /**
     * The logical position of the video while the FFmpeg player is opening and no backend is active.
     *
     * Commands that arrive in that window update it, so the backend starts at the right position once it is ready.
     */
    private val fallbackPositionClock = StopwatchClock()

    private val backendListener = object : VideoBackendListener {
        override fun onVideoSizeKnown(width: Int, height: Int) = handleVideoSize(width, height)

        override fun onFallbackNeeded(reason: VideoFallbackReason, detail: String) =
            fallBackToFfmpeg(reason, detail)
    }

    init {
        val context = GlobalManager.getInstance().mainActivity.applicationContext
        val backend = ExoPlayerVideoBackend(context, source, backendListener)

        mainHandler.post { activeBackend = backend }
    }

    fun play() {
        isPlaying = true
        activeBackend?.play() ?: fallbackPositionClock.start()
    }

    fun pause() {
        isPlaying = false
        activeBackend?.pause() ?: fallbackPositionClock.stop()
    }

    fun seekTo(positionMs: Long) {
        activeBackend?.seekTo(positionMs) ?: fallbackPositionClock.seek(positionMs / 1000f)
    }

    fun setPlaybackSpeed(speed: Float) {
        this.speed = speed
        activeBackend?.setSpeed(speed) ?: run { fallbackPositionClock.rate = speed }
    }

    private fun handleVideoSize(width: Int, height: Int) {
        if (width == 0 || height == 0) {
            return
        }

        videoWidth = width
        videoHeight = height
        onReadyRef.getAndSet(null)?.run()
    }

    private fun fallBackToFfmpeg(reason: VideoFallbackReason, detail: String) {
        if (hasFallenBack || isReleased) {
            return
        }

        hasFallenBack = true

        Log.i(LOG_TAG, "Falling back to FFmpeg: reason=$reason, detail=$detail")

        val exoBackend = activeBackend

        activeBackend = null

        // The clock may have been left running from before a backend existed.
        fallbackPositionClock.stop()
        fallbackPositionClock.seek((exoBackend?.currentPositionMs ?: 0L) / 1000f)
        fallbackPositionClock.rate = speed

        if (isPlaying) {
            fallbackPositionClock.start()
        }

        try {
            exoBackend?.setSurface(null)
        } catch (_: Exception) {}

        exoBackend?.release()

        // The open is a blocking native call, so it cannot be canceled. A texture released in the
        // meantime releases the opened player in completeFallback instead.
        ffmpegOpenScope.launch {
            // Reading isAvailable loads the native libraries, which must not happen on the main looper.
            if (!FfmpegVideoPlayer.isAvailable) {
                Log.w(LOG_TAG, "FFmpeg is unavailable, the video will not be shown: reason=$reason")
                return@launch
            }

            val player = try {
                FfmpegVideoPlayer.open(source)
            } catch (e: Throwable) {
                Log.e(LOG_TAG, "FFmpeg failed to open the video: ${e.javaClass.simpleName}")
                null
            }

            mainHandler.post { completeFallback(player, reason) }
        }
    }

    private fun completeFallback(player: FfmpegVideoPlayer?, reason: VideoFallbackReason) {
        if (player == null) {
            Log.w(LOG_TAG, "FFmpeg cannot open the video: reason=$reason")
            return
        }

        // The texture can be deleted while the open is in flight. The teardown block only knows about the
        // backend that was active, so a player that finished opening afterward is released here.
        if (isReleased) {
            player.release()
            return
        }

        val backend = FfmpegVideoBackend(player)

        activeBackend = backend

        backend.setSpeed(speed)
        backend.seekTo((fallbackPositionClock.currentTime * 1000).toLong())
        fallbackPositionClock.stop()

        surface?.let { backend.setSurface(it) }

        if (isPlaying) {
            backend.play()
        }

        handleVideoSize(backend.videoWidth, backend.videoHeight)

        Log.i(
            LOG_TAG,
            "Video fallback to FFmpeg: reason=$reason, container=${backend.containerName}, codec=${backend.codecName}"
        )

        // A breadcrumb failure must never break playback.
        runCatching {
            FirebaseCrashlytics.getInstance().log(
                "Video fallback to FFmpeg: reason=$reason, container=${backend.containerName}, codec=${backend.codecName}"
            )
        }
    }

    override fun writeTextureToHardware(pGL: GL10) {
        // Nothing to write, the texture is handled externally by the SurfaceTexture.
    }

    override fun bindTextureOnHardware(pGL: GL10) {

        pGL.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, mHardwareTextureID)

        surfaceTexture = SurfaceTexture(mHardwareTextureID)

        // SurfaceTexture must be created on the GL thread (tied to the GL texture ID),
        // but the backend must be called on the main-thread looper.
        // The Surface is stored as a field — releasing it immediately would free the native
        // window before the backend's playback thread has a chance to configure its decoder against it.
        val s = Surface(surfaceTexture)

        surface = s

        mainHandler.post { activeBackend?.setSurface(s) }
    }

    override fun deleteTextureOnHardware(pGL: GL10?) {

        val st = surfaceTexture
        val s = surface

        isReleased = true
        surfaceTexture = null
        surface = null

        mainHandler.post {
            // Order matters:
            // 1. Detach the surface from the backend so its decoder stops writing to the native window.
            // 2. Release the Java Surface wrapper.
            // 3. Release the SurfaceTexture.
            // 4. Release the backend last, after the surface it was writing to is fully torn down.
            val backend = activeBackend

            activeBackend = null

            try {
                backend?.setSurface(null)
            } catch (_: Exception) {}

            s?.release()
            st?.release()
            backend?.release()
        }

        super.deleteTextureOnHardware(pGL)
    }


    override fun bind(pGL: GL10) {
        if (isLoadedToHardware) {
            surfaceTexture?.updateTexImage()
        }
    }


    override fun getWidth() = videoWidth
    override fun getHeight() = videoHeight

    companion object {
        private const val LOG_TAG = "VideoTexture"

        private val mainHandler = Handler(Looper.getMainLooper())

        private val ffmpegOpenScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
