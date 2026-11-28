package org.andengine.graphics.view

import android.graphics.SurfaceTexture
import android.view.Surface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Where a [RenderThread] tells its [PresentedFrameTracker] about surfaces and swaps. */
@RunWith(RobolectricTestRunner::class)
class RenderThreadPresentedFramesTest {

    private val log = CallLog()
    private val backend = FakeSurfaceBackend(log)
    private val renderer = RecordingFrameRenderer(log)
    private val pacing = FramePacing()
    private val source = LoggingFrameTimestampSource(log)

    // The clock stands still, so tracking never gives up for lack of presented frames.
    private val tracker = PresentedFrameTracker(source) { 0L }
    private lateinit var surfaceTexture: SurfaceTexture
    private lateinit var window: Surface
    private lateinit var thread: RenderThread

    @Before
    fun setUp() {
        surfaceTexture = SurfaceTexture(0)
        window = Surface(surfaceTexture)
        thread = RenderThread(backend, renderer, pacing, tracker) { throw AssertionError("vsync pacing is off") }
    }

    @After
    fun tearDown() {
        thread.requestExitAndWait()
        window.release()
        surfaceTexture.release()
    }

    private fun showWindow() {
        thread.surfaceCreated(window)
        thread.surfaceChanged(800, 480)
    }

    private fun runFrame(): List<String> {
        log.take()
        thread.runOneIterationForTest()
        return log.take()
    }

    private fun startTracking() {
        tracker.setEnabled(true)
        showWindow()
        runFrame()
        assertTrue(tracker.isActive)
    }

    @Test
    fun trackingOff_sourceIsNotTouched() {
        showWindow()
        runFrame()

        assertEquals(listOf("makeCurrent", "onDrawFrame", "present", "onFrameSwapped"), runFrame())
        assertFalse(tracker.isActive)
    }

    @Test
    fun trackingOn_startsOnTheCurrentSurface_andQueriesRightBeforeEveryPresent() {
        tracker.setEnabled(true)
        showWindow()

        assertEquals(
            listOf(
                "createContext", "createSurface", "makeCurrent", "onContextCreated", "onSurfaceChanged(800,480)",
                "setSwapInterval(1)", "onDrawFrame", "timestamps.start", "timestamps.query", "present",
                "onFrameSwapped"
            ),
            runFrame()
        )
        assertEquals(
            listOf("makeCurrent", "onDrawFrame", "timestamps.query", "present", "onFrameSwapped"),
            runFrame()
        )
    }

    @Test
    fun trackingOn_queriesAfterThePresentationTimeIsStamped() {
        pacing.presentationTimeEnabled = true
        startTracking()

        assertEquals(
            listOf("makeCurrent", "onDrawFrame", "setPresentationTime", "timestamps.query", "present", "onFrameSwapped"),
            runFrame()
        )
    }

    @Test
    fun enabledWhileRunning_startsOnTheNextFrame() {
        showWindow()
        runFrame()

        tracker.setEnabled(true)

        assertEquals(
            listOf("makeCurrent", "onDrawFrame", "timestamps.start", "timestamps.query", "present", "onFrameSwapped"),
            runFrame()
        )
    }

    @Test
    fun pause_stopsTrackingWithoutTouchingTheSource_andResumeStartsItOnTheNewSurface() {
        startTracking()

        thread.onPause()
        assertFalse(thread.runOneIterationForTest())
        // The surface is going away, so the source is not asked to stop.
        assertEquals(listOf("destroySurface"), log.take())
        assertFalse(tracker.isActive)

        thread.onResume()
        val resumed = runFrame()

        assertTrue(resumed.toString(), resumed.indexOf("createSurface") in 0 until resumed.indexOf("timestamps.start"))
        assertTrue(resumed.toString(), resumed.indexOf("makeCurrent") in 0 until resumed.indexOf("timestamps.start"))
        assertEquals(resumed.toString(), resumed.indexOf("timestamps.query") + 1, resumed.indexOf("present"))
        assertFalse("timestamps.stop" in resumed)
        assertTrue(tracker.isActive)
    }

    @Test
    fun windowDestroyed_stopsTracking() {
        startTracking()

        thread.surfaceDestroyed()
        assertFalse(thread.runOneIterationForTest())

        assertEquals(listOf("destroySurface"), log.take())
        assertFalse(tracker.isActive)
    }

    @Test
    fun newWindow_restartsTrackingOnItsSurface() {
        startTracking()

        thread.surfaceCreated(window)
        val frame = runFrame()

        assertEquals(listOf("destroySurface", "createSurface"), frame.take(2))
        assertTrue(frame.toString(), "timestamps.start" in frame)
        assertFalse("timestamps.stop" in frame)
        assertTrue(tracker.isActive)
    }

