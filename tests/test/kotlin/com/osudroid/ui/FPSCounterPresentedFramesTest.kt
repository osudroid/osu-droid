package com.osudroid.ui

import com.osudroid.FrameLimiterMode
import com.osudroid.testing.RecordingGl
import com.osudroid.testing.disposeTestFontAndMasks
import com.osudroid.testing.endOpenPass
import com.osudroid.testing.installTestFontAndMasks
import com.rian.andengine.timing.ManualClock
import com.rian.andengine.timing.PresentedFrameClock
import com.rian.andengine.timing.ThrottledFrameClock
import org.andengine.graphics.shape.ShapeMasks
import org.andengine.graphics.text.Font
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nsu.ccfit.zuev.osu.Config

@RunWith(RobolectricTestRunner::class)
class FPSCounterPresentedFramesTest {

    private lateinit var font: Font
    private lateinit var masks: ShapeMasks
    private lateinit var source: ManualClock
    private lateinit var clock: ThrottledFrameClock
    private lateinit var presentedClock: PresentedFrameClock
    private lateinit var counter: FPSCounter
    private lateinit var previousFrameLimiter: FrameLimiterMode
    private val trackingRequests = ArrayList<Boolean>()
    private var wasShowingFps = true

    @Before
    fun setUp() {
        RecordingGl().install()
        val fixture = installTestFontAndMasks()
        font = fixture.font
        masks = fixture.masks

        wasShowingFps = Config.isShowFPS()
        previousFrameLimiter = Config.getFrameLimiter()
        Config.setShowFPS(true)
        Config.setFrameLimiter(FrameLimiterMode.VSync)

        source = ManualClock().apply { isRunning = true }
        clock = ThrottledFrameClock().apply { throttling = false }
        clock.changeSource(source)
        presentedClock = PresentedFrameClock()
        counter = FPSCounter(
            { clock },
            FPSCounter.RefreshRateSource { 120f },
            false,
            { presentedClock },
            FPSCounter.PresentedFrameTracking { trackingRequests += it }
        )
        counter.updateClock(clock)
    }

    @After
    fun tearDown() {
        Config.setShowFPS(wasShowingFps)
        Config.setFrameLimiter(previousFrameLimiter)
        endOpenPass()
        disposeTestFontAndMasks(font, masks)
    }

    // Advances the update clock by 16 ms per frame, the way the engine does before the scene updates.
    private fun runFrames(count: Int) {
        repeat(count) {
            source.currentTime += 0.016f
            clock.processFrame()
            counter.onUpdate(0.016f)
        }
    }

    @Test
    fun tracking_followsVisibilityAndFrameLimiter() {
        runFrames(1)
        assertEquals(listOf(true), trackingRequests)

        Config.setShowFPS(false)
        runFrames(1)
        assertEquals(listOf(true, false), trackingRequests)

        // Shown again, but without vertical sync the rendered rate is what counts.
        Config.setShowFPS(true)
        Config.setFrameLimiter(FrameLimiterMode.Unlimited)
        runFrames(1)
        assertEquals(listOf(true, false), trackingRequests)

        Config.setFrameLimiter(FrameLimiterMode.VSyncLowLatency)
        runFrames(1)
        assertEquals(listOf(true, false, true), trackingRequests)
    }

    @Test
    fun updateRate_isShown_whileNoPresentedFramesArrive() {
        runFrames(200)

        // 16 ms updates.
        assertEquals(63f, counter.displayedFpsCount, 3f)
    }

    @Test
    fun presentedRate_isShown_onceThePresentedClockReportsOne() {
        presentedClock.isAvailable = true
        var presentTime = 1_000_000_000L

        // Two presented frames, 8 ms apart, for every 16 ms update.
        repeat(200) {
            repeat(2) {
                presentedClock.onFramePresented(presentTime)
                presentTime += 8_000_000L
            }
            runFrames(1)
        }

        assertEquals(125f, counter.displayedFpsCount, 3f)
    }
}
