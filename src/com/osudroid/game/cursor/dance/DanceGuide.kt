package com.osudroid.game.cursor.dance

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A reusable curve over one gap. Its u is the elapsed time divided by the duration. */
class DanceGuide {
    val exitVx: Float
        get() = if (easesCurve()) rawExitVx * EASE_EXIT_GAIN else rawExitVx

    val exitVy: Float
        get() = if (easesCurve()) rawExitVy * EASE_EXIT_GAIN else rawExitVy

    /** Slows a cubic or arc down in the middle. Every set call resets it. */
    var easeWait = false

    private var rawExitVx = 0f
    private var rawExitVy = 0f

    private var kind = KIND_POINT

    // The start, except for a spiral (its end point) and an orbit (its centre).
    private var x0 = 0f
    private var y0 = 0f

    // The way to the end. A spiral keeps the offset of its start here, an orbit leaves it unused.
    private var dx = 0f
    private var dy = 0f

    // Cubic: velocity terms already scaled by the duration. Arc: tvx0, tvy0 hold the bulge vector.
    private var tvx0 = 0f
    private var tvy0 = 0f
    private var tvx1 = 0f
    private var tvy1 = 0f

    // Spiral and orbit: radius and angles in radians.
    private var radius = 0f
    private var startAngle = 0f
    private var angleSpan = 0f

    // Flight: dx, dy lead to the mirror image, endX, endY is the folded image.
    private var bounds: DanceBounds? = null
    private var endX = 0f
    private var endY = 0f

    fun setCubic(
        x0: Float, y0: Float, x1: Float, y1: Float,
        vx0: Float, vy0: Float, vx1: Float, vy1: Float, duration: Float
    ) {
        easeWait = false
        kind = KIND_CUBIC
        this.x0 = x0
        this.y0 = y0
        dx = x1 - x0
        dy = y1 - y0
        tvx0 = vx0 * duration
        tvy0 = vy0 * duration
        tvx1 = vx1 * duration
        tvy1 = vy1 * duration
        rawExitVx = vx1
        rawExitVy = vy1
    }

    fun setArc(x0: Float, y0: Float, x1: Float, y1: Float, bulge: Float, duration: Float) {
        easeWait = false
        this.x0 = x0
        this.y0 = y0
        dx = x1 - x0
        dy = y1 - y0

        val length = hypot(dx, dy)

        if (length <= 0f) {
            kind = KIND_POINT
            rawExitVx = 0f
            rawExitVy = 0f
            return
        }

        kind = KIND_ARC
        // Normal of the unit direction, scaled by the bulge.
        tvx0 = -dy / length * bulge
        tvy0 = dx / length * bulge
        if (duration <= 0f) {
            rawExitVx = 0f
            rawExitVy = 0f
            return
        }

        rawExitVx = (dx - 4f * tvx0) / duration
        rawExitVy = (dy - 4f * tvy0) / duration
    }

    fun setSpiral(
        x0: Float, y0: Float, x1: Float, y1: Float, startAngle: Float, direction: Int,
        radius: Float, turns: Int, duration: Float
    ) {
        easeWait = false
        kind = KIND_SPIRAL
        this.x0 = x1
        this.y0 = y1
        dx = x0 - x1
        dy = y0 - y1
        this.radius = radius
        this.startAngle = startAngle
        angleSpan = direction * 2f * PI_F * turns

        if (duration <= 0f) {
            rawExitVx = 0f
            rawExitVy = 0f
            return
        }

        val end = startAngle + angleSpan
        rawExitVx = -PI_F * radius * cos(end) / duration
        rawExitVy = -PI_F * radius * sin(end) / duration
    }

