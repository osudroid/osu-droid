package com.osudroid.game.cursor.dance

import com.osudroid.math.toDegrees
import com.osudroid.math.toRadians
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** What the planner knows about one gap. The generator reuses a single instance. */
class DanceGap {
    var x0 = 0f
    var y0 = 0f
    var t0 = 0.0

    var x1 = 0f
    var y1 = 0f
    var t1 = 0.0

    /** Velocity at the end of the previous curve. */
    var vx = 0f
    var vy = 0f

    var hasNext = false
    var nx = 0f
    var ny = 0f
    var tn = 0.0

    var turn = 0

    /** osu!standard diameter. */
    var diameter = 0f

    val duration: Float
        get() = (t1 - t0).toFloat()
}

internal object DanceMoves {
    private const val MAX_IMAGE_REACH = 16f

    /** Configures [guide] with the move that belongs to [pattern]. */
    fun forPattern(pattern: DancePattern, gap: DanceGap, guide: DanceGuide, bounds: DanceBounds) {
        when (pattern) {
            DancePattern.Break -> flight(gap, guide, bounds)
            DancePattern.Stack -> spiral(gap, guide)
            DancePattern.Stream, DancePattern.Flow -> flow(gap, guide)
            DancePattern.OneTwo -> loop(gap, guide)
            DancePattern.Shape -> shape(gap, guide)
            DancePattern.Jump -> arc(gap, guide)
        }
    }

    /** Orbit period in ms: the beat length doubled or halved into the allowed range. */
    fun orbitPeriod(beatLength: Double): Float {
        if (!(beatLength > 0.0) || beatLength.isInfinite()) return DanceTuning.SPINNER_MAX_PERIOD_MS.toFloat()

        var period = beatLength
        while (period < DanceTuning.SPINNER_MIN_PERIOD_MS) period *= 2.0
        while (period > DanceTuning.SPINNER_MAX_PERIOD_MS) period /= 2.0
        return period.toFloat()
    }

    /** Joins the orbit along a tangent from outside, radially from inside, and where it is if near it on a [teleport]. */
    fun orbitEntryAngle(px: Float, py: Float, cx: Float, cy: Float, direction: Int, teleport: Boolean): Float {
        val dx = px - cx
        val dy = py - cy
        val distance = hypot(dx, dy)
        val radius = DanceTuning.SPINNER_RADIUS
        val alpha = if (distance > 0f) atan2(dy, dx) else 0f
        val near = teleport && abs(distance - radius) <= radius / 4

        return if (distance > radius && !near) alpha + direction * acos(radius / distance) else alpha
    }

    fun flow(gap: DanceGap, guide: DanceGuide) {
        var vx1 = 0f
        var vy1 = 0f

        if (gap.hasNext && gap.tn > gap.t1) {
            val span = (gap.tn - gap.t1).toFloat()
            vx1 = (gap.nx - gap.x1) / span
            vy1 = (gap.ny - gap.y1) / span
        }

        flowInto(gap, guide, vx1, vy1)
    }

    fun flowInto(gap: DanceGap, guide: DanceGuide, vx1: Float, vy1: Float) {
        val duration = gap.duration
        val direct = if (duration > 0f) hypot(gap.x1 - gap.x0, gap.y1 - gap.y0) / duration else 0f

        setCappedCubic(gap, guide, vx1, vy1, maxOf(direct * DanceTuning.FLOW_SPEED_RATIO, DanceTuning.FLOW_MIN_SPEED))
    }

    fun arc(gap: DanceGap, guide: DanceGuide) {
        val dx = gap.x1 - gap.x0
        val dy = gap.y1 - gap.y0
        val length = hypot(dx, dy)
        val bulge = minOf(length * DanceTuning.ARC_BULGE_RATIO, DanceTuning.ARC_MAX_BULGE)

        var side = 1f

        if (length > 0f) {
            val lateral = (-dy * gap.vx + dx * gap.vy) / length
            val speed = hypot(gap.vx, gap.vy)

            side = when {
                abs(lateral) > DanceTuning.ARC_SIDE_MIN_SHARE * speed -> sign(lateral)
                gap.turn != 0 -> -gap.turn.toFloat()
                else -> 1f
            }
        }

        guide.setArc(gap.x0, gap.y0, gap.x1, gap.y1, side * bulge, gap.duration)
    }

    fun shape(gap: DanceGap, guide: DanceGuide) {
        if (!gap.hasNext || gap.tn <= gap.t1) {
            flow(gap, guide)
            return
        }

        val duration = gap.duration
        val dx = gap.x1 - gap.x0
        val dy = gap.y1 - gap.y0
        val length = hypot(dx, dy)
        val direct = if (duration > 0f) length / duration else 0f
        val dirX = if (length > 0f) dx / length else 0f
        val dirY = if (length > 0f) dy / length else 0f

        val span = (gap.tn - gap.t0).toFloat()
        var vx1 = DanceTuning.SHAPE_TANGENT_GAIN * (gap.nx - gap.x0) / span
        var vy1 = DanceTuning.SHAPE_TANGENT_GAIN * (gap.ny - gap.y0) / span

        if (gap.turn != 0 && (dirX * vy1 - dirY * vx1) * gap.turn < 0f) {
            val along = 2f * (vx1 * dirX + vy1 * dirY)
            vx1 = along * dirX - vx1
            vy1 = along * dirY - vy1
        }

        val ox = gap.nx - gap.x1
        val oy = gap.ny - gap.y1
        val bend = if (length > 0f && (ox != 0f || oy != 0f)) {
            atan2(abs(dirX * oy - dirY * ox), dirX * ox + dirY * oy).toDegrees()
        } else 0f

        if (bend > DanceTuning.SHAPE_SOFT_CORNER_DEG) {
            val cornerSpeed = minOf(direct * DanceTuning.SHAPE_CORNER_GAIN, DanceTuning.SHAPE_CORNER_MAX_SPEED)
            val cx = -dirX * cornerSpeed
            val cy = -dirY * cornerSpeed

            if (bend >= DanceTuning.SHAPE_SHARP_CORNER_DEG) {
                vx1 = cx
                vy1 = cy
            } else {
                val r = (bend - DanceTuning.SHAPE_SOFT_CORNER_DEG) /
                    (DanceTuning.SHAPE_SHARP_CORNER_DEG - DanceTuning.SHAPE_SOFT_CORNER_DEG)
                val w = r * r * (3f - 2f * r)
                vx1 += (cx - vx1) * w
                vy1 += (cy - vy1) * w
            }
        }

        setCappedCubic(gap, guide, vx1, vy1, maxOf(direct * DanceTuning.FLOW_SPEED_RATIO, DanceTuning.FLOW_MIN_SPEED))
    }

