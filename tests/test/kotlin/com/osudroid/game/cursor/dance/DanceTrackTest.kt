package com.osudroid.game.cursor.dance

import org.junit.Assert
import org.junit.Test

class DanceTrackTest {
    private val out = FloatArray(2)

    private fun small(): DanceTrack {
        val track = DanceTrack()
        track.add(0.0, 0f, 0f)
        track.add(4.0, 8f, 0f)
        track.add(8.0, 8f, 4f)
        return track
    }

    private val rasterSize = 10_000

    private fun raster(): DanceTrack {
        val track = DanceTrack()
        for (i in 0 until rasterSize) track.add(4.0 * i, i.toFloat(), i * 2f)
        return track
    }

    @Test
    fun exactAtItsPoints() {
        small().positionAt(4.0, out)
        Assert.assertEquals(8f, out[0], 0f)
        Assert.assertEquals(0f, out[1], 0f)
    }

    @Test
    fun interpolatesBetweenPoints() {
        val track = small()
        track.positionAt(2.0, out)
        Assert.assertEquals(4f, out[0], 1e-5f)
        Assert.assertEquals(0f, out[1], 1e-5f)
        track.positionAt(6.0, out)
        Assert.assertEquals(8f, out[0], 1e-5f)
        Assert.assertEquals(2f, out[1], 1e-5f)
    }

    @Test
    fun clampsOutsideItsRange() {
        val track = small()
        track.positionAt(-100.0, out)
        Assert.assertEquals(0f, out[0], 0f)
        Assert.assertEquals(0f, out[1], 0f)
        track.positionAt(100.0, out)
        Assert.assertEquals(8f, out[0], 0f)
        Assert.assertEquals(4f, out[1], 0f)
    }

    @Test
    fun rejectsTimesThatDoNotAdvance() {
        val track = small()
        track.add(8.0, 99f, 99f)
        track.add(3.0, 99f, 99f)
        for (bad in doubleArrayOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            track.add(bad, 99f, 99f)
        }
        Assert.assertEquals(3, track.size)
        Assert.assertEquals(8.0, track.endTime, 0.0)

        val empty = DanceTrack()
        for (bad in doubleArrayOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            empty.add(bad, 99f, 99f)
        }
        Assert.assertEquals(0, empty.size)
        Assert.assertTrue(empty.startTime.isNaN())
    }

    @Test
    fun growsPastItsInitialCapacity() {
        val track = raster()
        Assert.assertEquals(rasterSize, track.size)
        track.positionAt(4.0 * 9999, out)
        Assert.assertEquals(9999f, out[0], 0f)
        Assert.assertEquals(19998f, out[1], 0f)
        track.positionAt(4.0 * 5000, out)
        Assert.assertEquals(5000f, out[0], 0f)
        Assert.assertEquals(10000f, out[1], 0f)
    }

    @Test
    fun looksUpBackwardsAfterForwards() {
        val track = raster()
        track.positionAt(4.0 * 9000, out)
        Assert.assertEquals(9000f, out[0], 0f)
        track.positionAt(4.0 * 10, out)
        Assert.assertEquals(10f, out[0], 0f)
    }

    @Test
    fun lookupsMatchALinearScan() {
        val count = 4000
        val pt = DoubleArray(count)
        val px = FloatArray(count)
        val py = FloatArray(count)
        val track = DanceTrack()
        var t = -20.0
        for (i in 0 until count) {
            pt[i] = t
            px[i] = ((i * 37) % 101).toFloat()
            py[i] = ((i * 53) % 89).toFloat() - 40f
            track.add(pt[i], px[i], py[i])
            t += 0.2 + (i % 7) * 0.9
        }
        Assert.assertEquals(count, track.size)

        val buffer = FloatArray(2)
        fun check(time: Double) {
            var s = 0
            while (s < count - 2 && pt[s + 1] <= time) s++
            val f = (time - pt[s]) / (pt[s + 1] - pt[s])
            val ex = px[s] + (px[s + 1] - px[s]) * f
            val ey = py[s] + (py[s + 1] - py[s]) * f
            track.positionAt(time, buffer)
            Assert.assertEquals("x at $time", ex, buffer[0].toDouble(), 0.001)
            Assert.assertEquals("y at $time", ey, buffer[1].toDouble(), 0.001)
        }

        val lo = track.startTime + 0.25
        val hi = track.endTime - 0.25

        var q = lo
        while (q < hi) { check(q); q += 0.37 }

        q = hi
        while (q > lo) { check(q); q -= 0.37 }

        val mid = (lo + hi) / 2
        for (k in 0 until 500) {
            check(lo + k * 0.13)
            check(hi - k * 0.17)
            check(mid + (k % 50) * 1.1)
        }

        for (i in 0 until count - 1) check(pt[(i * 1237) % (count - 1)])
        for (i in 0 until count - 1) check(pt[i])
    }

    @Test
    fun edgesOfTheRange() {
        val single = DanceTrack()
        single.add(5.0, 3f, 4f)
        for (time in doubleArrayOf(-10.0, 5.0, 50.0)) {
            single.positionAt(time, out)
            Assert.assertEquals(3f, out[0], 0f)
            Assert.assertEquals(4f, out[1], 0f)
        }

        val track = small()
        track.positionAt(track.startTime, out)
        Assert.assertEquals(0f, out[0], 0f)
        Assert.assertEquals(0f, out[1], 0f)
        track.positionAt(track.endTime, out)
        Assert.assertEquals(8f, out[0], 0f)
        Assert.assertEquals(4f, out[1], 0f)

        val buffer = floatArrayOf(7f, 9f)
        track.positionAt(Double.NaN, buffer)
        Assert.assertEquals(7f, buffer[0], 0f)
        Assert.assertEquals(9f, buffer[1], 0f)

        track.positionAt(Double.NEGATIVE_INFINITY, out)
        Assert.assertEquals(0f, out[0], 0f)
        Assert.assertEquals(0f, out[1], 0f)
        track.positionAt(Double.POSITIVE_INFINITY, out)
        Assert.assertEquals(8f, out[0], 0f)
        Assert.assertEquals(4f, out[1], 0f)
    }

    @Test
    fun emptyTrackWritesNothing() {
        val track = DanceTrack()
        Assert.assertTrue(track.startTime.isNaN())
        Assert.assertTrue(track.endTime.isNaN())
        val buffer = floatArrayOf(7f, 9f)
        track.positionAt(10.0, buffer)
        Assert.assertEquals(7f, buffer[0], 0f)
        Assert.assertEquals(9f, buffer[1], 0f)
    }

    @Test
    fun clearEmptiesIt() {
        val track = small()
        track.positionAt(6.0, out)
        Assert.assertEquals(2f, out[1], 1e-5f)
        val capacity = track.capacity
        track.clear()
        Assert.assertEquals(capacity, track.capacity)
        Assert.assertEquals(0, track.size)
        Assert.assertTrue(track.startTime.isNaN())
        track.add(-50.0, 1f, 2f)
        track.add(-40.0, 11f, 22f)
        track.add(-30.0, 21f, 42f)
        Assert.assertEquals(3, track.size)
        Assert.assertEquals(-50.0, track.startTime, 0.0)
        track.positionAt(-35.0, out)
        Assert.assertEquals(16f, out[0], 1e-5f)
        Assert.assertEquals(32f, out[1], 1e-5f)
    }
}
