package com.osudroid.ui

import com.edlplan.framework.easing.Easing
import com.reco1l.framework.Color4
import com.osudroid.math.Interpolation
import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.ui.control.*
import com.reco1l.verktex.ui.form.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import com.reco1l.framework.math.Vec4
import java.util.Formatter
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import org.anddev.andengine.util.annotation.UpdateThread
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.GlobalManager.getInstance as getGlobal

/**
 * Represents an FPS counter.
 */
class FPSCounter : Text() {
    private val updateClock
        get() = UIEngine.current.clock

    private val presentedClock
        get() = UIEngine.current.presentedClock

    @UpdateThread
    private var isTrackingPresentedFrames = false

    @UpdateThread
    private var wasUsingPresentedClock = false

    //region Counting logic

    /**
     * The current frame rate.
     */
    var displayedFpsCount = 0f
        private set

    /**
     * The average frame time in seconds.
     */
    var displayedFrameTime = 0f
        private set

    private var aimFPS = 0f

    private val dampTime = 0.1f

    private val stringBuilder = StringBuilder(24)
    private val formatter = Formatter(stringBuilder, Locale.US)

    //endregion

    //region Display logic

    private var lastDisplayedFps = 0
    private var lastDisplayedFrameTime = 0f

    private var timeSinceLastUpdate = 0f
    private val updateInterval = 0.1f

    private var isDisplayed = false
    private var timeSinceLastSignificantChange = 0f
    private var wasVisible = false

    private val idleAlpha = 0.7f
    private val displayTimeout = 2f
    private val fadeDuration = 0.3f

    private val minimumTextColor = Color4(0xed1121)
    private val middleTextColor = Color4(0xebc247)
    private val maximumTextColor = Color4(0xccff99)

    init {
        font = ResourceManager.getInstance().getFont("smallFont")
        padding = Vec4(6f, 4f)
        anchor = Anchor.BottomRight
        origin = Anchor.BottomRight
        alignment = Anchor.Center

        background = Box().apply {
            cornerRadius = 8f
            applyTheme = {
                color = it.accentColor * 0.1f
                alpha = 0.8f
            }
        }
    }

    override fun onManagedUpdate(deltaTimeSec: Float) {
        isVisible = Config.isShowFPS()

        updatePresentedFrameTracking()

        if (isVisible) {
            if (!wasVisible) {
                requestDisplay()
            }

            wasVisible = true
            timeSinceLastSignificantChange += updateClock.timeInfo.elapsed

            updateFPS()

            if (isDisplayed && timeSinceLastSignificantChange > displayTimeout) {
                fadeTo(idleAlpha, fadeDuration, Easing.OutQuint)
                isDisplayed = false
            }
        } else {
            wasVisible = false
        }

        super.onManagedUpdate(deltaTimeSec)
    }

    private fun requestDisplay() {
        timeSinceLastSignificantChange = 0f

        if (!isDisplayed) {
            fadeIn(fadeDuration, Easing.OutQuint)
            isDisplayed = true
        }
    }

    private fun updatePresentedFrameTracking() {
        val shouldTrack = isVisible && Config.getFrameLimiter().isVSync

        if (shouldTrack != isTrackingPresentedFrames) {
            isTrackingPresentedFrames = shouldTrack
            getGlobal().mainActivity.setPresentedFrameTrackingEnabled(shouldTrack)
        }
    }

