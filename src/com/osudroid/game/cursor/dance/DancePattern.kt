package com.osudroid.game.cursor.dance

import com.osudroid.math.toDegrees
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class DancePattern { Break, Stack, Stream, OneTwo, Shape, Jump, Flow }

object DancePatterns {
    /** Pattern of the gap in front of targets[index]. That target must start an object. */
    fun classify(targets: Array<DanceTarget>, index: Int, standardDiameter: Float): DancePattern {
        if (index !in targets.indices || !targets[index].startsObject) return DancePattern.Flow

        val e1 = prevStart(targets, index)
        if (e1 < 0) return DancePattern.Flow

        val cur = targets[index]
        val x1 = endOf(targets, e1, index)
        val prevEnd = targets[x1]
        val gap = cur.time - prevEnd.endTime
        val dist = hypot(cur.x - prevEnd.x, cur.y - prevEnd.y)

        if (cur.afterBreak || gap >= DanceTuning.PAUSE_MIN_GAP_MS) return DancePattern.Break
        if (dist <= DanceTuning.STACK_MAX_DIAMETERS * standardDiameter) return DancePattern.Stack
        if (gap <= DanceTuning.STREAM_MAX_BEATS * cur.beatLength) return DancePattern.Stream

        val e2 = prevStart(targets, e1)
        val e3 = prevStart(targets, e2)
        val next = nextStart(targets, index)

        if (dist >= DanceTuning.ONE_TWO_MIN_DIAMETERS * standardDiameter) {
            val returnRange = DanceTuning.ONE_TWO_RETURN_DIAMETERS * standardDiameter

            if (e2 >= 0 && evenTiming(targets, e2, e1, index, -1) &&
                distance(targets[index], targets[e2]) <= returnRange
            ) return DancePattern.OneTwo

            if (next >= 0 && evenTiming(targets, e1, index, next, -1) &&
                distance(targets[next], targets[e1]) <= returnRange
            ) return DancePattern.OneTwo
        }

        if (isShape(targets, e2, e1, index, next, standardDiameter) ||
            isShape(targets, e3, e2, e1, index, standardDiameter)
        ) {
            return DancePattern.Shape
        }

        if (dist >= DanceTuning.JUMP_MIN_DIAMETERS * standardDiameter) return DancePattern.Jump

        return DancePattern.Flow
    }

    private fun distance(a: DanceTarget, b: DanceTarget) = hypot(a.x - b.x, a.y - b.y)

    private fun prevStart(targets: Array<DanceTarget>, from: Int): Int {
        var i = from - 1

        while (i >= 0 && !targets[i].startsObject) i--

        return i
    }

    private fun nextStart(targets: Array<DanceTarget>, from: Int): Int {
        var i = from + 1

        while (i < targets.size && !targets[i].startsObject) i++

        return if (i < targets.size) i else -1
    }

    /** Index of the target that ends the object starting at [start], searched before [limit] only. */
    private fun endOf(targets: Array<DanceTarget>, start: Int, limit: Int): Int {
        var i = start

        while (i < limit && !targets[i].endsObject) i++

        return if (i < limit) i else start
    }

    // A negative d means a group of three.
    private fun evenTiming(targets: Array<DanceTarget>, a: Int, b: Int, c: Int, d: Int): Boolean {
        if (a < 0 || b < 0 || c < 0) return false

        if (targets[b].afterBreak || targets[c].afterBreak) return false

        var min = targets[b].time - targets[a].time
        var max = min
        val second = targets[c].time - targets[b].time

        if (second < min) min = second
        if (second > max) max = second

        if (d >= 0) {
            if (targets[d].afterBreak) return false

            val third = targets[d].time - targets[c].time

            if (third < min) min = third
            if (third > max) max = third
        }

        return max <= DanceTuning.EVEN_TIMING_RATIO * min
    }

    private fun isShape(targets: Array<DanceTarget>, a: Int, b: Int, c: Int, d: Int, diameter: Float): Boolean {
        if (a < 0 || b < 0 || c < 0 || d < 0) return false

        if (!evenTiming(targets, a, b, c, d)) return false

        val p0 = targets[a]
        val p1 = targets[b]
        val p2 = targets[c]
        val p3 = targets[d]
        val minLeg = DanceTuning.SHAPE_MIN_LEG_DIAMETERS * diameter

        if (distance(p0, p1) < minLeg || distance(p1, p2) < minLeg || distance(p2, p3) < minLeg) return false

        val a1 = cornerAngle(p1.x - p0.x, p1.y - p0.y, p2.x - p1.x, p2.y - p1.y)
        val a2 = cornerAngle(p2.x - p1.x, p2.y - p1.y, p3.x - p2.x, p3.y - p2.y)
        val abs1 = abs(a1)
        val abs2 = abs(a2)

        if (abs1 <= DanceTuning.SHAPE_LINE_MAX_DEG && abs2 <= DanceTuning.SHAPE_LINE_MAX_DEG) return true

        if (a1 * a2 < 0f) {
            return abs1 >= DanceTuning.SHAPE_ZIGZAG_MIN_DEG && abs1 <= DanceTuning.SHAPE_ZIGZAG_MAX_DEG &&
                abs2 >= DanceTuning.SHAPE_ZIGZAG_MIN_DEG && abs2 <= DanceTuning.SHAPE_ZIGZAG_MAX_DEG
        }

        return a1 * a2 > 0f &&
            abs1 >= DanceTuning.SHAPE_REGULAR_MIN_DEG && abs1 <= DanceTuning.SHAPE_REGULAR_MAX_DEG &&
            abs2 >= DanceTuning.SHAPE_REGULAR_MIN_DEG && abs2 <= DanceTuning.SHAPE_REGULAR_MAX_DEG &&
            abs(abs1 - abs2) <= DanceTuning.SHAPE_REGULAR_SPREAD_DEG
    }

    // Signed turning angle in degrees, 0 = straight on, sign of the cross product.
    private fun cornerAngle(inX: Float, inY: Float, outX: Float, outY: Float): Float {
        val cross = inX * outY - inY * outX
        val dot = inX * outX + inY * outY

        return atan2(cross, dot).toDegrees()
    }
}
