package com.osudroid.game

import com.reco1l.verktex.time.IFrameProcessableClock
import com.reco1l.verktex.time.Clock
import com.reco1l.verktex.time.DecouplingFrameClock
import com.reco1l.verktex.time.FrameClock
import com.reco1l.verktex.time.InterpolatingFrameClock
import com.reco1l.verktex.time.OffsetCorrectionFrameClock
import com.reco1l.verktex.time.OffsetFrameClock

/**
 * A clock intended to be the single source-of-truth for beatmap timing inside gameplay.
 *
 * It provides some functionality:
 *  - Optionally applies beatmap and user offsets.
 *  - Adjusts seek operations to account for any applied offsets (seeking in raw beatmap time values).
 */
class FramedBeatmapClock @JvmOverloads constructor(
    applyOffsets: Boolean,
    requireDecoupling: Boolean = false,
    source: Clock? = null
) : FrameClock(), IGameplayClock {
    private val decoupledTrack = DecouplingFrameClock(source).apply { allowDecoupling = requireDecoupling }
    private val interpolatedTrack = InterpolatingFrameClock(decoupledTrack).apply { driftRecoveryHalfLife = 0.08f }

    private val userGlobalOffsetClock: OffsetCorrectionFrameClock?
    private val userBeatmapOffsetClock: OffsetFrameClock?

    private val finalClockSource: FrameClock

    init {
        if (applyOffsets) {
            val global = OffsetCorrectionFrameClock(interpolatedTrack)
            val beatmap = OffsetFrameClock(global)

            userGlobalOffsetClock = global
            userBeatmapOffsetClock = beatmap
            finalClockSource = beatmap
        } else {
            userGlobalOffsetClock = null
            userBeatmapOffsetClock = null
            finalClockSource = interpolatedTrack
        }
    }

    override var userGlobalOffset
        get() = userGlobalOffsetClock?.offset ?: 0f
        set(value) {
            userGlobalOffsetClock?.offset = value
        }

    override var userBeatmapOffset
        get() = userBeatmapOffsetClock?.offset ?: 0f
        set(value) {
            userBeatmapOffsetClock?.offset = value
        }

    override val totalAppliedOffset
        get() = (userGlobalOffsetClock?.rateAdjustedOffset ?: 0f) + (userBeatmapOffsetClock?.offset ?: 0f)

    // FrameClock delegations to the final clock with offsets applied
    override val time by finalClockSource::time
    override val lastFrameTime by finalClockSource::lastFrameTime
    override val elapsedFrameTime by finalClockSource::elapsedFrameTime
    override val isRunning by finalClockSource::isRunning

    override fun processFrame() {
        (finalClockSource as IFrameProcessableClock).processFrame()
    }

    // IAdjustable / ISourceChangeable delegation to decoupledTrack
    override fun reset() {
        decoupledTrack.reset()
        (finalClockSource as IFrameProcessableClock).processFrame()
    }

    override fun start() {
        decoupledTrack.start()
        (finalClockSource as IFrameProcessableClock).processFrame()
    }

    override fun pause() {
        decoupledTrack.pause()
        (finalClockSource as IFrameProcessableClock).processFrame()
    }

    override fun seek(to: Float): Boolean {
        val success = decoupledTrack.seek(to - totalAppliedOffset)
        (finalClockSource as IFrameProcessableClock).processFrame()

        return success
    }

    override fun resetSpeedAdjustments() = decoupledTrack.resetSpeedAdjustments()

    override var rate by decoupledTrack::rate
    override val source by decoupledTrack::source

    override fun changeSource(source: Clock?) = decoupledTrack.changeSource(source)
}