package com.osudroid.game.cursor.dance

import kotlin.math.sqrt

class DanceFollower(
    private val bounds: DanceBounds,
    private val stiffness: Float = DanceTuning.STIFFNESS,
    private val damping: Float = DanceTuning.DAMPING,
    private val maxAcceleration: Float = DanceTuning.MAX_ACCELERATION,
    private val smoothingPasses: Int = DanceTuning.SMOOTHING_PASSES
) {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f

    private var guidePrevX = 0f
    private var guidePrevY = 0f

    fun reset(x: Float, y: Float) {
        this.x = x
        this.y = y
        vx = 0f
        vy = 0f
        guidePrevX = x
        guidePrevY = y
    }

    /** Moves the cursor and its guide memory without touching the velocity. */
    fun moveTo(x: Float, y: Float) {
        this.x = x
        this.y = y
        guidePrevX = x
        guidePrevY = y
    }

    fun follow(
        guideX: FloatArray, guideY: FloatArray, times: DoubleArray, count: Int,
        startTime: Double, land: Boolean, outX: FloatArray, outY: FloatArray
    ) {
        if (count <= 0) return

        var prevTime = startTime
        for (k in 0 until count) {
            val dt = (times[k] - prevTime).toFloat()
            prevTime = times[k]

            val gx = bounds.foldX(guideX[k])
            val gy = bounds.foldY(guideY[k])

            // A step without elapsed time has no velocity to derive.
            if (dt <= 0f) {
                guidePrevX = gx
                guidePrevY = gy
                outX[k] = x
                outY[k] = y
                continue
            }

            var gvx = (gx - guidePrevX) / dt
            var gvy = (gy - guidePrevY) / dt
            guidePrevX = gx
            guidePrevY = gy
            val gSpeed = sqrt(gvx * gvx + gvy * gvy)
            if (gSpeed > DanceTuning.MAX_GUIDE_SPEED) {
                val s = DanceTuning.MAX_GUIDE_SPEED / gSpeed
                gvx *= s
                gvy *= s
            }

            var ax = stiffness * (gx - (x + vx * dt)) + damping * (gvx - vx)
            var ay = stiffness * (gy - (y + vy * dt)) + damping * (gvy - vy)
            val aLength = sqrt(ax * ax + ay * ay)
            if (aLength > maxAcceleration) {
                val s = maxAcceleration / aLength
                ax *= s
                ay *= s
            }

            vx += ax * dt
            vy += ay * dt
            x += vx * dt
            y += vy * dt

            var bounces = 0
            while (bounces < MAX_BOUNCES && (x < bounds.minX || x > bounds.maxX)) {
                x = 2f * (if (x < bounds.minX) bounds.minX else bounds.maxX) - x
                vx = -vx
                bounces++
            }

            bounces = 0
            while (bounces < MAX_BOUNCES && (y < bounds.minY || y > bounds.maxY)) {
                y = 2f * (if (y < bounds.minY) bounds.minY else bounds.maxY) - y
                vy = -vy
                bounces++
            }

            outX[k] = x
            outY[k] = y
        }

        if (land) applyLanding(guideX[count - 1], guideY[count - 1], times, count, startTime, outX, outY)

        smooth(outX, count)
        smooth(outY, count)
    }

    private fun applyLanding(
        lastX: Float, lastY: Float, times: DoubleArray, count: Int, startTime: Double,
        outX: FloatArray, outY: FloatArray
    ) {
        val ex = lastX - x
        val ey = lastY - y
        val span = times[count - 1] - startTime

        for (k in 0 until count - 1) {
            val r = if (span > 0.0) ((times[k] - startTime) / span).toFloat() else 1f
            val w = r * r * (3f - 2f * r)
            outX[k] = bounds.clampX(outX[k] + ex * w)
            outY[k] = bounds.clampY(outY[k] + ey * w)
        }

        // Setting the end directly avoids float rounding in p + (g - p).
        outX[count - 1] = bounds.clampX(lastX)
        outY[count - 1] = bounds.clampY(lastY)
        x = outX[count - 1]
        y = outY[count - 1]
    }

    private fun smooth(out: FloatArray, count: Int) {
        if (count < 3) return

        repeat(smoothingPasses) {
            var prevOld = out[0]
            for (k in 1 until count - 1) {
                val old = out[k]
                out[k] = (prevOld + 2f * old + out[k + 1]) / 4f
                prevOld = old
            }
        }
    }

    private companion object {
        const val MAX_BOUNCES = 4
    }
}
