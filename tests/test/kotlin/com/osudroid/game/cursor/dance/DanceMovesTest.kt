package com.osudroid.game.cursor.dance

import com.osudroid.math.toRadians
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert
import org.junit.Test

class DanceMovesTest {
    private val out = FloatArray(2)
    private val bounds = DanceBounds(-150f, -40f, 662f, 424f)

    private fun DanceGuide.p(u: Float): Pair<Float, Float> {
        positionAt(u, out)
        return out[0] to out[1]
    }

    private fun gap(x1: Float, y1: Float, duration: Double = 200.0) = DanceGap().apply {
        t1 = duration
        this.x1 = x1
        this.y1 = y1
    }

    @Test
    fun cubicStartsAndEndsOnItsPoints() {
        val guide = DanceGuide()
        guide.setCubic(10f, 20f, 110f, 70f, 0.3f, 0f, 0f, 0.4f, 200f)

        Assert.assertEquals(10f, guide.p(0f).first, 0.001f)
        Assert.assertEquals(20f, guide.p(0f).second, 0.001f)
        Assert.assertEquals(110f, guide.p(1f).first, 0.001f)
        Assert.assertEquals(70f, guide.p(1f).second, 0.001f)
    }

    @Test
    fun cubicLeavesAndArrivesWithItsVelocities() {
        val guide = DanceGuide()
        guide.setCubic(0f, 0f, 100f, 50f, 0.3f, 0f, 0f, 0.4f, 200f)

        val start = guide.p(0f)
        val afterStart = guide.p(0.01f)
        val beforeEnd = guide.p(0.99f)
        val end = guide.p(1f)

        Assert.assertEquals(0.3f, (afterStart.first - start.first) / 2f, 0.02f)
        Assert.assertEquals(0f, (afterStart.second - start.second) / 2f, 0.02f)
        Assert.assertEquals(0f, (end.first - beforeEnd.first) / 2f, 0.02f)
        Assert.assertEquals(0.4f, (end.second - beforeEnd.second) / 2f, 0.02f)
        Assert.assertEquals(0f, guide.exitVx, 0f)
        Assert.assertEquals(0.4f, guide.exitVy, 0f)
    }

    @Test
    fun flowArrivesHeadingForTheNextTarget() {
        val gap = gap(100f, 0f).apply {
            hasNext = true
            nx = 100f
            ny = 100f
            tn = 400.0
        }
        val guide = DanceGuide()

        DanceMoves.flow(gap, guide)

        Assert.assertEquals(0f, guide.exitVx, 0.001f)
        Assert.assertEquals(0.5f, guide.exitVy, 0.001f)
    }

    @Test
    fun flowWithoutANextTargetComesToRest() {
        val gap = gap(100f, 0f)
        val guide = DanceGuide()

        DanceMoves.flow(gap, guide)

        Assert.assertEquals(0f, guide.exitVx, 0f)
        Assert.assertEquals(0f, guide.exitVy, 0f)
    }

    @Test
    fun flowCapsRunawaySpeed() {
        val gap = gap(100f, 0f).apply {
            vx = 10f
            hasNext = true
            nx = 100f
            ny = 100f
            tn = 400.0
        }
        val guide = DanceGuide()

        DanceMoves.flow(gap, guide)

        for (k in 0..50) {
            val x = guide.p(k / 50f).first
            Assert.assertTrue("x=$x at $k", x in -1f..101f)
        }
    }

    @Test
    fun flowOnTheSpotStillMoves() {
        val gap = gap(0f, 0f).apply { vx = 1f }
        val guide = DanceGuide()

        DanceMoves.flow(gap, guide)

        var farthest = 0f
        for (k in 0..50) {
            val (x, y) = guide.p(k / 50f)
            farthest = maxOf(farthest, hypot(x.toDouble(), y.toDouble()).toFloat())
        }

        Assert.assertTrue("farthest=$farthest", farthest > 1f)
        Assert.assertTrue("farthest=$farthest", farthest <= DanceTuning.FLOW_MIN_SPEED * 200f)
    }

