package com.osudroid.game.cursor.dance

import com.osudroid.math.Interpolation

class DanceTrack(initialCapacity: Int = INITIAL_CAPACITY) {
    private var times = DoubleArray(maxOf(initialCapacity, 1))
    private var xs = FloatArray(times.size)
    private var ys = FloatArray(times.size)

    internal val capacity
        get() = times.size

    // Index of the segment found last. The next lookup usually lies next to it.
    private var cursor = 0

    var size = 0
        private set

    val startTime: Double
        get() = if (size == 0) Double.NaN else times[0]

    val endTime: Double
        get() = if (size == 0) Double.NaN else times[size - 1]

    internal fun timeAt(index: Int) = times[index]

    internal fun xAt(index: Int) = xs[index]

    internal fun yAt(index: Int) = ys[index]

    fun clear() {
        size = 0
        cursor = 0
    }

    fun add(time: Double, x: Float, y: Float) {
        if (!time.isFinite() || (size > 0 && time <= times[size - 1])) return

        if (size == times.size) {
            val capacity = size * 2
            times = times.copyOf(capacity)
            xs = xs.copyOf(capacity)
            ys = ys.copyOf(capacity)
        }

        times[size] = time
        xs[size] = x
        ys[size] = y
        size++
    }

    fun positionAt(time: Double, out: FloatArray) {
        if (size == 0 || time.isNaN()) return

        if (time <= times[0]) {
            out[0] = xs[0]
            out[1] = ys[0]
            return
        }

        val last = size - 1
        if (time >= times[last]) {
            out[0] = xs[last]
            out[1] = ys[last]
            return
        }

        // Segment i satisfies times[i] <= time < times[i + 1], with i in 0 until last.
        var i = if (cursor < last) cursor else last - 1
        var steps = 0
        while (steps < MAX_WALK) {
            if (times[i] > time) {
                i--
            } else if (times[i + 1] <= time) {
                i++
            } else {
                break
            }
            steps++
        }

        if (steps == MAX_WALK) {
            var lo = 0
            var hi = last - 1
            while (lo < hi) {
                val mid = (lo + hi + 1) ushr 1
                if (times[mid] <= time) lo = mid else hi = mid - 1
            }
            i = lo
        }

        cursor = i

        val f = ((time - times[i]) / (times[i + 1] - times[i])).toFloat()
        out[0] = Interpolation.linear(xs[i], xs[i + 1], f)
        out[1] = Interpolation.linear(ys[i], ys[i + 1], f)
    }

    private companion object {
        const val INITIAL_CAPACITY = 4096
        const val MAX_WALK = 8
    }
}
