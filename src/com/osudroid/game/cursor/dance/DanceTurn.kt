package com.osudroid.game.cursor.dance

import kotlin.math.hypot

object DanceTurn {
    private const val MIN_CORNER_DISTANCE = 1f

    /** Sets [DanceTarget.turn] to the turning direction (+1, -1, or 0 while undecided) of the map around each target. */
    fun apply(targets: Array<DanceTarget>) {
        val keptX = FloatArray(targets.size)
        val keptY = FloatArray(targets.size)
        val keptTime = DoubleArray(targets.size)
        var kept = 0

        for (target in targets) {
            if (kept > 0 && hypot(target.x - keptX[kept - 1], target.y - keptY[kept - 1]) < MIN_CORNER_DISTANCE) {
                continue
            }

            keptX[kept] = target.x
            keptY[kept] = target.y
            keptTime[kept] = target.time
            kept++
        }

        // Inner corner j is stored at index j - 1.
        val cornerCount = maxOf(kept - 2, 0)
        val cornerSign = FloatArray(cornerCount)
        val cornerTime = DoubleArray(cornerCount)

        for (c in 0 until cornerCount) {
            val j = c + 1
            val ax = keptX[j] - keptX[j - 1]
            val ay = keptY[j] - keptY[j - 1]
            val bx = keptX[j + 1] - keptX[j]
            val by = keptY[j + 1] - keptY[j]
            val la = hypot(ax, ay)
            val lb = hypot(bx, by)

            cornerSign[c] = (ax * by - ay * bx) / (la * lb)
            cornerTime[c] = keptTime[j]
        }

        var direction = 0
        var lo = 0
        var hi = 0

        for (target in targets) {
            val t = target.time

            while (lo < cornerCount && cornerTime[lo] <= t - DanceTuning.TURN_BACK_MS) lo++
            while (hi < cornerCount && cornerTime[hi] < t + DanceTuning.TURN_AHEAD_MS) hi++

            var sum = 0f

            for (c in lo until hi) {
                val d = cornerTime[c] - t
                val w = if (d < 0.0) 1.0 + d / DanceTuning.TURN_BACK_MS else 1.0 - d / DanceTuning.TURN_AHEAD_MS
                sum += cornerSign[c] * w.toFloat()
            }

            if (sum > DanceTuning.TURN_THRESHOLD) direction = 1
            else if (sum < -DanceTuning.TURN_THRESHOLD) direction = -1

            target.turn = direction
        }
    }
}
