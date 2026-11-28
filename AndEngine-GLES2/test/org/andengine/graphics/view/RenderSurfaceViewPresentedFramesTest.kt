package org.andengine.graphics.view

import org.andengine.engine.Engine
import org.andengine.engine.camera.Camera
import org.andengine.engine.options.EngineOptions
import org.andengine.engine.options.ScreenOrientation
import org.andengine.engine.options.resolutionpolicy.FillResolutionPolicy
import org.andengine.graphics.gles.GlesLegacyRestorers
import org.andengine.graphics.gles.installRecordingGL
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class RenderSurfaceViewPresentedFramesTest {

    private class RecordingEngine(options: EngineOptions) : Engine(options) {
        var tracker: PresentedFrameTracker? = null

        override fun setPresentedFrameTracker(pTracker: PresentedFrameTracker?) {
            tracker = pTracker
            super.setPresentedFrameTracker(pTracker)
        }
    }

    private lateinit var engine: RecordingEngine
    private lateinit var view: RenderSurfaceView

    @Before
    fun setUp() {
        installRecordingGL()
        engine = RecordingEngine(
            EngineOptions(true, ScreenOrientation.LANDSCAPE_FIXED, FillResolutionPolicy(), Camera(0f, 0f, 800f, 480f))
        )
        view = RenderSurfaceView(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() {
        GlesLegacyRestorers.clearForTest()
    }

    @Test
    fun setRenderer_handsTheViewsTrackerToTheEngine() {
        // The view is not attached to a window, so no render thread starts.
        view.setRenderer(engine, null)

        assertSame(view.presentedFrameTracker, engine.tracker)
    }

    @Test
    fun setDebugFrameDelay_reachesTheFramePacingOfTheRenderThread() {
        view.setDebugFrameDelay(30, 12)

        assertEquals(30, view.framePacing.debugFrameDelayInterval)
        assertEquals(12, view.framePacing.debugFrameDelayMillis)
    }
}