    private fun updateFPS() {
        // The presented clock's window must cover exactly one update, whichever clock is displayed.
        presentedClock.processFrame()

        val elapsedUpdateFrameTime = updateClock.elapsedFrameTime

        // If the game goes into a suspended state (i.e., debugger attached), we want to ignore really long periods of
        // no processing.
        if (elapsedUpdateFrameTime > 10) {
            return
        }

        val fpsClock = if (
            FPSCounterRules.usesPresentedClock(
                isTrackingPresentedFrames,
                presentedClock.isAvailable,
                presentedClock.framesPerSecond
            )
        ) presentedClock else updateClock

        val isPresentedClockUsed = fpsClock === presentedClock
        val hasSourceChanged = isPresentedClockUsed != wasUsingPresentedClock

        wasUsingPresentedClock = isPresentedClockUsed

        // Handle the case where the window has become inactive (we want to show the FPS as it is changing, even if it
        // is not an outlier).
        val aimRatesChanged = updateAimFPS() or hasSourceChanged
        val hasUpdateSpike = FPSCounterRules.isFrameTimeSpike(displayedFrameTime, elapsedUpdateFrameTime)
        val hasFpsSpike = isPresentedClockUsed &&
            FPSCounterRules.isFpsSpike(displayedFpsCount, presentedClock.longestFrameTime)

        displayedFrameTime = Interpolation.dampContinuously(
            displayedFrameTime,
            elapsedUpdateFrameTime,
            if (hasUpdateSpike) 0f else dampTime,
            elapsedUpdateFrameTime
        )

        displayedFpsCount = when {
            // Show spike time using the raw longest gap, to account for `framesPerSecond` being so averaged spike
            // frames do not show.
            hasFpsSpike -> 1f / presentedClock.longestFrameTime
            !isPresentedClockUsed && hasUpdateSpike -> 1f / elapsedUpdateFrameTime
            else -> Interpolation.dampContinuously(
                displayedFpsCount,
                fpsClock.framesPerSecond,
                dampTime,
                updateClock.timeInfo.elapsed
            )
        }

        // Force update if we are below the target by a certain threshold.
        val hasSignificantChanges = aimRatesChanged || hasUpdateSpike || hasFpsSpike ||
            FPSCounterRules.isBelowTarget(displayedFpsCount, displayedFrameTime, aimFPS)

        if (hasSignificantChanges) {
            requestDisplay()
        }

        timeSinceLastUpdate += updateClock.timeInfo.elapsed

        if (!hasSignificantChanges && timeSinceLastUpdate < updateInterval) {
            return
        }

        val displayedFps = displayedFpsCount.roundToInt()
        val isHighPrecision = displayedFrameTime < 0.01f
        val displayedMs = displayedFrameTime * 1000

        val roundedFrameTime = if (isHighPrecision) {
            (displayedMs * 10).roundToInt() / 10f
        } else {
            displayedMs.roundToInt().toFloat()
        }

        if (!hasSignificantChanges && displayedFps == lastDisplayedFps && roundedFrameTime == lastDisplayedFrameTime) {
            return
        }

        timeSinceLastUpdate = 0f
        lastDisplayedFps = displayedFps
        lastDisplayedFrameTime = roundedFrameTime

        stringBuilder.setLength(0)

        formatter.format(
            "%.${if (isHighPrecision) "1" else "0"}f ms | %d FPS",
            displayedMs,
            displayedFps
        )

        text = stringBuilder.toString()

        updateColor()
    }

    private fun updateAimFPS(): Boolean {
        val refreshRate = getGlobal().mainActivity.refreshRate

        val newAimFPS = if (updateClock.throttling && updateClock.maximumUpdateHz > 0) {
            min(updateClock.maximumUpdateHz, refreshRate)
        } else {
            refreshRate
        }

        if (aimFPS != newAimFPS) {
            aimFPS = newAimFPS
            return true
        }

        return false
    }

    private fun updateColor() {
        val performanceRatio = displayedFpsCount / aimFPS
        val red: Float
        val green: Float
        val blue: Float

        if (performanceRatio < 0.5f) {
            val t = (performanceRatio / 0.5f).coerceIn(0f, 1f)

            red = Interpolation.linear(minimumTextColor.red, middleTextColor.red, t)
            green = Interpolation.linear(minimumTextColor.green, middleTextColor.green, t)
            blue = Interpolation.linear(minimumTextColor.blue, middleTextColor.blue, t)
        } else {
            val t = ((performanceRatio - 0.5f) / 0.4f).coerceIn(0f, 1f)

            red = Interpolation.linear(middleTextColor.red, maximumTextColor.red, t)
            green = Interpolation.linear(middleTextColor.green, maximumTextColor.green, t)
            blue = Interpolation.linear(middleTextColor.blue, maximumTextColor.blue, t)
        }

        setColor(red, green, blue)
    }

    //endregion

    //region Reset

    override fun reset() {
        super.reset()

        displayedFpsCount = 0f
        displayedFrameTime = 0f
        lastDisplayedFps = 0
        lastDisplayedFrameTime = 0f
        timeSinceLastUpdate = 0f
        isDisplayed = false
        timeSinceLastSignificantChange = 0f
        wasVisible = false
        wasUsingPresentedClock = false
    }

    //endregion
}