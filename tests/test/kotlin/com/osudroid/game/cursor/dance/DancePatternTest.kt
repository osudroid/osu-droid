package com.osudroid.game.cursor.dance

import com.osudroid.math.toRadians
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert
import org.junit.Test

class DancePatternTest {
    private val diameter = 73f

    private fun circle(time: Double, x: Float, y: Float, afterBreak: Boolean = false) =
        DanceTarget(DanceTargetKind.Circle, time, x, y, beatLength = 400.0, afterBreak = afterBreak)

    private fun evenCircles(points: List<Pair<Float, Float>>, step: Double = 300.0) =
        Array(points.size) { circle(it * step, points[it].first, points[it].second) }

    private fun classify(targets: Array<DanceTarget>, index: Int, d: Float = diameter) =
        DancePatterns.classify(targets, index, d)

    @Test
    fun firstTargetIsFlow() {
        val targets = evenCircles(listOf(100f to 100f, 400f to 300f))

        Assert.assertEquals(DancePattern.Flow, classify(targets, 0))
    }

    @Test
    fun stack() {
        val targets = arrayOf(circle(0.0, 200f, 200f), circle(200.0, 210f, 200f))

        Assert.assertEquals(DancePattern.Stack, classify(targets, 1))
    }

    @Test
    fun stream() {
        val targets = evenCircles(listOf(100f to 200f, 140f to 200f, 180f to 200f), 100.0)

        Assert.assertEquals(DancePattern.Stream, classify(targets, 1))
    }

    @Test
    fun oneTwo() {
        val targets = evenCircles(listOf(100f to 200f, 300f to 200f, 100f to 200f, 300f to 200f))

        Assert.assertEquals(DancePattern.OneTwo, classify(targets, 1))
        Assert.assertEquals(DancePattern.OneTwo, classify(targets, 2))
        Assert.assertEquals(DancePattern.OneTwo, classify(targets, 3))
    }

    @Test
    fun triangle() {
        val corners = listOf(200f to 100f, 330f to 175f, 200f to 250f)
        val targets = evenCircles(corners + corners)

        Assert.assertEquals(DancePattern.Shape, classify(targets, 3))
    }

    @Test
    fun line() {
        val targets = evenCircles(List(5) { 100f + it * 100f to 100f })

        Assert.assertEquals(DancePattern.Shape, classify(targets, 2))
    }

    @Test
    fun zigzag() {
        val targets = evenCircles(listOf(100f to 100f, 200f to 200f, 300f to 100f, 400f to 200f, 500f to 100f))

        Assert.assertEquals(DancePattern.Shape, classify(targets, 2))
    }

    @Test
    fun jump() {
        val targets = arrayOf(circle(0.0, 50f, 50f), circle(300.0, 450f, 300f), circle(1200.0, 60f, 330f))

        Assert.assertEquals(DancePattern.Jump, classify(targets, 1))
    }

    @Test
    fun longGapIsABreak() {
        val targets = arrayOf(circle(0.0, 100f, 100f), circle(DanceTuning.PAUSE_MIN_GAP_MS + 500.0, 400f, 300f))

        Assert.assertEquals(DancePattern.Break, classify(targets, 1))
    }

    @Test
    fun breakOfTheMapIsABreak() {
        val targets = arrayOf(circle(0.0, 100f, 100f), circle(1000.0, 400f, 300f, afterBreak = true))

        Assert.assertEquals(DancePattern.Break, classify(targets, 1))
    }

    @Test
    fun plainMoveIsFlow() {
        val targets = arrayOf(circle(0.0, 100f, 100f), circle(300.0, 180f, 130f), circle(1200.0, 400f, 300f))

        Assert.assertEquals(DancePattern.Flow, classify(targets, 1))
    }

    @Test
    fun sizesAreMeasuredInStandardCircles() {
        val targets = arrayOf(circle(0.0, 100f, 200f), circle(300.0, 300f, 200f), circle(1500.0, 120f, 330f))

        Assert.assertEquals(DancePattern.Jump, classify(targets, 1, 73f))
        Assert.assertEquals(DancePattern.Flow, classify(targets, 1, 134f))
    }

    @Test
    fun sliderEndsCountAsWhereTheCursorLeaves() {
        val targets = arrayOf(
            DanceTarget(DanceTargetKind.SliderHead, 0.0, 100f, 200f, beatLength = 400.0),
            DanceTarget(DanceTargetKind.SliderEnd, 400.0, 300f, 200f, beatLength = 400.0),
            circle(700.0, 305f, 200f)
        )

        Assert.assertEquals(DancePattern.Stack, classify(targets, 2))
    }