    @Test
    fun arcBulgesAgainstTheTurn() {
        val bulge = 200f * DanceTuning.ARC_BULGE_RATIO
        val guide = DanceGuide()

        for ((turn, expected) in listOf(1 to -bulge, -1 to bulge, 0 to bulge)) {
            DanceMoves.arc(gap(200f, 0f).apply { this.turn = turn }, guide)

            Assert.assertEquals(100f, guide.p(0.5f).first, 0.001f)
            Assert.assertEquals("turn=$turn", expected, guide.p(0.5f).second, 0.001f)
        }
    }

    @Test
    fun arcFollowsSidewaysMotionItAlreadyHas() {
        val gap = gap(200f, 0f).apply {
            turn = 1
            vy = 0.5f
        }
        val guide = DanceGuide()

        DanceMoves.arc(gap, guide)

        Assert.assertEquals(200f * DanceTuning.ARC_BULGE_RATIO, guide.p(0.5f).second, 0.001f)
    }

    @Test
    fun arcBulgeIsCapped() {
        val gap = gap(1000f, 0f).apply { turn = -1 }
        val guide = DanceGuide()

        DanceMoves.arc(gap, guide)

        Assert.assertEquals(DanceTuning.ARC_MAX_BULGE, guide.p(0.5f).second, 0.001f)
    }

    @Test
    fun arcExitVelocity() {
        val gap = gap(200f, 0f, 100.0).apply { turn = 1 }
        val guide = DanceGuide()

        DanceMoves.arc(gap, guide)

        Assert.assertEquals(2.0f, guide.exitVx, 0.001f)
        Assert.assertEquals(4 * 200f * DanceTuning.ARC_BULGE_RATIO / 100f, guide.exitVy, 0.001f)
    }

    @Test
    fun arcOnTheSpotIsAPoint() {
        val gap = gap(5f, 6f).apply {
            x0 = 5f
            y0 = 6f
            turn = 1
        }
        val guide = DanceGuide()

        DanceMoves.arc(gap, guide)

        for (k in 0..10) {
            val (x, y) = guide.p(k / 10f)
            Assert.assertEquals(5f, x, 0f)
            Assert.assertEquals(6f, y, 0f)
        }
        Assert.assertEquals(0f, guide.exitVx, 0f)
        Assert.assertEquals(0f, guide.exitVy, 0f)
    }

    @Test
    fun zeroDurationStaysFinite() {
        for (far in listOf(false, true)) {
            for (move in listOf(DanceMoves::flow, DanceMoves::arc)) {
                val gap = gap(if (far) 100f else 0f, 0f, 0.0).apply { turn = 1 }
                val guide = DanceGuide()

                move(gap, guide)
                assertFinite(guide, "far=$far")
            }

            val gap = gap(if (far) 100f else 0f, 0f, 0.0).apply {
                turn = 1
                hasNext = true
                nx = 50f
                ny = 50f
                tn = 200.0
                diameter = 73f
            }

            for (move in listOf(DanceMoves::shape, DanceMoves::loop, DanceMoves::spiral)) {
                val guide = DanceGuide()
                move(gap, guide)
                assertFinite(guide, "far=$far")
            }

            val guide = DanceGuide()
            DanceMoves.flight(gap, guide, bounds)
            assertFinite(guide, "far=$far")
        }
    }

    private fun assertFinite(guide: DanceGuide, message: String) {
        for (u in listOf(0f, 0.5f, 1f)) {
            val (x, y) = guide.p(u)
            Assert.assertTrue("$message u=$u", x.isFinite() && y.isFinite())
        }
        Assert.assertTrue(message, guide.exitVx.isFinite() && guide.exitVy.isFinite())
    }