    fun setFlight(x0: Float, y0: Float, imageX: Float, imageY: Float, bounds: DanceBounds, duration: Float) {
        easeWait = false
        kind = KIND_FLIGHT
        this.x0 = x0
        this.y0 = y0
        dx = imageX - x0
        dy = imageY - y0
        this.bounds = bounds
        endX = bounds.foldX(imageX)
        endY = bounds.foldY(imageY)

        if (duration <= 0f) {
            rawExitVx = 0f
            rawExitVy = 0f
            return
        }

        val e = DanceMoves.ease(EXIT_PROBE)
        val step = EXIT_PROBE_STEP * duration
        rawExitVx = (endX - bounds.foldX(x0 + dx * e)) / step
        rawExitVy = (endY - bounds.foldY(y0 + dy * e)) / step
    }

    fun setOrbit(
        cx: Float, cy: Float, radius: Float, startAngle: Float, direction: Int,
        periodMs: Float, duration: Float
    ) {
        easeWait = false
        kind = KIND_ORBIT
        x0 = cx
        y0 = cy
        this.radius = radius
        this.startAngle = startAngle

        val period = if (periodMs > 0f && periodMs.isFinite()) periodMs else DanceTuning.SPINNER_MAX_PERIOD_MS.toFloat()
        angleSpan = if (duration > 0f) direction * 2f * PI_F * duration / period else 0f

        val end = startAngle + angleSpan
        val speed = direction * 2f * PI_F * radius / period
        rawExitVx = -speed * sin(end)
        rawExitVy = speed * cos(end)
    }

    fun positionAt(u: Float, out: FloatArray) {
        when (kind) {
            KIND_CUBIC -> {
                val e = if (easeWait) DanceMoves.ease(u) else u
                val u2 = e * e
                val u3 = u2 * e
                val h10 = u3 - 2f * u2 + e
                val h01 = -2f * u3 + 3f * u2
                val h11 = u3 - u2
                // p1 is x0 + dx, so h00 * p0 + h01 * p1 = p0 + h01 * d.
                out[0] = x0 + h01 * dx + h10 * tvx0 + h11 * tvx1
                out[1] = y0 + h01 * dy + h10 * tvy0 + h11 * tvy1
            }

            KIND_ARC -> {
                val e = if (easeWait) DanceMoves.ease(u) else u
                val bow = 4f * e * (1f - e)
                out[0] = x0 + dx * e + tvx0 * bow
                out[1] = y0 + dy * e + tvy0 * bow
            }

            KIND_SPIRAL -> {
                val rest = 1f - u * u * (3f - 2f * u)
                val swing = radius * sin(PI_F * u)
                val a = startAngle + angleSpan * u
                out[0] = x0 + dx * rest + swing * cos(a)
                out[1] = y0 + dy * rest + swing * sin(a)
            }

            KIND_FLIGHT -> {
                val bounds = bounds!!

                if (u >= 1f) {
                    out[0] = endX
                    out[1] = endY
                } else {
                    val e = DanceMoves.ease(u)
                    out[0] = bounds.foldX(x0 + dx * e)
                    out[1] = bounds.foldY(y0 + dy * e)
                }
            }

            KIND_ORBIT -> {
                val a = startAngle + angleSpan * u
                out[0] = x0 + radius * cos(a)
                out[1] = y0 + radius * sin(a)
            }

            else -> {
                out[0] = x0
                out[1] = y0
            }
        }
    }

    private fun easesCurve() = easeWait && (kind == KIND_CUBIC || kind == KIND_ARC)

    private companion object {
        const val KIND_POINT = 0
        const val KIND_CUBIC = 1
        const val KIND_ARC = 2
        const val KIND_SPIRAL = 3
        const val KIND_FLIGHT = 4
        const val KIND_ORBIT = 5

        const val PI_F = PI.toFloat()
        const val EXIT_PROBE = 0.999f
        const val EXIT_PROBE_STEP = 1f - EXIT_PROBE

        // Slope of the eased time at its end.
        const val EASE_EXIT_GAIN = 1f / (1f - DanceTuning.WAIT_EASE_DEPTH / 2f)
    }
}
