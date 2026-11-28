package com.osudroid

import kotlin.math.min

/**
 * How the render surface, the engine and the update clock are configured for a [FrameLimiterMode].
 */
data class FrameLimiterConfiguration(
    /** Whether buffer swaps wait for the display's vertical sync. */
    val vsync: Boolean,
    /** Whether every frame carries an explicit presentation time. */
    val presentationTime: Boolean,
    /** Whether a Choreographer callback paces the render loop instead of the swap interval. */
    val choreographerPacing: Boolean,
    /** Whether the next update only starts once the frame has been swapped. */
    val releaseUpdateAfterSwap: Boolean,
    /** The update rate cap of the update clock. */
    val maximumUpdateHz: Float,
    /** The rate the render loop runs at. */
    val frameRate: Float,
    /** Whether the work of each frame is reported to the system's performance hint manager. */
    val performanceHints: Boolean
) {
    companion object {
        /**
         * The maximum limit of the update rate, regardless of the frame limiter mode.
         */
        const val MAXIMUM_UPDATE_HZ = 1000f

        /**
         * The configuration for a frame limiter mode.
         *
         * @param mode The frame limiter mode.
         * @param refreshRate The current refresh rate of the display, which the refresh rate multiples scale with.
         */
        @JvmStatic
        fun of(mode: FrameLimiterMode, refreshRate: Float): FrameLimiterConfiguration {
            val isLowLatency = mode == FrameLimiterMode.VSyncLowLatency
            val isVsync = mode.isVSync
            val refreshRateMultiple = mode.refreshRateMultiple

            // With vertical sync on, the display paces the loop and the hard limit is never reached. Without it,
            // the clock is the only thing pacing the loop.
            val maximumUpdateHz =
                if (refreshRateMultiple > 0) min(refreshRate * refreshRateMultiple, MAXIMUM_UPDATE_HZ)
                else MAXIMUM_UPDATE_HZ

            return FrameLimiterConfiguration(
                vsync = isVsync,
                // Every mode but plain vertical sync gives each frame a presentation time.
                presentationTime = mode != FrameLimiterMode.VSync,
                choreographerPacing = isLowLatency,
                // The next update only starts after the vsync wait, so it samples input as late as possible.
                releaseUpdateAfterSwap = isLowLatency,
                maximumUpdateHz = maximumUpdateHz,
                frameRate = if (isVsync) refreshRate else maximumUpdateHz,
                // Performance hints let the system lower the CPU clocks until the work of a frame nearly fills its
                // period. Low latency VSync wants each frame done as soon as possible after the vertical sync
                // instead, so it is left to the default CPU clock policy.
                performanceHints = !isLowLatency
            )
        }
    }
}
