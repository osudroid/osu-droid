package org.andengine.engine

import org.andengine.engine.Engine.EngineLock
import org.andengine.engine.camera.Camera
import org.andengine.engine.options.EngineOptions
import org.andengine.engine.options.ScreenOrientation
import org.andengine.engine.options.resolutionpolicy.FillResolutionPolicy
import org.andengine.graphics.DrawContext
import org.andengine.graphics.gles.GlesLegacyRestorers
import org.andengine.graphics.gles.installRecordingGL
import org.andengine.graphics.view.FrameTimestampSource
import org.andengine.graphics.view.PresentedFrameBatch
import org.andengine.graphics.view.PresentedFrameTracker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EnginePresentedFramesTest {

    private class RecordingEngine(options: EngineOptions, private val lock: EngineLock) : Engine(options) {
        val events = ArrayList<String>()

        override fun onPresentedFrames(pBatch: PresentedFrameBatch) {
            // The update is parked for as long as the lock says "drawing" and this thread holds it.
            events.add("presentedFrames(updateHeldBack=${lock.mDrawing.get() && lock.isHeldByCurrentThread})")
        }

        override fun onDrawScene(pDrawContext: DrawContext, pCamera: Camera) {
            events.add("drawScene")
        }
    }

    /** The engine only drains the tracker, which never reaches its source. */
    private object UnusedSource : FrameTimestampSource {
        override fun start(): Boolean = throw AssertionError("not expected")

        override fun stop(): Unit = throw AssertionError("not expected")

        override fun queryAndGetNextFrameId(frameIds: LongArray, count: Int, results: LongArray): Long =
            throw AssertionError("not expected")
    }

    private lateinit var lock: EngineLock
    private lateinit var engine: RecordingEngine

    @Before
    fun setUp() {
        installRecordingGL()
        lock = EngineLock(false)
        engine = RecordingEngine(
            EngineOptions(true, ScreenOrientation.LANDSCAPE_FIXED, FillResolutionPolicy(), Camera(0f, 0f, 800f, 480f))
                .also { it.setEngineLock(lock) },
            lock
        )
    }

    @After
    fun tearDown() {
        GlesLegacyRestorers.clearForTest()
    }

    private fun drawFrame() {
        // Hands the frame to the draw side, the way a finished update tick does.
        lock.lock()
        try {
            lock.notifyCanDraw()
        } finally {
            lock.unlock()
        }
        engine.onDrawFrame(DrawContext())
    }

    @Test
    fun withoutTracker_nothingIsHandedOver() {
        drawFrame()

        assertEquals(listOf("drawScene"), engine.events)
    }

    @Test
    fun withTracker_handsOverOncePerFrame_beforeDrawing_whileTheUpdateIsHeldBack() {
        engine.setPresentedFrameTracker(PresentedFrameTracker(UnusedSource) { 0L })

        drawFrame()
        drawFrame()

        assertEquals(
            listOf(
                "presentedFrames(updateHeldBack=true)", "drawScene",
                "presentedFrames(updateHeldBack=true)", "drawScene"
            ),
            engine.events
        )
    }

    @Test
    fun withTracker_releaseAfterSwap_handsOverTheSameWay() {
        engine.setPresentedFrameTracker(PresentedFrameTracker(UnusedSource) { 0L })
        engine.setReleaseUpdateAfterSwap(true)

        drawFrame()
        engine.onFrameSwapped()

        assertEquals(listOf("presentedFrames(updateHeldBack=true)", "drawScene"), engine.events)
    }
}
