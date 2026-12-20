package com.osudroid.game.cursor.dance

import com.osudroid.math.Interpolation

enum class DanceTargetKind(val startsObject: Boolean, val endsObject: Boolean) {
    Circle(true, true),
    SliderHead(true, false),
    SliderTick(false, false),
    SliderEnd(false, true),
    Spinner(true, true)
}

class DanceTarget @JvmOverloads constructor(
    @JvmField val kind: DanceTargetKind,
    @JvmField val time: Double,
    @JvmField val x: Float,
    @JvmField val y: Float,
    @JvmField val endTime: Double = time,
    @JvmField val ball: SliderBall? = null,
    @JvmField val beatLength: Double = DanceTuning.DEFAULT_BEAT_MS,
    @JvmField val afterBreak: Boolean = false
) {
    @JvmField var turn = 0

    val startsObject
        get() = kind.startsObject

    val endsObject
        get() = kind.endsObject
}

/** Path of a slider ball, sampled up front at even time steps. */
class SliderBall(
    @JvmField val startTime: Double,
    @JvmField val endTime: Double,
    @JvmField val radius: Float,
    private val xs: FloatArray,
    private val ys: FloatArray
) {
    init {
        require(xs.size >= 2 && xs.size == ys.size)
    }

    fun positionAt(time: Double, out: FloatArray) {
        val last = xs.size - 1
        val span = endTime - startTime
        val u = if (span > 0.0) Interpolation.reverseLinear(time, startTime, endTime) else 0.0
        val f = u * last
        val i = f.toInt().coerceAtMost(last - 1)
        val t = (f - i).toFloat()

        out[0] = Interpolation.linear(xs[i], xs[i + 1], t)
        out[1] = Interpolation.linear(ys[i], ys[i + 1], t)
    }
}
