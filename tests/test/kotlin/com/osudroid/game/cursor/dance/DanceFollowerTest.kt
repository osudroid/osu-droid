package com.osudroid.game.cursor.dance

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert
import org.junit.Test

class DanceFollowerTest {
    private val wide = DanceBounds(-1000f, -1000f, 1000f, 1000f)
    private val small = DanceBounds(0f, 0f, 100f, 100f)

    private class Run(val x: FloatArray, val y: FloatArray, val count: Int)

    private fun follower(bounds: DanceBounds = wide, smoothingPasses: Int = DanceTuning.SMOOTHING_PASSES) =
        DanceFollower(bounds, 0.012f, 0.06f, 0.3f, smoothingPasses)

    private fun rest(f: DanceFollower, px: Float, py: Float, ms: Int, land: Boolean = false): Run {
        val n = ms / 4
        return follow(f, n, land) { _ -> px to py }
    }

    private fun follow(f: DanceFollower, n: Int, land: Boolean, at: (Double) -> Pair<Float, Float>): Run {
        val gx = FloatArray(n)
        val gy = FloatArray(n)
        val times = DoubleArray(n)
        for (k in 0 until n) {
            times[k] = (k + 1) * 4.0
            val p = at(times[k])
            gx[k] = p.first
            gy[k] = p.second
        }
        val ox = FloatArray(n)
        val oy = FloatArray(n)
        f.follow(gx, gy, times, n, 0.0, land, ox, oy)
        return Run(ox, oy, n)
    }

    @Test
    fun staysOnASteadyGuide() {
        val f = follower()
        f.reset(0f, 0f)
        f.vx = 1f
        val r = follow(f, 100, false) { t -> t.toFloat() to 0f }

        for (k in 0 until r.count) {
            Assert.assertEquals((k + 1) * 4f, r.x[k], 0.01f)
            Assert.assertEquals(0f, r.y[k], 0.01f)
        }
    }

    @Test
    fun overshootsOnceAndSettles() {
        val f = follower()
        f.reset(0f, 0f)
        val r = rest(f, 100f, 0f, 600)

        val maxX = r.x.take(r.count).max()
        Assert.assertTrue("max $maxX", maxX in 105f..120f)
        Assert.assertEquals(100f, r.x[r.count - 1], 0.5f)
    }

    @Test
    fun landsExactlyOnTheLastGuidePoint() {
        val f = follower()
        f.reset(0f, 0f)
        val r = rest(f, 150f, 80f, 40, land = true)

        Assert.assertEquals(150f, r.x[r.count - 1], 0f)
        Assert.assertEquals(80f, r.y[r.count - 1], 0f)
        Assert.assertEquals(150f, f.x, 0f)
        Assert.assertEquals(80f, f.y, 0f)
    }

    @Test
    fun withoutLandingTheEndIsFree() {
        val f = follower()
        f.reset(0f, 0f)
        val r = rest(f, 150f, 80f, 40)

        val d = hypot(r.x[r.count - 1] - 150f, r.y[r.count - 1] - 80f)
        Assert.assertTrue("distance $d", d > 0.5f)
    }

    @Test
    fun moveToKeepsTheVelocity() {
        val f = follower()
        f.reset(0f, 0f)
        f.vx = 1f
        f.vy = 0.5f

        f.moveTo(50f, 20f)

        Assert.assertEquals(50f, f.x, 0f)
        Assert.assertEquals(20f, f.y, 0f)
        Assert.assertEquals(1f, f.vx, 0f)
        Assert.assertEquals(0.5f, f.vy, 0f)

        val r = follow(f, 10, false) { t -> (50f + t.toFloat()) to (20f + 0.5f * t.toFloat()) }

        Assert.assertEquals(54f, r.x[0], 0.01f)
        Assert.assertEquals(22f, r.y[0], 0.01f)
    }

    @Test
    fun bouncesOffTheEdge() {
        val f = follower(small)
        f.reset(98f, 50f)
        f.vx = 3f
        val r = rest(f, 98f, 50f, 4)

        Assert.assertTrue(r.x[0] in 0f..100f)
        Assert.assertTrue(r.x[0] < 98f)
        Assert.assertTrue(f.vx < 0f)
    }

    @Test
    fun guideOutsideTheFieldIsMirroredBack() {
        val f = follower(small)
        f.reset(50f, 50f)
        val r = rest(f, 130f, 50f, 600)

        Assert.assertEquals(70f, r.x[r.count - 1], 1f)
        Assert.assertEquals(50f, r.y[r.count - 1], 1f)
        for (k in 0 until r.count) {
            Assert.assertTrue(r.x[k] in 0f..100f)
            Assert.assertTrue(r.y[k] in 0f..100f)
        }
    }

    @Test
    fun targetOutsideTheFieldStopsAtTheEdge() {
        val f = follower(small)
        f.reset(50f, 50f)
        val r = follow(f, 50, true) { t -> (50f + 110f * (t / 200.0).toFloat()) to 50f }

        Assert.assertEquals(100f, r.x[r.count - 1], 0f)
        for (k in 0 until r.count) {
            Assert.assertTrue(r.x[k] in 0f..100f)
            Assert.assertTrue(r.y[k] in 0f..100f)
            Assert.assertFalse(r.x[k].isNaN() || r.y[k].isNaN())
        }
    }

