package com.reco1l.andengine.texture

import org.andengine.graphics.gles.GlesBackend
import org.andengine.graphics.gles.GlesTextures
import android.graphics.*
import android.opengl.*
import android.opengl.GLES20.GL_CLAMP_TO_EDGE
import android.opengl.GLES20.GL_LINEAR
import android.opengl.GLES20.GL_NEAREST
import android.util.Log
import android.view.*
import android.os.Looper
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.osudroid.ffmpeg.FfmpegVideoPlayer
import com.rian.andengine.timing.StopwatchClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.andengine.opengl.texture.*
import org.andengine.opengl.texture.PixelFormat
import ru.nsu.ccfit.zuev.osu.GlobalManager
import java.util.concurrent.atomic.AtomicReference

/**
 * A texture that plays a muted video through a `SurfaceTexture`: its hardware id is a `GL_TEXTURE_EXTERNAL_OES`
 * texture, drawn through an external program of the GL core (see `BatchTexture.externalOf`). ExoPlayer plays it
 * first; if ExoPlayer cannot show it, an FFmpeg player takes over.
 *
 * [play], [pause], [seekTo] and [setPlaybackSpeed] must be called from the main looper.
 *
 * Open, with the first backend injectable, so tests can stub the player and the frame latch.
 *
 * @param createBackend Creates the backend that plays the video first. It reports to the given listener.
 */
@UnstableApi
open class VideoTexture(
    val source: String,
    createBackend: (VideoBackendListener) -> VideoBackend
) : Texture(
    null,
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

    // Written on the GL thread, read on the main looper by the FFmpeg backend that takes over.
    @Volatile
    private var surface: Surface? = null

    // ST transform matrix provided by SurfaceTexture — applied to the UV coordinates to
    // correctly orient them (hardware decoders often flip/rotate them).
    private val stMatrix = FloatArray(16).also {
        android.opengl.Matrix.setIdentityM(it, 0)
    }

    /**
     * Set when the texture is unloaded for good. It is read on the main looper by the FFmpeg open that can be in
     * flight.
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

    constructor(source: String) : this(source, { listener ->
        ExoPlayerVideoBackend(GlobalManager.getInstance().mainActivity.applicationContext, source, listener)
    })

    init {
        val backend = createBackend(backendListener)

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

        // The texture can be unloaded while the open is in flight. The teardown block only knows about the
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

    /**
     * Latches the latest decoded frame into the OES texture and updates the ST transform matrix.
     * Must be called once per frame, BEFORE [getTransformMatrix] and BEFORE [bind].
     */
    open fun latch() {
        if (isLoadedToHardware) {
            val st = surfaceTexture ?: return
            st.updateTexImage()
            // updateTexImage() binds the OES texture on the active unit without telling the cache.
            GlesBackend.state.noteTextureBound(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, mHardwareTextureID)
            st.getTransformMatrix(stMatrix)
        }
    }

    /** Returns the ST transform matrix updated by the most recent [latch] call. */
    open fun getTransformMatrix(): FloatArray = stMatrix

    override fun writeTextureToHardware() {
        // Nothing – the SurfaceTexture pushes frames itself.
    }

    /**
     * Called by [TextureManager.onReload] after context loss.
     * We must release the old [Surface] and [SurfaceTexture] here because [loadToHardware] will create
     * fresh ones; leaving the old ones alive leaks their native resources. The backend is kept.
     */
    override fun setNotLoadedToHardware() {
        releaseSurfaces()
        super.setNotLoadedToHardware()
    }

    private fun releaseSurfaces() {
        val s = surface ?: return
        val st = surfaceTexture
        surface = null
        surfaceTexture = null

        postDetachAndRelease(s, st, releaseBackend = false)
    }

    // The decoder may still be writing to the old Surface, so it is detached from the backend first, on the
    // main looper, and only then released (the Surface wraps the SurfaceTexture, so it goes first).
    // Releasing it while still attached abandons the decoder's output and the player stops with an error.
    // The backend goes last, after the surface it was writing to is fully torn down.
    private fun postDetachAndRelease(s: Surface?, st: SurfaceTexture?, releaseBackend: Boolean) {
        mainHandler.post {
            val backend = activeBackend

            if (releaseBackend) {
                activeBackend = null
            }

            try {
                backend?.setSurface(null)
            } catch (_: Exception) {
                // The backend may already be released.
            }

            s?.release()
            st?.release()

            if (releaseBackend) {
                backend?.release()
            }
        }
    }

    override fun loadToHardware() {
        // Release any lingering Surface and SurfaceTexture (safety net — normally cleared by
        // setNotLoadedToHardware, but guard against direct loadToHardware calls too).
        releaseSurfaces()

        mHardwareTextureID = GlesTextures.generate()
        // OES external textures must be bound to the OES target, with the filters they require.
        GlesTextures.setUpExternal(mHardwareTextureID)

        val st = SurfaceTexture(mHardwareTextureID)

        surfaceTexture = st

        // SurfaceTexture must be created on the GL thread (tied to the GL texture ID),
        // but the backend must be called on the main-thread looper.
        // The Surface is stored as a field — releasing it immediately would free the native
        // window before the backend's playback thread has a chance to configure its decoder against it.
        val s = Surface(st)

        surface = s

        mainHandler.post { activeBackend?.setSurface(s) }

        mUpdateOnHardwareNeeded = false
    }

    /**
     * A reload on a live context (e.g. returning to gameplay) keeps the SurfaceTexture: its frames come
     * from the backend and stay valid. Going through [unloadFromHardware] would release the backend.
     */
    override fun reloadToHardware() {
        if (isLoadedToHardware) {
            mUpdateOnHardwareNeeded = false
        } else {
            loadToHardware()
        }
    }

    override fun unloadFromHardware() {

        val st = surfaceTexture
        val s = surface

        isReleased = true
        surfaceTexture = null
        surface = null

        postDetachAndRelease(s, st, releaseBackend = true)

        super.unloadFromHardware()
    }

    /**
     * Called by [TextureManager] when it drops this texture without [unloadFromHardware]: the context was lost
     * while it waited to be unloaded, or it is released before its upload. The backend is released here. The
     * surfaces, if any, are already detached and released by [setNotLoadedToHardware].
     */
    override fun onDroppedWithoutUnload() {
        isReleased = true
        postDetachAndRelease(null, null, releaseBackend = true)
    }

    /** Binds the OES texture. Call [latch] first to update the frame and ST matrix. */
    override fun bind() {
        if (isLoadedToHardware) {
            GlesBackend.state.bindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, mHardwareTextureID)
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
