package com.reco1l.andengine.texture

import android.os.Looper
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.osudroid.testing.RecordingGl
import org.andengine.opengl.texture.TextureManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLog

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
class VideoTextureTest {

    private val playerCalls = ArrayList<String>()
    private val surfaces = ArrayList<Surface>()
    private val surfacesValidWhenSet = ArrayList<Boolean>()
    private val surfacesValidWhenDetached = ArrayList<Boolean>()

    // The listener the texture hands to its first backend.
    private var listener: VideoBackendListener? = null

    private fun player(): (VideoBackendListener) -> VideoBackend = { backendListener ->
        listener = backendListener

        object : VideoBackend {
            override val currentPositionMs = 0L

            override fun setSurface(surface: Surface?) {
                if (surface == null) {
                    playerCalls += "detachSurface"
                    // Whether the surface was still valid when the player let go of it.
                    surfacesValidWhenDetached += surfaces.lastOrNull()?.isValid ?: false
                } else {
                    playerCalls += "setSurface"
                    // Whether the surface was still valid when the player got it.
                    surfaces += surface
                    surfacesValidWhenSet += surface.isValid
                }
            }

            override fun play() {
                playerCalls += "play"
            }

            override fun pause() {
                playerCalls += "pause"
            }

            override fun seekTo(positionMs: Long) {
                playerCalls += "seekTo"
            }

            override fun setSpeed(speed: Float) {
                playerCalls += "setSpeed"
            }

            override fun release() {
                playerCalls += "release"
            }
        }
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    // How often the texture started a fallback, read from its log.
    private fun fallbacksStarted() =
        ShadowLog.getLogsForTag("VideoTexture").count { it.msg.startsWith("Falling back to FFmpeg") }

    @Before
    fun setUp() {
        RecordingGl().install()
        ShadowLog.clear()
    }

    @Test
    fun reloadOnLiveContext_keepsPlayerAndStopsReloading() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)
        manager.updateTextures()
        idleMain()
        assertTrue(texture.isLoadedToHardware)
        val id = texture.hardwareTextureID

        // Returning to gameplay reloads every loaded texture on the live context.
        manager.reloadLoadedTextures()
        repeat(3) {
            manager.updateTextures()
            idleMain()
        }

        assertEquals(0, playerCalls.count { it == "release" })
        assertFalse(texture.isUpdateOnHardwareNeeded)
        assertTrue(texture.isLoadedToHardware)
        assertEquals(id, texture.hardwareTextureID)
    }

    @Test
    fun contextLoss_recreatesSurfaceWithoutReleasingPlayer() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)
        manager.updateTextures()
        idleMain()

        manager.onReload()
        repeat(2) {
            manager.updateTextures()
            idleMain()
        }

        assertEquals(0, playerCalls.count { it == "release" })
        assertEquals(2, playerCalls.count { it == "setSurface" })
        // The old surface is detached from the player while still valid, before the new one is set;
        // releasing it while attached would abandon the decoder's output and stop playback.
        assertEquals(listOf("setSurface", "detachSurface", "setSurface"),
            playerCalls.filter { it == "setSurface" || it == "detachSurface" })
        assertEquals(listOf(true), surfacesValidWhenDetached)
        assertEquals(listOf(true, true), surfacesValidWhenSet)
        // The surface of the lost context is released, the new one stays valid.
        assertEquals(2, surfaces.size)
        assertFalse(surfaces[0].isValid)
        assertTrue(surfaces[1].isValid)
        assertTrue(texture.isLoadedToHardware)
        assertFalse(texture.isUpdateOnHardwareNeeded)
    }

    @Test
    fun contextLossWhileUnloadQueued_releasesPlayerOnce() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)
        manager.updateTextures()
        idleMain()

        // Leaving the beatmap queues the unload; the context is lost before the next frame runs it.
        manager.unloadTexture(texture)
        manager.onReload()
        repeat(2) {
            manager.updateTextures()
            idleMain()
        }

        assertEquals(1, playerCalls.count { it == "release" })
        // The surface is detached before the player goes, and nothing is attached again.
        assertEquals(listOf("setSurface", "detachSurface", "detachSurface", "release"),
            playerCalls.filter { it == "setSurface" || it == "detachSurface" || it == "release" })
        assertEquals(1, surfaces.size)
        assertFalse(surfaces[0].isValid)
        assertFalse(texture.isLoadedToHardware)
    }

    @Test
    fun releaseBeforeFirstUpload_releasesPlayerOnce() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)

        // Released before the frame that would upload it.
        manager.unloadTexture(texture)
        repeat(2) {
            manager.updateTextures()
            idleMain()
        }

        assertEquals(1, playerCalls.count { it == "release" })
        assertEquals(0, playerCalls.count { it == "setSurface" })
        assertTrue(surfaces.isEmpty())
        assertFalse(texture.isLoadedToHardware)
    }

    @Test
    fun playbackCommands_reachThePlayer() {
        val texture = VideoTexture("video.mp4", player())
        idleMain()

        texture.setPlaybackSpeed(1.5f)
        texture.seekTo(1000)
        texture.play()
        texture.pause()

        assertEquals(listOf("setSpeed", "seekTo", "play", "pause"), playerCalls)
    }

    @Test
    fun fallback_releasesFirstPlayerOnce_andKeepsTheSurfaceForTheNextOne() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)
        manager.updateTextures()
        idleMain()

        // The first player cannot show the video. It is detached and released, and its surface stays valid
        // for the player that takes over.
        listener!!.onFallbackNeeded(VideoFallbackReason.UnsupportedVideoTrack, "video/x-vp6")
        listener!!.onFallbackNeeded(VideoFallbackReason.PlayerError, "again")

        assertEquals(1, fallbacksStarted())
        assertEquals(listOf("setSurface", "detachSurface", "release"), playerCalls)
        assertEquals(listOf(true), surfacesValidWhenDetached)
        assertTrue(surfaces[0].isValid)
        assertTrue(texture.isLoadedToHardware)

        // Commands that arrive while no player is active are not sent to the released one.
        texture.play()
        texture.seekTo(500)

        // Unloading afterward tears the surface down without releasing the first player again.
        manager.unloadTexture(texture)
        repeat(2) {
            manager.updateTextures()
            idleMain()
        }

        assertEquals(listOf("setSurface", "detachSurface", "release"), playerCalls)
        assertFalse(surfaces[0].isValid)
        assertFalse(texture.isLoadedToHardware)
    }

    @Test
    fun fallbackAfterUnload_isIgnored() {
        val manager = TextureManager()
        val texture = VideoTexture("video.mp4", player())
        manager.loadTexture(texture)
        manager.updateTextures()
        idleMain()

        manager.unloadTexture(texture)
        repeat(2) {
            manager.updateTextures()
            idleMain()
        }

        // A late error of the released player must not start another one.
        listener!!.onFallbackNeeded(VideoFallbackReason.PlayerError, "late")
        idleMain()

        assertEquals(0, fallbacksStarted())
        assertEquals(listOf("setSurface", "detachSurface", "release"), playerCalls)
    }
}