    @Test
    fun arcBulgesAcrossADiagonal() {
        val bulge = minOf(hypot(100.0, 100.0).toFloat() * DanceTuning.ARC_BULGE_RATIO, DanceTuning.ARC_MAX_BULGE)
        val offset = bulge / sqrt(2f)
        val gap = gap(100f, 100f).apply { turn = 1 }
        val guide = DanceGuide()

        DanceMoves.arc(gap, guide)

        Assert.assertEquals(50f + offset, guide.p(0.5f).first, 0.01f)
        Assert.assertEquals(50f - offset, guide.p(0.5f).second, 0.01f)
    }

    @Test
    fun flowCapsTheArrivalSpeed() {
        val gap = gap(100f, 0f).apply {
            hasNext = true
            nx = 1100f
            ny = 0f
            tn = 300.0
        }
        val guide = DanceGuide()

        DanceMoves.flow(gap, guide)

        val cap = maxOf(0.5f * DanceTuning.FLOW_SPEED_RATIO, DanceTuning.FLOW_MIN_SPEED)
        Assert.assertEquals(cap, guide.exitVx, 0.001f)
        Assert.assertEquals(0f, guide.exitVy, 0.001f)
    }

    @Test
    fun flowIntoArrivesWithTheGivenVelocity() {
        val guide = DanceGuide()

        DanceMoves.flowInto(gap(100f, 0f), guide, 0.1f, 0.2f)
        Assert.assertEquals(0.1f, guide.exitVx, 0f)
        Assert.assertEquals(0.2f, guide.exitVy, 0f)

        DanceMoves.flowInto(gap(100f, 0f), guide, 0f, 3f)
        val cap = maxOf(0.5f * DanceTuning.FLOW_SPEED_RATIO, DanceTuning.FLOW_MIN_SPEED)
        Assert.assertEquals(0f, guide.exitVx, 0f)
        Assert.assertEquals(cap, guide.exitVy, 0.001f)
    }

    @Test
    fun orbitCirclesItsCentre() {
        val guide = DanceGuide()
        guide.setOrbit(100f, 50f, 40f, 0f, 1, 400f, 100f)

        Assert.assertEquals(140f, guide.p(0f).first, 0.001f)
        Assert.assertEquals(50f, guide.p(0f).second, 0.001f)
        // A quarter turn after 100 ms of a 400 ms period, with the angle increasing.
        Assert.assertEquals(100f, guide.p(1f).first, 0.001f)
        Assert.assertEquals(90f, guide.p(1f).second, 0.001f)

        val speed = 2f * PI.toFloat() * 40f / 400f
        Assert.assertEquals(-speed, guide.exitVx, 0.001f)
        Assert.assertEquals(0f, guide.exitVy, 0.001f)

        guide.setOrbit(100f, 50f, 40f, 0f, -1, 400f, 100f)
        Assert.assertEquals(10f, guide.p(1f).second, 0.001f)
        Assert.assertEquals(-speed, guide.exitVx, 0.001f)
        Assert.assertEquals(0f, guide.exitVy, 0.001f)

        guide.setOrbit(100f, 50f, 40f, 0f, -1, 400f, 200f)
        Assert.assertEquals(0f, guide.exitVx, 0.001f)
        Assert.assertEquals(speed, guide.exitVy, 0.001f)
    }

    private fun richGap() = DanceGap().apply {
        x0 = 100f
        y0 = 120f
        t0 = 0.0
        x1 = 300f
        y1 = 200f
        t1 = 400.0
        vx = 0.3f
        vy = -0.2f
        hasNext = true
        nx = 250f
        ny = 330f
        tn = 800.0
        turn = 1
        diameter = 73f
    }

