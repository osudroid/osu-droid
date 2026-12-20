package com.osudroid.game.cursor.dance

import kotlin.math.floor

class DanceBounds(
    @JvmField val minX: Float,
    @JvmField val minY: Float,
    @JvmField val maxX: Float,
    @JvmField val maxY: Float
) {
    fun foldX(x: Float) = fold(x, minX, maxX)

    fun foldY(y: Float) = fold(y, minY, maxY)

    fun clampX(x: Float) = x.coerceIn(minX, maxX)

    fun clampY(y: Float) = y.coerceIn(minY, maxY)

    private fun fold(v: Float, min: Float, max: Float): Float {
        val width = max - min
        if (width <= 0f) return min
        if (v in min..max) return v

        val period = 2f * width
        var t = v - min
        t -= floor(t / period) * period
        if (t > width) t = period - t
        return min + t
    }
}
