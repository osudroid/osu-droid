package com.osudroid

import com.osudroid.testing.RecordingGl
import org.andengine.engine.CountingEngineLock
import org.andengine.engine.Engine
import org.andengine.engine.camera.Camera
import org.andengine.engine.options.EngineOptions
import org.andengine.engine.options.ScreenOrientation
import org.andengine.engine.options.resolutionpolicy.FillResolutionPolicy
import org.andengine.graphics.DrawContext
import org.andengine.graphics.gles.GlesLegacyRestorers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FrameLimiterConfigurationTest {

    @After
    fun tearDown() {
        GlesLegacyRestorers.clearForTest()
    }

    private fun assertConfiguration(
        mode: FrameLimiterMode,
        refreshRate: Float,
        vsync: Boolean,
        presentationTime: Boolean,
        choreographer: Boolean,
        releaseAfterSwap: Boolean,
        maximumUpdateHz: Float,
        frameRate: Float,
        performanceHints: Boolean
    ) {
        assertEquals(
            FrameLimiterConfiguration(
                vsync, presentationTime, choreographer, releaseAfterSwap, maximumUpdateHz, frameRate, performanceHints
            ),
            FrameLimiterConfiguration.of(mode, refreshRate)
        )
    }

    @Test
    fun vsync_at60Hz() {
        assertConfiguration(FrameLimiterMode.VSync, 60f, vsync = true, presentationTime = false, choreographer = false, releaseAfterSwap = false, maximumUpdateHz = 1000f, frameRate = 60f, performanceHints = true)
    }

    @Test
    fun vsyncLowLatency_at120Hz() {
        assertConfiguration(FrameLimiterMode.VSyncLowLatency, 120f, vsync = true, presentationTime = true, choreographer = true, releaseAfterSwap = true, maximumUpdateHz = 1000f, frameRate = 120f, performanceHints = false)
    }

    @Test
    fun twiceRefreshRate_at60Hz() {
        assertConfiguration(FrameLimiterMode.RefreshRate2x, 60f, vsync = false, presentationTime = true, choreographer = false, releaseAfterSwap = false, maximumUpdateHz = 120f, frameRate = 120f, performanceHints = true)
    }

    @Test
    fun fourTimesRefreshRate_at60Hz() {
        assertConfiguration(FrameLimiterMode.RefreshRate4x, 60f, vsync = false, presentationTime = true, choreographer = false, releaseAfterSwap = false, maximumUpdateHz = 240f, frameRate = 240f, performanceHints = true)
    }

    @Test
    fun eightTimesRefreshRate_at144Hz_isCappedByTheHardLimit() {
        assertConfiguration(FrameLimiterMode.RefreshRate8x, 144f, vsync = false, presentationTime = true, choreographer = false, releaseAfterSwap = false, maximumUpdateHz = 1000f, frameRate = 1000f, performanceHints = true)
    }

    @Test
    fun unlimited() {
        assertConfiguration(FrameLimiterMode.Unlimited, 60f, vsync = false, presentationTime = true, choreographer = false, releaseAfterSwap = false, maximumUpdateHz = 1000f, frameRate = 1000f, performanceHints = true)
    }

    @Test
    fun frameLimiter_refreshRateChange_updatesLimit() {
        assertEquals(240f, FrameLimiterConfiguration.of(FrameLimiterMode.RefreshRate4x, 60f).maximumUpdateHz)
        assertEquals(480f, FrameLimiterConfiguration.of(FrameLimiterMode.RefreshRate4x, 120f).maximumUpdateHz)
    }

    @Test
    fun vsync_refreshRateChange_updatesFrameRate() {
        assertEquals(60f, FrameLimiterConfiguration.of(FrameLimiterMode.VSync, 60f).frameRate)
        assertEquals(120f, FrameLimiterConfiguration.of(FrameLimiterMode.VSync, 120f).frameRate)
    }

    @Test
    fun frameLimiter_switchingModes_neverStrandsUpdate() {
        RecordingGl().install()
        val lock = CountingEngineLock()
        val engine = Engine(
            EngineOptions(true, ScreenOrientation.LANDSCAPE_FIXED, FillResolutionPolicy(), Camera(0f, 0f, 800f, 480f))
                .also { it.setEngineLock(lock) }
        )

        fun drawFrame(mode: FrameLimiterMode) {
            engine.setReleaseUpdateAfterSwap(FrameLimiterConfiguration.of(mode, 60f).releaseUpdateAfterSwap)
            lock.handOverToDraw()
            engine.onDrawFrame(DrawContext())
        }

        // The low latency frame is never swapped before the setting changes back to plain vertical sync.
        drawFrame(FrameLimiterMode.VSyncLowLatency)
        drawFrame(FrameLimiterMode.VSync)
        engine.onFrameSwapped()

        assertTrue(lock.updateMayRun())
        assertEquals(1, lock.released)
    }
}