    fun loop(gap: DanceGap, guide: DanceGuide) {
        val duration = gap.duration
        val dx = gap.x1 - gap.x0
        val dy = gap.y1 - gap.y0
        val length = hypot(dx, dy)
        val direct = if (duration > 0f) length / duration else 0f
        val dirX = if (length > 0f) dx / length else 0f
        val dirY = if (length > 0f) dy / length else 0f

        val angle = (turning(gap) * DanceTuning.LOOP_ANGLE_DEG).toRadians()
        val speed = maxOf(direct, DanceTuning.LOOP_MIN_SPEED) * DanceTuning.LOOP_SPEED_GAIN
        val vx1 = (dirX * cos(angle) - dirY * sin(angle)) * speed
        val vy1 = (dirX * sin(angle) + dirY * cos(angle)) * speed

        setCappedCubic(gap, guide, vx1, vy1, maxOf(direct * DanceTuning.LOOP_SPEED_RATIO, DanceTuning.FLOW_MIN_SPEED))
    }

    fun spiral(gap: DanceGap, guide: DanceGuide) {
        val duration = gap.duration
        val time = maxOf(duration, 0f)
        val radius = DanceTuning.SPIRAL_DIAMETERS * gap.diameter * minOf(1f, time / DanceTuning.SPIRAL_FULL_TIME_MS)
        val turns = maxOf(1, (time / DanceTuning.SPIRAL_ROUND_MS).roundToInt())
        val startAngle = if (gap.vx == 0f && gap.vy == 0f) 0f else atan2(gap.vy, gap.vx)

        guide.setSpiral(gap.x0, gap.y0, gap.x1, gap.y1, startAngle, turning(gap), radius, turns, duration)
    }

    fun flight(gap: DanceGap, guide: DanceGuide, bounds: DanceBounds) {
        val duration = gap.duration
        val sx = bounds.clampX(gap.x0)
        val sy = bounds.clampY(gap.y0)
        val tx = bounds.clampX(gap.x1)
        val ty = bounds.clampY(gap.y1)
        val direct = hypot(tx - sx, ty - sy)
        val wanted = maxOf(direct, minOf(DanceTuning.FLIGHT_CRUISE_SPEED * maxOf(duration, 0f), DanceTuning.FLIGHT_MAX_LENGTH))

        var bestX = tx
        var bestY = ty
        var bestMiss = abs(direct - wanted)

        val width = bounds.maxX - bounds.minX
        val height = bounds.maxY - bounds.minY

        val reachF = if (width > 0f && height > 0f) ceil(wanted / (2f * minOf(width, height))) + 1f else Float.POSITIVE_INFINITY

        // A degenerate field would need an unbounded search, so it keeps the direct image.
        if (reachF <= MAX_IMAGE_REACH) {
            val reach = reachF.toInt()

            for (a in -reach..reach) {
                for (i in 0 until 2) {
                    val x = bounds.minX + 2f * a * width + (2 * i - 1) * (tx - bounds.minX)

                    for (b in -reach..reach) {
                        for (j in 0 until 2) {
                            val y = bounds.minY + 2f * b * height + (2 * j - 1) * (ty - bounds.minY)
                            val miss = abs(hypot(x - sx, y - sy) - wanted)

                            if (miss < bestMiss) {
                                bestMiss = miss
                                bestX = x
                                bestY = y
                            }
                        }
                    }
                }
            }
        }

        guide.setFlight(sx, sy, bestX, bestY, bounds, duration)
    }

    fun ease(u: Float): Float {
        val k = DanceTuning.WAIT_EASE_DEPTH.toDouble()
        val t = u.toDouble()

        return ((t - k * (t / 2 - sin(2 * PI * t) / (4 * PI))) / (1 - k / 2)).toFloat()
    }

    private fun turning(gap: DanceGap) = if (gap.turn != 0) gap.turn else 1

    private fun setCappedCubic(gap: DanceGap, guide: DanceGuide, vx1: Float, vy1: Float, cap: Float) {
        val s0 = capScale(gap.vx, gap.vy, cap)
        val s1 = capScale(vx1, vy1, cap)

        guide.setCubic(gap.x0, gap.y0, gap.x1, gap.y1, gap.vx * s0, gap.vy * s0, vx1 * s1, vy1 * s1, gap.duration)
    }

    private fun capScale(vx: Float, vy: Float, cap: Float): Float {
        val speed = hypot(vx, vy)
        return if (speed > cap) cap / speed else 1f
    }
}