    @Test
    fun exactReversalIsTheSameInEveryOrientation() {
        val axis = evenCircles(listOf(100f to 200f, 150f to 200f, 100f to 200f, 150f to 200f))
        val diagonal = evenCircles(listOf(100f to 200f, 135f to 235f, 100f to 200f, 135f to 235f))

        Assert.assertEquals(DancePattern.Flow, classify(axis, 2))
        Assert.assertEquals(DancePattern.Flow, classify(diagonal, 2))
    }

    private fun zigzagWithTurn(degrees: Float): Array<DanceTarget> {
        val w = degrees.toDouble().toRadians()
        val leg = 150f
        val p2x = (100 + leg + leg * cos(w)).toFloat()
        val p2y = (300 + leg * sin(w)).toFloat()

        return evenCircles(listOf(100f to 300f, (100f + leg) to 300f, p2x to p2y, (p2x + leg) to p2y))
    }

    @Test
    fun sharpZigzagStillCounts() {
        val inside = zigzagWithTurn(DanceTuning.SHAPE_ZIGZAG_MAX_DEG - 5f)
        val outside = zigzagWithTurn(DanceTuning.SHAPE_ZIGZAG_MAX_DEG + 5f)

        for (targets in arrayOf(inside, outside)) {
            val back = hypot((targets[2].x - targets[0].x).toDouble(), (targets[2].y - targets[0].y).toDouble())

            Assert.assertTrue(back > DanceTuning.ONE_TWO_RETURN_DIAMETERS * diameter)
        }

        Assert.assertEquals(DancePattern.Shape, classify(inside, 2))
        Assert.assertEquals(DancePattern.Flow, classify(outside, 2))
    }

    @Test
    fun lastPointFallsBackToTheEarlierWindow() {
        val targets = evenCircles(List(5) { 100f + it * 100f to 100f })

        Assert.assertEquals(DancePattern.Shape, classify(targets, 4))
    }

    @Test
    fun overlappingSliderDoesNotMakeATargetItsOwnPredecessor() {
        val targets = arrayOf(
            DanceTarget(DanceTargetKind.SliderHead, 0.0, 100f, 200f, beatLength = 400.0),
            circle(200.0, 400f, 200f),
            DanceTarget(DanceTargetKind.SliderEnd, 400.0, 150f, 200f, beatLength = 400.0)
        )

        Assert.assertEquals(DancePattern.Jump, classify(targets, 1))
    }

    @Test
    fun unevenTimingIsNotOneTwo() {
        val targets = arrayOf(circle(0.0, 100f, 200f), circle(300.0, 300f, 200f), circle(1500.0, 100f, 200f))

        Assert.assertNotEquals(DancePattern.OneTwo, classify(targets, 1))
        Assert.assertNotEquals(DancePattern.OneTwo, classify(targets, 2))
    }

    @Test
    fun breakInsideTheGroupIsNotAShape() {
        val targets = Array(5) { circle(it * 300.0, 100f + it * 100f, 100f, afterBreak = it == 3) }

        Assert.assertNotEquals(DancePattern.Shape, classify(targets, 2))
    }

    @Test
    fun shortHopIsNotOneTwo() {
        val targets = evenCircles(listOf(100f to 200f, 150f to 200f, 100f to 200f, 150f to 200f))

        for (i in 1..3) Assert.assertNotEquals(DancePattern.OneTwo, classify(targets, i))
    }

    @Test
    fun tinyLegsAreNotAShape() {
        val step = (DanceTuning.STACK_MAX_DIAMETERS + DanceTuning.SHAPE_MIN_LEG_DIAMETERS) / 2 * diameter
        val targets = evenCircles(List(5) { 100f + it * step to 100f })

        Assert.assertNotEquals(DancePattern.Shape, classify(targets, 2))
    }

    @Test
    fun gapCountsFromTheEndOfASpinner() {
        val targets = arrayOf(
            DanceTarget(DanceTargetKind.Spinner, 0.0, 256f, 192f, endTime = 3000.0, beatLength = 400.0),
            circle(3400.0, 400f, 100f)
        )

        Assert.assertNotEquals(DancePattern.Break, classify(targets, 1))
    }

    @Test
    fun targetThatDoesNotStartAnObjectIsFlow() {
        val targets = arrayOf(
            DanceTarget(DanceTargetKind.SliderHead, 0.0, 100f, 200f, beatLength = 400.0),
            DanceTarget(DanceTargetKind.SliderEnd, 400.0, 300f, 200f, beatLength = 400.0)
        )

        Assert.assertEquals(DancePattern.Flow, classify(targets, 1))
    }
}
