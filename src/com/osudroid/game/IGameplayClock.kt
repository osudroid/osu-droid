package com.osudroid.game

import com.reco1l.verktex.time.IAdjustableClock
import com.reco1l.verktex.time.IFrameProcessableClock
import com.reco1l.verktex.time.ISourceChangeableClock

/**
 * An interface for clocks that can be used for beatmap timing in gameplay. Applies user and global offsets.
 */
interface IGameplayClock : IFrameProcessableClock, IAdjustableClock, ISourceChangeableClock {
    /**
     * The current time of this clock, in seconds.
     */
    val time: Float

    /**
     * The time elapsed since the previous frame, in seconds.
     */
    val elapsedFrameTime: Float

    /**
     * Whether this clock is running.
     */
    val isRunning: Boolean

    /**
     * The offset applied globally to all beatmaps, set via settings.
     */
    var userGlobalOffset: Float

    /**
     * The offset applied to the current beatmap, set via beatmap options.
     */
    var userBeatmapOffset: Float

    /**
     * The sum of applied offsets (global + beatmap).
     */
    val totalAppliedOffset: Float
}