    @Test
    fun contextLostOnPresent_stopsTracking_andTheNextFrameRestartsIt() {
        startTracking()
        backend.presentResults.add(PresentResult.CONTEXT_LOST)

        val lost = runFrame()
        assertEquals(
            listOf("makeCurrent", "onDrawFrame", "timestamps.query", "present", "destroySurface", "destroyContext"),
            lost
        )
        assertFalse(tracker.isActive)

        val recovered = runFrame()
        assertTrue(recovered.toString(), recovered.indexOf("createSurface") in 0 until recovered.indexOf("timestamps.start"))
        assertTrue(tracker.isActive)
    }

    @Test
    fun surfaceLostOnPresent_stopsTracking_untilTheNextWindow() {
        startTracking()
        backend.presentResults.add(PresentResult.SURFACE_LOST)

        runFrame()
        assertFalse(tracker.isActive)

        thread.surfaceCreated(window)
        assertTrue("timestamps.start" in runFrame())
        assertTrue(tracker.isActive)
    }

    @Test
    fun makeCurrentFails_stopsTracking() {
        startTracking()
        backend.makeCurrentResults.add(false)

        assertFalse(thread.runOneIterationForTest())

        assertEquals(listOf("makeCurrent", "destroySurface"), log.take())
        assertFalse(tracker.isActive)
    }

    @Test
    fun createSurfaceFails_doesNotTouchTheSource() {
        tracker.setEnabled(true)
        backend.createSurfaceResults.add(false)
        showWindow()

        assertFalse(thread.runOneIterationForTest())

        assertEquals(listOf("createContext", "createSurface"), log.take())
        assertFalse(tracker.isActive)
    }

    @Test
    fun recreateContext_restartsTrackingOnTheNewSurface() {
        startTracking()

        thread.requestRecreateContext()
        val frame = runFrame()

        assertEquals(listOf("destroySurface", "destroyContext", "createContext", "createSurface"), frame.take(4))
        assertTrue(frame.toString(), "timestamps.start" in frame)
        assertFalse("timestamps.stop" in frame)
    }

    @Test
    fun sizeChange_keepsTracking() {
        startTracking()

        thread.surfaceChanged(1280, 720)

        assertEquals(
            listOf(
                "makeCurrent", "onSurfaceChanged(1280,720)", "onDrawFrame", "timestamps.query", "present",
                "onFrameSwapped"
            ),
            runFrame()
        )
    }

    @Test
    fun exit_stopsTracking_soTheNextThreadStartsOver() {
        backend.presentDelayMillis = 1
        val firstFrame = CountDownLatch(1)
        renderer.onSwapped = Runnable { firstFrame.countDown() }
        tracker.setEnabled(true)
        showWindow()
        thread.start()
        assertTrue(firstFrame.await(2, TimeUnit.SECONDS))

        thread.requestExitAndWait()

        assertFalse(thread.isAlive)
        assertFalse(tracker.isActive)

        // The tracker outlives the thread, as it does in RenderSurfaceView.
        log.take()
        thread = RenderThread(backend, renderer, pacing, tracker) { throw AssertionError("vsync pacing is off") }
        showWindow()
        val frame = runFrame()

        assertTrue(frame.toString(), frame.indexOf("createSurface") in 0 until frame.indexOf("timestamps.start"))
        assertTrue(tracker.isActive)
    }

    @Test
    fun debugFrameDelay_stallsEveryNthFrame() {
        pacing.setDebugFrameDelay(2, 60)
        showWindow()
        runFrame()

        val start = System.nanoTime()
        runFrame()
        val elapsedMillis = (System.nanoTime() - start) / 1_000_000L

        // Only a lower bound, with some slack for the granularity of the sleep.
        assertTrue("elapsed $elapsedMillis ms", elapsedMillis >= 50)
    }

    private class LoggingFrameTimestampSource(private val log: CallLog) : FrameTimestampSource {

        private var nextFrameId = 1L

        override fun start(): Boolean {
            log.add("timestamps.start")
            return true
        }

        override fun stop() {
            log.add("timestamps.stop")
        }

        override fun queryAndGetNextFrameId(frameIds: LongArray, count: Int, results: LongArray): Long {
            log.add("timestamps.query")

            for (i in 0 until count) {
                results[i] = FrameTimestampSource.RESULT_PENDING
            }

            return nextFrameId++
        }
    }
}