    private fun samples(guide: DanceGuide) =
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).flatMap { guide.p(it).toList() } + listOf(guide.exitVx, guide.exitVy)

    @Test
    fun everyPatternUsesItsMove() {
        val moves: Map<DancePattern, (DanceGap, DanceGuide) -> Unit> = mapOf(
            DancePattern.Break to { gap, guide -> DanceMoves.flight(gap, guide, bounds) },
            DancePattern.Stack to DanceMoves::spiral,
            DancePattern.Stream to DanceMoves::flow,
            DancePattern.Flow to DanceMoves::flow,
            DancePattern.OneTwo to DanceMoves::loop,
            DancePattern.Shape to DanceMoves::shape,
            DancePattern.Jump to DanceMoves::arc
        )

        Assert.assertEquals(DancePattern.entries.toSet(), moves.keys)

        val distinct = listOf(DancePattern.Break, DancePattern.Stack, DancePattern.Flow, DancePattern.OneTwo, DancePattern.Shape, DancePattern.Jump)
            .map { pattern -> DanceGuide().also { moves.getValue(pattern)(richGap(), it) }.let(::samples) }
        Assert.assertEquals("moves must differ on the test gap", distinct.size, distinct.toSet().size)

        for ((pattern, move) in moves) {
            val viaTable = DanceGuide()
            val direct = DanceGuide()

            DanceMoves.forPattern(pattern, richGap(), viaTable, bounds)
            move(richGap(), direct)

            Assert.assertEquals("pattern=$pattern", samples(direct), samples(viaTable))
        }
    }

    // The beat length doubled or halved into the period range.
    private fun expectedPeriod(beatLength: Double): Float {
        var period = beatLength
        while (period < DanceTuning.SPINNER_MIN_PERIOD_MS) period *= 2.0
        while (period > DanceTuning.SPINNER_MAX_PERIOD_MS) period /= 2.0
        return period.toFloat()
    }

    @Test
    fun orbitPeriodFollowsTheBeat() {
        for (beatLength in doubleArrayOf(700.0, 500.0, 333.3, 300.0, 150.0, 60.0)) {
            Assert.assertEquals("beat=$beatLength", expectedPeriod(beatLength), DanceMoves.orbitPeriod(beatLength), 0.001f)
        }

        for (beatLength in doubleArrayOf(0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            Assert.assertEquals(
                "beat=$beatLength", DanceTuning.SPINNER_MAX_PERIOD_MS.toFloat(), DanceMoves.orbitPeriod(beatLength), 0f
            )
        }
    }

    private val centreX = 256f
    private val centreY = 192f

    private fun assertTangent(px: Float, py: Float, angle: Float) {
        val r = DanceTuning.SPINNER_RADIUS
        val ex = centreX + r * cos(angle)
        val ey = centreY + r * sin(angle)
        val dot = (ex - px) * (ex - centreX) + (ey - py) * (ey - centreY)
        val lengths = hypot(ex - px, ey - py) * hypot(ex - centreX, ey - centreY)

        Assert.assertTrue("dot=$dot lengths=$lengths", abs(dot) < 0.001f * lengths)
    }

    @Test
    fun orbitEntryFromOutsideIsATangent() {
        val distance = 2.5f * DanceTuning.SPINNER_RADIUS
        val offset = acos(DanceTuning.SPINNER_RADIUS / distance)

        for (direction in intArrayOf(1, -1)) {
            val right = DanceMoves.orbitEntryAngle(centreX + distance, centreY, centreX, centreY, direction, false)
            Assert.assertEquals("direction=$direction", direction * offset, right, 1e-5f)
            assertTangent(centreX + distance, centreY, right)

            // Screen y grows downwards, so above the centre is at -90 degrees.
            val above = DanceMoves.orbitEntryAngle(centreX, centreY - distance, centreX, centreY, direction, false)
            Assert.assertEquals("direction=$direction", -PI.toFloat() / 2 + direction * offset, above, 1e-5f)
            assertTangent(centreX, centreY - distance, above)
        }
    }

    @Test
    fun orbitEntryFromInsideIsRadial() {
        val inside = DanceTuning.SPINNER_RADIUS / 2

        for (direction in intArrayOf(1, -1)) {
            for (teleport in listOf(false, true)) {
                Assert.assertEquals(
                    PI.toFloat() / 4,
                    DanceMoves.orbitEntryAngle(256f + inside, 192f + inside, 256f, 192f, direction, teleport),
                    1e-5f
                )
                Assert.assertEquals(0f, DanceMoves.orbitEntryAngle(256f, 192f, 256f, 192f, direction, teleport), 0f)
            }
        }
    }

    @Test
    fun teleportNearTheOrbitKeepsTheCursorAngle() {
        val r = DanceTuning.SPINNER_RADIUS
        val alpha = 1f

        for (direction in intArrayOf(1, -1)) {
            val near = r + r / 5
            val nearX = 256f + near * cos(alpha)
            val nearY = 192f + near * sin(alpha)
            Assert.assertEquals(alpha, DanceMoves.orbitEntryAngle(nearX, nearY, 256f, 192f, direction, true), 1e-5f)
            Assert.assertEquals(
                alpha + direction * acos(r / near),
                DanceMoves.orbitEntryAngle(nearX, nearY, 256f, 192f, direction, false),
                1e-4f
            )

            val far = r + r / 2
            val farX = 256f + far * cos(alpha)
            val farY = 192f + far * sin(alpha)
            Assert.assertEquals(
                alpha + direction * acos(r / far),
                DanceMoves.orbitEntryAngle(farX, farY, 256f, 192f, direction, true),
                1e-4f
            )
        }
    }

    @Test
    fun orbitWithoutTimeOrPeriodStaysFinite() {
        for ((period, duration) in listOf(400f to 0f, 400f to -5f, 0f to 100f, -1f to 100f, Float.NaN to 100f)) {
            val guide = DanceGuide()
            guide.setOrbit(100f, 50f, 40f, 1f, 1, period, duration)
            assertFinite(guide, "period=$period duration=$duration")
        }
    }

    @Test
    fun easeIsSlowInTheMiddle() {
        Assert.assertEquals(0f, DanceMoves.ease(0f), 0f)
        Assert.assertEquals(1f, DanceMoves.ease(1f), 0f)
        Assert.assertEquals(0.5f, DanceMoves.ease(0.5f), 0.001f)

        var previous = DanceMoves.ease(0f)
        for (k in 1..100) {
            val current = DanceMoves.ease(k / 100f)
            Assert.assertTrue("not rising at $k", current > previous)
            previous = current
        }

        val middle = DanceMoves.ease(0.52f) - DanceMoves.ease(0.48f)
        val start = DanceMoves.ease(0.04f) - DanceMoves.ease(0f)
        Assert.assertTrue("middle=$middle start=$start", middle < 0.5f * start)
    }

    @Test
    fun longWaitKeepsItsEndpoints() {
        val guide = DanceGuide()
        guide.setCubic(10f, 20f, 110f, 70f, 0.3f, 0f, 0f, 0.4f, 2000f)
        guide.easeWait = true

        Assert.assertEquals(10f, guide.p(0f).first, 0.001f)
        Assert.assertEquals(20f, guide.p(0f).second, 0.001f)
        Assert.assertEquals(110f, guide.p(1f).first, 0.001f)
        Assert.assertEquals(70f, guide.p(1f).second, 0.001f)
    }

    @Test
    fun longWaitIsEased() {
        val e = DanceMoves.ease(0.25f)

        val plain = DanceGuide()
        val eased = DanceGuide()
        plain.setCubic(10f, 20f, 110f, 70f, 0.03f, 0f, 0f, 0.04f, 2000f)
        eased.setCubic(10f, 20f, 110f, 70f, 0.03f, 0f, 0f, 0.04f, 2000f)
        eased.easeWait = true
        assertEased(plain, eased, e)

        eased.setCubic(10f, 20f, 110f, 70f, 0.03f, 0f, 0f, 0.04f, 2000f)
        Assert.assertFalse(eased.easeWait)

        plain.setArc(0f, 0f, 200f, 0f, 40f, 2000f)
        eased.setArc(0f, 0f, 200f, 0f, 40f, 2000f)
        eased.easeWait = true
        assertEased(plain, eased, e)

        eased.setArc(0f, 0f, 200f, 0f, 40f, 2000f)
        Assert.assertFalse(eased.easeWait)
    }

    private fun assertEased(plain: DanceGuide, eased: DanceGuide, e: Float) {
        val gain = 1f / (1f - DanceTuning.WAIT_EASE_DEPTH / 2f)
        val (ex, ey) = eased.p(0.25f)
        val (wx, wy) = plain.p(e)
        val (px, py) = plain.p(0.25f)

        Assert.assertEquals(wx, ex, 0.001f)
        Assert.assertEquals(wy, ey, 0.001f)
        Assert.assertTrue("eased=($ex, $ey) plain=($px, $py)", hypot((ex - px).toDouble(), (ey - py).toDouble()) > 1.0)
        Assert.assertEquals(plain.exitVx * gain, eased.exitVx, 0.001f)
        Assert.assertEquals(plain.exitVy * gain, eased.exitVy, 0.001f)
    }

    private fun assertExitMatchesCurve(guide: DanceGuide, duration: Float, probe: Float, message: String) {
        val (x1, y1) = guide.p(1f)
        val (x0, y0) = guide.p(probe)
        val step = (1f - probe) * duration
        val sx = (x1 - x0) / step
        val sy = (y1 - y0) / step
        val slope = hypot(sx.toDouble(), sy.toDouble()).toFloat()
        val miss = hypot((guide.exitVx - sx).toDouble(), (guide.exitVy - sy).toDouble()).toFloat()

        Assert.assertTrue("$message slope=($sx, $sy) exit=(${guide.exitVx}, ${guide.exitVy})", slope > 0f)
        Assert.assertTrue("$message miss=$miss slope=$slope", miss <= 0.1f * slope)
        Assert.assertTrue("$message direction", guide.exitVx * sx + guide.exitVy * sy > 0f)
    }

    @Test
    fun spiralExitVelocity() {
        val duration = 2f * DanceTuning.SPIRAL_ROUND_MS
        val guide = DanceGuide()

        for (turn in listOf(-1, 1)) {
            val gap = gap(200f, 200f, duration.toDouble()).apply {
                x0 = 203f
                y0 = 200f
                vx = 0.3f
                vy = 0.1f
                diameter = 73f
                this.turn = turn
            }

            DanceMoves.spiral(gap, guide)
            assertExitMatchesCurve(guide, duration, 0.999f, "turn=$turn")
        }
    }

    @Test
    fun flightExitVelocity() {
        val guide = flightGuide(10_000.0)

        // Uses a different probe than the guide itself so the check is not a copy of the formula.
        assertExitMatchesCurve(guide, 10_000f, 0.9995f, "flight")
    }

    @Test
    fun shapeBlendsTowardsTheCorner() {
        val guide = DanceGuide()
        val direct = 100f / 200f
        val cornerX = -minOf(direct * DanceTuning.SHAPE_CORNER_GAIN, DanceTuning.SHAPE_CORNER_MAX_SPEED)

        fun next(degrees: Double) = degrees.toRadians().let {
            100f + 100f * cos(it).toFloat() to 100f * sin(it).toFloat()
        }

        fun tangent(n: Pair<Float, Float>) =
            DanceTuning.SHAPE_TANGENT_GAIN * n.first / 400f to DanceTuning.SHAPE_TANGENT_GAIN * n.second / 400f

        val soft = next(70.0)
        DanceMoves.shape(shapeGap(100f, 0f, soft.first, soft.second), guide)
        Assert.assertEquals(tangent(soft).first, guide.exitVx, 0.001f)
        Assert.assertEquals(tangent(soft).second, guide.exitVy, 0.001f)

        val sharp = next(120.0)
        DanceMoves.shape(shapeGap(100f, 0f, sharp.first, sharp.second), guide)
        Assert.assertEquals(cornerX, guide.exitVx, 0.001f)
        Assert.assertEquals(0f, guide.exitVy, 0.001f)

        val middle = next(95.0)
        val t = tangent(middle)
        DanceMoves.shape(shapeGap(100f, 0f, middle.first, middle.second), guide)
        Assert.assertTrue("exitVx=${guide.exitVx} t=${t.first} c=$cornerX", guide.exitVx > cornerX && guide.exitVx < t.first)
        Assert.assertTrue("exitVy=${guide.exitVy} t=${t.second}", guide.exitVy > 0f && guide.exitVy < t.second)
    }

    private fun shapeGap(x1: Float, y1: Float, nx: Float, ny: Float, turn: Int = 0) = gap(x1, y1).apply {
        hasNext = true
        this.nx = nx
        this.ny = ny
        tn = 400.0
        this.turn = turn
    }

    @Test
    fun shapePassesParallelToItsNeighbours() {
        val guide = DanceGuide()

        DanceMoves.shape(shapeGap(100f, 100f, 200f, 150f), guide)

        Assert.assertEquals(DanceTuning.SHAPE_TANGENT_GAIN * 0.5f, guide.exitVx, 0.001f)
        Assert.assertEquals(DanceTuning.SHAPE_TANGENT_GAIN * 0.375f, guide.exitVy, 0.001f)
    }

    @Test
    fun shapeBendsToTheSideTheMapTurns() {
        val guide = DanceGuide()

        DanceMoves.shape(shapeGap(100f, 0f, 200f, 50f, turn = -1), guide)
        Assert.assertTrue("exitVy=${guide.exitVy}", guide.exitVy < 0f)

        DanceMoves.shape(shapeGap(100f, 0f, 200f, 50f, turn = 1), guide)
        Assert.assertTrue("exitVy=${guide.exitVy}", guide.exitVy > 0f)
    }

    @Test
    fun shapeTurnsBackInASharpCorner() {
        val guide = DanceGuide()

        DanceMoves.shape(shapeGap(200f, 0f, 0f, 10f), guide)

        Assert.assertEquals(-DanceTuning.SHAPE_CORNER_GAIN, guide.exitVx, 0.01f)
        Assert.assertEquals(0f, guide.exitVy, 0.01f)

        var maxX = Float.NEGATIVE_INFINITY
        for (k in 0..200) maxX = maxOf(maxX, guide.p(k / 200f).first)
        Assert.assertTrue("maxX=$maxX", maxX > 200f)
    }

    @Test
    fun shapeWithoutANextTargetIsFlow() {
        val guide = DanceGuide()

        DanceMoves.shape(gap(100f, 50f), guide)

        Assert.assertEquals(0f, guide.exitVx, 0f)
        Assert.assertEquals(0f, guide.exitVy, 0f)
    }

    @Test
    fun loopArrivesFromTheSide() {
        val guide = DanceGuide()

        DanceMoves.loop(gap(200f, 0f).apply { turn = 1 }, guide)

        val angle = DanceTuning.LOOP_ANGLE_DEG.toDouble().toRadians()
        Assert.assertEquals(DanceTuning.LOOP_SPEED_GAIN * cos(angle).toFloat(), guide.exitVx, 0.01f)
        Assert.assertEquals(DanceTuning.LOOP_SPEED_GAIN * sin(angle).toFloat(), guide.exitVy, 0.01f)

        var maxY = 0f
        for (k in 0..200) maxY = maxOf(maxY, abs(guide.p(k / 200f).second))
        Assert.assertTrue("maxY=$maxY", maxY > 30f)
    }

    @Test
    fun loopMirrorsWithTheTurn() {
        val guide = DanceGuide()

        DanceMoves.loop(gap(200f, 0f).apply { turn = 1 }, guide)
        val right = guide.exitVy

        DanceMoves.loop(gap(200f, 0f).apply { turn = -1 }, guide)
        Assert.assertTrue("right=$right left=${guide.exitVy}", right * guide.exitVy < 0f)
    }

    private fun stackGap(diameter: Float = 0f, turn: Int = 0) = gap(200f, 200f, 300.0).apply {
        x0 = 203f
        y0 = 200f
        this.diameter = diameter
        this.turn = turn
    }

    @Test
    fun spiralStartsAndEndsOnItsPoints() {
        val guide = DanceGuide()

        DanceMoves.spiral(stackGap(diameter = 73f), guide)

        Assert.assertEquals(203f, guide.p(0f).first, 0.001f)
        Assert.assertEquals(200f, guide.p(0f).second, 0.001f)
        Assert.assertEquals(200f, guide.p(1f).first, 0.001f)
        Assert.assertEquals(200f, guide.p(1f).second, 0.001f)
    }

    @Test
    fun spiralLeavesTheStackAndComesBack() {
        val guide = DanceGuide()
        val r = DanceTuning.SPIRAL_DIAMETERS * 73f * 300f / DanceTuning.SPIRAL_FULL_TIME_MS

        DanceMoves.spiral(stackGap(diameter = 73f), guide)

        var farthest = 0f
        for (k in 0..200) {
            val (x, y) = guide.p(k / 200f)
            farthest = maxOf(farthest, hypot((x - 200f).toDouble(), (y - 200f).toDouble()).toFloat())
        }

        Assert.assertTrue("farthest=$farthest r=$r", farthest > 0.5f * r && farthest < 1.2f * r + 3f)
    }

    @Test
    fun spiralTurnsWithTheMap() {
        val guide = DanceGuide()

        for (turn in listOf(-1, 1)) {
            DanceMoves.spiral(stackGap(diameter = 73f, turn = turn), guide)

            var u = 0.3f
            while (u <= 0.7f) {
                val (ax, ay) = guide.p(u)
                val (bx, by) = guide.p(u + 0.02f)
                val cross = (ax - 200f) * (by - 200f) - (ay - 200f) * (bx - 200f)
                Assert.assertTrue("turn=$turn u=$u cross=$cross", cross * turn > 0f)
                u += 0.02f
            }
        }
    }

    private fun flightGuide(duration: Double): DanceGuide {
        val gap = gap(400f, 300f, duration).apply {
            x0 = 100f
            y0 = 100f
        }
        val guide = DanceGuide()

        DanceMoves.flight(gap, guide, bounds)
        return guide
    }

    private fun pathLength(guide: DanceGuide): Float {
        val samples = 2000
        var length = 0.0
        var (px, py) = guide.p(0f)

        for (k in 1..samples) {
            val (x, y) = guide.p(k / samples.toFloat())
            length += hypot((x - px).toDouble(), (y - py).toDouble())
            px = x
            py = y
        }
        return length.toFloat()
    }

    @Test
    fun flightEndsOnTheTarget() {
        val guide = flightGuide(10_000.0)

        Assert.assertEquals(400f, guide.p(1f).first, 0.01f)
        Assert.assertEquals(300f, guide.p(1f).second, 0.01f)
    }

    @Test
    fun flightStaysOnScreen() {
        val guide = flightGuide(10_000.0)

        for (k in 0..2000) {
            val (x, y) = guide.p(k / 2000f)
            Assert.assertTrue("x=$x at $k", x >= bounds.minX && x <= bounds.maxX)
            Assert.assertTrue("y=$y at $k", y >= bounds.minY && y <= bounds.maxY)
        }
    }

    @Test
    fun flightCoversAboutItsCruiseLength() {
        val length = pathLength(flightGuide(10_000.0))
        val cruise = DanceTuning.FLIGHT_CRUISE_SPEED * 10_000f

        Assert.assertTrue("length=$length cruise=$cruise", length > 0.65f * cruise && length < 1.35f * cruise)
    }

    @Test
    fun shortFlightGoesStraight() {
        val length = pathLength(flightGuide(300.0))
        val direct = hypot(300.0, 200.0).toFloat()

        Assert.assertTrue("length=$length direct=$direct", length <= 1.05f * direct)
    }
}