    @Test
    fun smoothingKeepsTheEnds() {
        val smooth = follower().apply { reset(0f, 0f) }
        val raw = follower(smoothingPasses = 0).apply { reset(0f, 0f) }
        val a = rest(smooth, 150f, 80f, 100)
        val b = rest(raw, 150f, 80f, 100)

        Assert.assertEquals(b.x[0], a.x[0], 0f)
        Assert.assertEquals(b.y[0], a.y[0], 0f)
        Assert.assertEquals(b.x[b.count - 1], a.x[a.count - 1], 0f)
        Assert.assertEquals(b.y[b.count - 1], a.y[a.count - 1], 0f)
    }

    @Test
    fun singlePointSegment() {
        val f = follower()
        f.reset(0f, 0f)
        val r = rest(f, 12f, 34f, 4, land = true)

        Assert.assertEquals(12f, r.x[0], 0f)
        Assert.assertEquals(34f, r.y[0], 0f)
    }

    private fun run(f: DanceFollower, times: DoubleArray, land: Boolean, gx: FloatArray, gy: FloatArray): Run {
        val n = times.size
        val ox = FloatArray(n)
        val oy = FloatArray(n)
        f.follow(gx, gy, times, n, 0.0, land, ox, oy)
        return Run(ox, oy, n)
    }

    private fun assertFinite(r: Run, f: DanceFollower) {
        for (k in 0 until r.count) {
            Assert.assertTrue(r.x[k].isFinite() && r.y[k].isFinite())
        }
        Assert.assertTrue(f.x.isFinite() && f.y.isFinite() && f.vx.isFinite() && f.vy.isFinite())
    }

    @Test
    fun zeroLengthStepsStayFinite() {
        val a = follower().apply { reset(0f, 0f) }
        val ra = run(a, doubleArrayOf(4.0, 8.0, 8.0), true, floatArrayOf(10f, 20f, 30f), floatArrayOf(5f, 10f, 15f))
        assertFinite(ra, a)
        Assert.assertEquals(30f, ra.x[2], 0f)
        Assert.assertEquals(15f, ra.y[2], 0f)

        val b = follower().apply { reset(0f, 0f) }
        val rb1 = run(b, doubleArrayOf(0.0), true, floatArrayOf(20f), floatArrayOf(10f))
        assertFinite(rb1, b)
        val rb2 = follow(b, 10, true) { _ -> 50f to 20f }
        assertFinite(rb2, b)

        val c = follower().apply { reset(0f, 0f) }
        val rc = run(c, doubleArrayOf(4.0, 8.0, 6.0, 12.0), false, floatArrayOf(5f, 10f, 15f, 20f), floatArrayOf(0f, 0f, 0f, 0f))
        assertFinite(rc, c)
    }

    @Test
    fun landingRampFollowsTime() {
        val times = doubleArrayOf(4.0, 8.0, 12.0, 16.0, 20.0, 21.0)
        val gx = FloatArray(6) { 150f }
        val gy = FloatArray(6) { 80f }
        val freeF = follower(smoothingPasses = 0).apply { reset(0f, 0f) }
        val landedF = follower(smoothingPasses = 0).apply { reset(0f, 0f) }
        val free = run(freeF, times, false, gx, gy)
        val landed = run(landedF, times, true, gx, gy)

        val ex = 150f - free.x[5]
        val ey = 80f - free.y[5]
        for (k in 0 until 5) {
            val r = (times[k] / 21.0).toFloat()
            val w = r * r * (3f - 2f * r)
            Assert.assertEquals(free.x[k] + ex * w, landed.x[k], 0.001f)
            Assert.assertEquals(free.y[k] + ey * w, landed.y[k], 0.001f)
        }
        Assert.assertEquals(150f, landed.x[5], 0f)
        Assert.assertEquals(80f, landed.y[5], 0f)
    }

    @Test
    fun smoothingAveragesTheOldNeighbours() {
        val raw = follower(smoothingPasses = 0).apply { reset(0f, 0f) }
        val smoothed = follower(smoothingPasses = 1).apply { reset(0f, 0f) }
        val a = rest(raw, 100f, 40f, 48)
        val b = rest(smoothed, 100f, 40f, 48)

        Assert.assertEquals(a.x[0], b.x[0], 0f)
        Assert.assertEquals(a.y[0], b.y[0], 0f)
        Assert.assertEquals(a.x[a.count - 1], b.x[b.count - 1], 0f)
        Assert.assertEquals(a.y[a.count - 1], b.y[b.count - 1], 0f)
        for (k in 1 until a.count - 1) {
            Assert.assertEquals((a.x[k - 1] + 2f * a.x[k] + a.x[k + 1]) / 4f, b.x[k], 0.001f)
            Assert.assertEquals((a.y[k - 1] + 2f * a.y[k] + a.y[k + 1]) / 4f, b.y[k], 0.001f)
        }
    }

    @Test
    fun foldMirrorsAnyDistance() {
        Assert.assertEquals(70f, small.foldX(130f), 0f)
        Assert.assertEquals(30f, small.foldX(-30f), 0f)
        Assert.assertEquals(50f, small.foldX(250f), 0f)
        Assert.assertEquals(40f, small.foldX(40f), 0f)
        Assert.assertTrue(abs(small.foldY(130f) - 70f) < 1e-4f)
    }
}
