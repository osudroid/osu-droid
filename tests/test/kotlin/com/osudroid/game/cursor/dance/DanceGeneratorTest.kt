package com.osudroid.game.cursor.dance

import com.osudroid.beatmaps.parser.BeatmapParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.round
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DanceGeneratorTest {
    private val mapNames = arrayOf(
        "Kenji Ninuma - DISCOPRINCE (peppy) [Normal]",
        "YOASOBI - Love Letter (ohm002) [Please accept my overflowing emotions.]"
    )

    private val bounds = DanceBounds(-150f, -40f, 662f, 424f)

    private class Generated(val generator: DanceGenerator, val targets: Array<DanceTarget>)

    private fun generatorFor(name: String): Generated {
        val beatmap = BeatmapParser(TestResourceManager.getBeatmapFile(name)!!).parse(true).createDroidPlayableBeatmap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        DanceTurn.apply(targets)

        val diameter = DanceTargets.standardDiameter(beatmap.difficulty.difficultyCS)

        return Generated(DanceGenerator(targets, bounds, diameter, 256f, 192f), targets)
    }

    private fun generatorOf(vararg targets: DanceTarget, diameter: Float = 50f) =
        DanceGenerator(arrayOf(*targets), bounds, diameter, 256f, 192f)

    private fun circle(time: Double, x: Float, y: Float) = DanceTarget(DanceTargetKind.Circle, time, x, y)

    private fun positionAt(track: DanceTrack, time: Double): FloatArray {
        val out = FloatArray(2)
        track.positionAt(time, out)
        return out
    }

    private fun assertOnScreen(track: DanceTrack) {
        val out = FloatArray(2)
        var t = track.startTime

        while (t <= track.endTime) {
            track.positionAt(t, out)
            Assert.assertTrue("not finite at $t", out[0].isFinite() && out[1].isFinite())
            Assert.assertTrue("x ${out[0]} outside at $t", out[0] >= bounds.minX && out[0] <= bounds.maxX)
            Assert.assertTrue("y ${out[1]} outside at $t", out[1] >= bounds.minY && out[1] <= bounds.maxY)
            t += 5.0
        }
    }

    @Test
    fun wholeMapIsFiniteAndOnScreen() {
        for (name in mapNames) {
            val generator = generatorFor(name).generator
            generator.generateAll()

            Assert.assertTrue(generator.isFinished)
            assertOnScreen(generator.track)
        }
    }

    @Test
    fun wholeMapFitsTheFirstCapacity() {
        for (name in mapNames) {
            val generator = generatorFor(name).generator
            val capacity = generator.track.capacity
            generator.generateAll()

            Assert.assertEquals(name, capacity, generator.track.capacity)
        }
    }

    @Test
    fun cursorIsOnEveryObjectWhenItStarts() {
        for (name in mapNames) {
            val generated = generatorFor(name)
            val generator = generated.generator
            generator.generateAll()

            var previousTime = Double.NEGATIVE_INFINITY

            for (target in generated.targets) {
                val time = previousTime
                previousTime = target.time

                if (target.kind != DanceTargetKind.Circle && target.kind != DanceTargetKind.SliderHead) continue
                // One cursor cannot be on two objects at once.
                if (target.time <= time) continue

                val p = positionAt(generator.track, target.time)
                val distance = hypot(p[0] - target.x, p[1] - target.y)

                Assert.assertTrue("$name: $distance px off ${target.kind} at ${target.time}", distance <= 1f)
            }
        }
    }

    @Test
    fun staysNearTheBallDuringSliders() {
        for (name in mapNames) {
            val generated = generatorFor(name)
            val generator = generated.generator
            generator.generateAll()

            val ball = FloatArray(2)
            val targets = generated.targets
            var farthest = 0f

            for (i in targets.indices) {
                val target = targets[i]

                if (target.kind != DanceTargetKind.SliderTick && target.kind != DanceTargetKind.SliderEnd) continue

                val sliderBall = target.ball!!
                val leash = DanceTuning.SLIDER_LEASH_RATIO * sliderBall.radius + 0.5f
                var t = targets[i - 1].time

                while (t <= target.time) {
                    sliderBall.positionAt(t, ball)
                    val p = positionAt(generator.track, t)
                    val distance = hypot(p[0] - ball[0], p[1] - ball[1])
                    Assert.assertTrue("$name: $distance px off the ball at $t", distance <= leash)
                    farthest = maxOf(farthest, distance)
                    t += 5.0
                }
            }

            Assert.assertTrue("$name: farthest=$farthest", farthest > 1f)
        }
    }

    @Test
    fun longSliderGapStaysOnTheLeashAcrossPieces() {
        val samples = 101
        val xs = FloatArray(samples)
        val ys = FloatArray(samples)
        for (i in 0 until samples) {
            val s = i * 500f / (samples - 1)
            xs[i] = if (s <= 300f) 100f + s else 400f
            ys[i] = if (s <= 300f) 100f else 100f + (s - 300f)
        }

        val ball = SliderBall(1000.0, 6000.0, 60f, xs, ys)
        val generator = generatorOf(
            DanceTarget(DanceTargetKind.SliderHead, 1000.0, 100f, 100f),
            DanceTarget(DanceTargetKind.SliderEnd, 6000.0, 400f, 300f, ball = ball),
            circle(6600.0, 100f, 100f)
        )

        var sliderSteps = 0
        while (generator.advance()) {
            val end = generator.track.endTime
            if (end > 1000.0 && end <= 6000.0) sliderSteps++
        }
        Assert.assertTrue("sliderSteps=$sliderSteps", sliderSteps >= 3)

        val track = generator.track
        val leash = DanceTuning.SLIDER_LEASH_RATIO * 60f + 0.5f
        val ballPoint = FloatArray(2)
        val previous = positionAt(track, 1000.0)
        val current = FloatArray(2)
        var t = 1000.0

        while (t <= 6000.0) {
            track.positionAt(t, current)
            ball.positionAt(t, ballPoint)

            val distance = hypot(current[0] - ballPoint[0], current[1] - ballPoint[1])
            Assert.assertTrue("$distance px off the ball at $t", distance <= leash)

            val step = hypot(current[0] - previous[0], current[1] - previous[1])
            Assert.assertTrue("$step px jump at $t", step <= 4f)

            previous[0] = current[0]
            previous[1] = current[1]
            t += 5.0
        }

        val end = positionAt(track, 6000.0)
        Assert.assertTrue(hypot(end[0] - 400f, end[1] - 300f) <= 1f)

        val next = positionAt(track, 6600.0)
        Assert.assertTrue(hypot(next[0] - 100f, next[1] - 100f) <= 1f)
    }

    @Test
    fun touchesEveryTickAndTheEnd() {
        for (name in mapNames) {
            val generated = generatorFor(name)
            val generator = generated.generator
            generator.generateAll()

            var previousTime = Double.NEGATIVE_INFINITY

            for (target in generated.targets) {
                val time = previousTime
                previousTime = target.time

                if (target.kind != DanceTargetKind.SliderTick && target.kind != DanceTargetKind.SliderEnd) continue
                if (target.time <= time) continue

                val p = positionAt(generator.track, target.time)
                val distance = hypot(p[0] - target.x, p[1] - target.y)

                Assert.assertTrue("$name: $distance px off ${target.kind} at ${target.time}", distance <= 1f)
            }
        }
    }

    @Test
    fun cutsTheCornerButStaysOnTheLeash() {
        val ball = SliderBall(1000.0, 1800.0, 60f, floatArrayOf(100f, 200f, 200f), floatArrayOf(100f, 100f, 200f))
        val generator = generatorOf(
            DanceTarget(DanceTargetKind.SliderHead, 1000.0, 100f, 100f),
            DanceTarget(DanceTargetKind.SliderEnd, 1800.0, 200f, 200f, ball = ball)
        )
        generator.generateAll()

        val p = positionAt(generator.track, 1400.0)
        val distance = hypot(p[0] - 200f, p[1] - 100f)

        Assert.assertTrue("distance=$distance", distance > 1f)
        Assert.assertTrue("distance=$distance", distance <= DanceTuning.SLIDER_LEASH_RATIO * 60f + 0.5f)
    }

    @Test
    fun trackTimesStrictlyIncrease() {
        assertTrackGrowsInOrder(generatorFor(mapNames[1]).generator)
        assertTrackGrowsInOrder(generatorOf(circle(1000.0, 100f, 100f), circle(61_000.0, 400f, 300f)))
    }

    private fun assertTrackGrowsInOrder(generator: DanceGenerator) {
        val track = generator.track
        val endTimes = ArrayList<Double>()
        val endXs = ArrayList<Float>()
        val endYs = ArrayList<Float>()

        var previousEnd = track.endTime
        var previousSize = track.size

        while (generator.advance()) {
            Assert.assertTrue("end went back from $previousEnd to ${track.endTime}", track.endTime >= previousEnd)

            if (track.endTime > previousEnd) {
                // Points emitted behind the list end would be dropped silently.
                val expected = (track.endTime - previousEnd) / DanceTuning.STEP_MS
                val added = track.size - previousSize
                Assert.assertTrue(
                    "$added points for $expected steps at ${track.endTime}",
                    added >= expected - 1 && added <= expected + 1
                )

                val p = positionAt(track, track.endTime)
                endTimes.add(track.endTime)
                endXs.add(p[0])
                endYs.add(p[1])
            }

            previousEnd = track.endTime
            previousSize = track.size
        }

        // Every piece end must survive later pieces unchanged.
        for (i in endTimes.indices) {
            val p = positionAt(track, endTimes[i])
            Assert.assertEquals(endXs[i], p[0], 0f)
            Assert.assertEquals(endYs[i], p[1], 0f)
        }
    }

    @Test
    fun landingPieceIsNeverShort() {
        for (gap in doubleArrayOf(DanceTuning.MAX_CHUNK_MS + 2.0, 300.0, 499.0, 501.0, 740.0, 1000.0)) {
            val generator = generatorOf(circle(1000.0, 100f, 100f), circle(1000.0 + gap, 400f, 300f))
            val track = generator.track
            var previousEnd = track.endTime
            var lastPiece = 0.0

            while (generator.advance()) {
                val piece = track.endTime - previousEnd
                Assert.assertTrue("gap=$gap piece=$piece", piece <= 2 * DanceTuning.MAX_CHUNK_MS + 0.001)
                if (track.endTime > 1000.0) lastPiece = piece
                previousEnd = track.endTime
            }

            Assert.assertEquals(1000.0 + gap, track.endTime, 0.0)
            Assert.assertTrue("gap=$gap last=$lastPiece", lastPiece >= minOf(gap, DanceTuning.MAX_CHUNK_MS) - 0.001)
        }
    }

    @Test
    fun gapJustAboveAChunkLandsSmoothly() {
        val gap = DanceTuning.MAX_CHUNK_MS + 4.0
        val circles = Array(8) { circle(1000.0 + it * gap, if (it % 2 == 0) 156f else 356f, 192f) }
        val generator = DanceGenerator(circles, bounds, 73f, 256f, 192f)
        generator.generateAll()

        for (target in circles) {
            val p0 = positionAt(generator.track, target.time - 16.0)
            var previousVx = 0f
            var previousVy = 0f

            for (k in 0 until 4) {
                val time = target.time - 12.0 + 4.0 * k
                val p = positionAt(generator.track, time)
                val vx = (p[0] - p0[0]) / 4f
                val vy = (p[1] - p0[1]) / 4f
                p0[0] = p[0]
                p0[1] = p[1]

                if (k > 0) {
                    val change = hypot(vx - previousVx, vy - previousVy)
                    Assert.assertTrue("change=$change at $time", change < 0.5f)
                }
                previousVx = vx
                previousVy = vy
            }
        }
    }

    @Test
    fun noStepIsLongerThanTwoChunks() {
        val generator = generatorOf(circle(1000.0, 100f, 100f), circle(61_000.0, 400f, 300f))
        val track = generator.track
        var previousEnd = track.endTime

        while (generator.advance()) {
            Assert.assertTrue(track.endTime - previousEnd <= 2 * DanceTuning.MAX_CHUNK_MS + 0.001)
            previousEnd = track.endTime
        }

        val p = positionAt(track, 61_000.0)
        Assert.assertEquals(400f, p[0], 0.01f)
        Assert.assertEquals(300f, p[1], 0.01f)

        val previous = positionAt(track, 1000.0)
        val current = FloatArray(2)
        var t = 1005.0

        while (t <= 61_000.0) {
            track.positionAt(t, current)
            val step = hypot(current[0] - previous[0], current[1] - previous[1])
            Assert.assertTrue("$step px jump at $t", step <= 2f)
            previous[0] = current[0]
            previous[1] = current[1]
            t += 5.0
        }

        val middle = positionAt(track, 31_000.0)
        Assert.assertTrue(hypot(middle[0] - 100f, middle[1] - 100f) > 20f)
        Assert.assertTrue(hypot(middle[0] - 400f, middle[1] - 300f) > 20f)
    }

    @Test
    fun twoRunsAreIdentical() {
        val a = generatorFor(mapNames[0]).generator
        val b = generatorFor(mapNames[0]).generator
        a.generateAll()
        // A second run on a used generator must not inherit state from the first.
        a.generateAll()
        b.generateAll()

        Assert.assertEquals(a.track.startTime, b.track.startTime, 0.0)
        Assert.assertEquals(a.track.endTime, b.track.endTime, 0.0)

        val pa = FloatArray(2)
        val pb = FloatArray(2)
        var t = a.track.startTime

        while (t <= a.track.endTime) {
            a.track.positionAt(t, pa)
            b.track.positionAt(t, pb)
            Assert.assertEquals(pa[0].toRawBits(), pb[0].toRawBits())
            Assert.assertEquals(pa[1].toRawBits(), pb[1].toRawBits())
            t += 5.0
        }
    }

    @Test
    fun objectsAtTheSameTimeDoNotBreakTheTrack() {
        val generator = generatorOf(
            circle(1000.0, 100f, 100f),
            circle(1000.0, 300f, 300f),
            circle(1001.0, 200f, 200f),
            circle(1500.0, 150f, 250f)
        )
        generator.generateAll()

        assertOnScreen(generator.track)

        val p = positionAt(generator.track, 1500.0)
        Assert.assertEquals(150f, p[0], 0.01f)
        Assert.assertEquals(250f, p[1], 0.01f)
    }

    @Test
    fun targetOutsideTheScreenIsApproachedToTheEdge() {
        val generator = generatorOf(circle(1000.0, -400f, 192f), circle(2000.0, 256f, 192f))
        generator.generateAll()

        assertOnScreen(generator.track)

        val edge = positionAt(generator.track, 1000.0)
        val early = positionAt(generator.track, 400.0)
        Assert.assertEquals(bounds.minX, edge[0], 0.01f)
        // Along the approach only, a sideways bulge would hide an early arrival.
        Assert.assertTrue("early=${early[0]}", abs(early[0] - edge[0]) > 20f)

        val short = generatorOf(circle(1000.0, 256f, 192f), circle(1400.0, -1200f, 192f), circle(2400.0, 256f, 192f))
        short.generateAll()

        assertOnScreen(short.track)

        val shortEdge = positionAt(short.track, 1400.0)
        val shortEarly = positionAt(short.track, 1160.0)
        Assert.assertEquals(bounds.minX, shortEdge[0], 0.01f)
        Assert.assertTrue("early=${shortEarly[0]}", abs(shortEarly[0] - shortEdge[0]) > 20f)
    }

    @Test
    fun noTargetsFinishesAtOnce() {
        val generator = generatorOf()

        Assert.assertTrue(generator.isFinished)
        Assert.assertFalse(generator.advance())
        Assert.assertEquals(1, generator.track.size)
    }

    @Test
    fun farJumpsUseTheArc() {
        val far = generatorOf(circle(1000.0, 100f, 192f), circle(1400.0, 400f, 192f), diameter = 73f)
        far.generateAll()
        Assert.assertTrue(abs(positionAt(far.track, 1200.0)[1] - 192f) > 20f)

        val near = generatorOf(circle(1000.0, 100f, 192f), circle(1400.0, 200f, 192f), diameter = 73f)
        near.generateAll()
        Assert.assertTrue(abs(positionAt(near.track, 1200.0)[1] - 192f) < 5f)
    }

    // The spin of spinnerTrack() once the entry has settled.
    private val spinFrom = 2200.0
    private val spinTo = 4000.0

    private fun spinnerTrack(beatLength: Double = 500.0, turn: Int = 0): DanceTrack {
        val spinner = DanceTarget(DanceTargetKind.Spinner, 2000.0, 256f, 192f, 4000.0, beatLength = beatLength)
        spinner.turn = turn

        val generator = generatorOf(circle(1000.0, 100f, 100f), spinner, circle(4600.0, 400f, 300f))
        generator.generateAll()
        return generator.track
    }

    // Wrapped angle steps around the spinner center, one per 5 ms.
    private fun angleSteps(track: DanceTrack): List<Double> {
        val steps = ArrayList<Double>()
        var p = positionAt(track, spinFrom)
        var previous = atan2((p[1] - 192f).toDouble(), (p[0] - 256f).toDouble())
        var t = spinFrom + 5.0

        while (t <= spinTo) {
            p = positionAt(track, t)
            val angle = atan2((p[1] - 192f).toDouble(), (p[0] - 256f).toDouble())
            var step = angle - previous
            if (step > PI) step -= 2 * PI
            if (step < -PI) step += 2 * PI
            steps.add(step)
            previous = angle
            t += 5.0
        }

        return steps
    }

    @Test
    fun circlesTheCentreAtItsRadius() {
        val track = spinnerTrack()
        var t = spinFrom

        while (t <= spinTo) {
            val p = positionAt(track, t)
            val distance = hypot(p[0] - 256f, p[1] - 192f)
            Assert.assertTrue(
                "distance=$distance at $t",
                distance >= DanceTuning.SPINNER_RADIUS - 12f && distance <= DanceTuning.SPINNER_RADIUS + 12f
            )
            t += 5.0
        }
    }

    @Test
    fun entersTheOrbitOnItsRadius() {
        val p = positionAt(spinnerTrack(), 2000.0)

        Assert.assertEquals(DanceTuning.SPINNER_RADIUS, hypot(p[0] - 256f, p[1] - 192f), 1f)
    }

    // The beat length doubled or halved into the period range.
    private fun expectedPeriod(beatLength: Double): Double {
        var period = beatLength
        while (period < DanceTuning.SPINNER_MIN_PERIOD_MS) period *= 2.0
        while (period > DanceTuning.SPINNER_MAX_PERIOD_MS) period /= 2.0
        return period
    }

    @Test
    fun turnsInTimeWithTheBeat() {
        val steps = angleSteps(spinnerTrack())
        val total = steps.sum()
        val expected = 2 * PI * (spinTo - spinFrom) / expectedPeriod(500.0)

        Assert.assertEquals("total=$total", expected, total, 0.2 * expected)
        Assert.assertTrue("not turning one way", steps.all { it > 0.0 })
    }

    @Test
    fun turnsWithTheMap() {
        val total = angleSteps(spinnerTrack(turn = -1)).sum()
        val expected = -2 * PI * (spinTo - spinFrom) / expectedPeriod(500.0)

        Assert.assertEquals("total=$total", expected, total, 0.2 * -expected)
    }

    @Test
    fun periodStaysInItsRange() {
        for (beatLength in doubleArrayOf(700.0, 150.0, 60.0)) {
            val total = angleSteps(spinnerTrack(beatLength = beatLength)).sum()
            val expected = 2 * PI * (spinTo - spinFrom) / expectedPeriod(beatLength)

            Assert.assertEquals("beat=$beatLength total=$total", expected, total, 0.2 * expected)
        }
    }

    @Test
    fun backToBackSpinnersHandOverWithoutAHop() {
        for (turn in intArrayOf(1, -1)) {
            val first = DanceTarget(DanceTargetKind.Spinner, 2000.0, 256f, 192f, 4000.0)
            val second = DanceTarget(DanceTargetKind.Spinner, 4000.0, 256f, 192f, 6000.0)
            first.turn = turn
            second.turn = turn

            val generator = generatorOf(circle(1000.0, 100f, 100f), first, second, circle(6600.0, 400f, 300f))
            generator.generateAll()

            // The orbit alone moves several pixels per step, so the bound follows its speed.
            val orbitStep = 2 * PI * DanceTuning.SPINNER_RADIUS / expectedPeriod(DanceTuning.DEFAULT_BEAT_MS) *
                DanceTuning.STEP_MS
            val previous = positionAt(generator.track, 3950.0)
            var t = 3950.0 + DanceTuning.STEP_MS

            while (t <= 4050.0) {
                val p = positionAt(generator.track, t)
                val step = hypot(p[0] - previous[0], p[1] - previous[1])
                Assert.assertTrue("turn=$turn step=$step orbitStep=$orbitStep at $t", step < 1.2 * orbitStep)
                previous[0] = p[0]
                previous[1] = p[1]
                t += DanceTuning.STEP_MS
            }
        }
    }

    @Test
    fun leavesTheSpinnerForTheNextNote() {
        val p = positionAt(spinnerTrack(), 4600.0)

        Assert.assertEquals(400f, p[0], 0.01f)
        Assert.assertEquals(300f, p[1], 0.01f)
    }

    @Test
    fun restartAtASpinnerStandsOnItsOrbit() {
        val generator = generatorOf(
            circle(1000.0, 100f, 100f),
            DanceTarget(DanceTargetKind.Spinner, 2000.0, 256f, 192f, 4000.0),
            circle(9000.0, 400f, 300f)
        )

        generator.restart(6000.0)
        Assert.assertEquals(4000.0, generator.track.startTime, 0.0)

        val p = positionAt(generator.track, 4000.0)
        Assert.assertEquals(256f + DanceTuning.SPINNER_RADIUS, p[0], 0f)
        Assert.assertEquals(192f, p[1], 0f)
    }

    @Test
    fun restartBeginsAtRestShortlyBeforeTheTime() {
        val circles = Array(39) { circle(1000.0 + it * 500.0, 100f + (it % 5) * 60f, 100f + (it % 3) * 80f) }
        val generator = DanceGenerator(circles, bounds, 50f, 256f, 192f)

        generator.restart(10_300.0)
        val resume = circles.last { it.time <= 10_300.0 - DanceTuning.RESTART_MARGIN_MS }
        Assert.assertEquals(resume.time, generator.track.startTime, 0.0)
        Assert.assertFalse(generator.startsAtBeginning)

        val p = positionAt(generator.track, resume.time)
        Assert.assertEquals(resume.x, p[0], 0f)
        Assert.assertEquals(resume.y, p[1], 0f)

        generator.restart(1500.0)
        Assert.assertTrue(generator.startsAtBeginning)
        Assert.assertEquals(circles[0].time - DanceTuning.LEAD_IN_MS, generator.track.startTime, 0.0)
    }

    @Test
    fun sliderLeavingTheScreenStaysInside() {
        val ball = SliderBall(1000.0, 1800.0, 60f, floatArrayOf(300f, 300f), floatArrayOf(200f, 600f))
        val generator = generatorOf(
            DanceTarget(DanceTargetKind.SliderHead, 1000.0, 300f, 200f),
            DanceTarget(DanceTargetKind.SliderEnd, 1800.0, 300f, 600f, ball = ball),
            circle(2400.0, 100f, 100f)
        )
        generator.generateAll()

        assertOnScreen(generator.track)

        val p = positionAt(generator.track, 2400.0)
        Assert.assertEquals(100f, p[0], 0.01f)
        Assert.assertEquals(100f, p[1], 0.01f)
    }

    @Test
    fun oneTwoGetsALoop() {
        val generator = generatorOf(
            circle(1000.0, 100f, 200f),
            circle(1300.0, 300f, 200f),
            circle(1600.0, 100f, 200f),
            circle(1900.0, 300f, 200f),
            diameter = 73f
        )
        generator.generateAll()

        var sideways = 0f
        var beyond = 0f
        var t = 1300.0

        while (t <= 1600.0) {
            val p = positionAt(generator.track, t)
            sideways = maxOf(sideways, abs(p[1] - 200f))
            beyond = maxOf(beyond, 100f - p[0])
            t += 5.0
        }

        Assert.assertTrue("sideways=$sideways", sideways > 20f)
        // Only the loop arrives moving away from the target's side of the line.
        Assert.assertTrue("beyond=$beyond", beyond > 2f)
    }

    @Test
    fun shapeBendsWithTheTurn() {
        val points = listOf(100f to 100f, 200f to 200f, 300f to 100f, 400f to 200f, 500f to 100f)

        fun trackWithTurn(turn: Int): DanceTrack {
            val targets = Array(points.size) { circle(1000.0 + it * 300.0, points[it].first, points[it].second) }
            for (target in targets) target.turn = turn

            val generator = DanceGenerator(targets, bounds, 73f, 256f, 192f)
            generator.generateAll()
            return generator.track
        }

        val left = trackWithTurn(-1)
        val right = trackWithTurn(1)
        var difference = 0f
        var t = 1300.0

        while (t <= 2200.0) {
            val a = positionAt(left, t)
            val b = positionAt(right, t)
            difference = maxOf(difference, hypot(a[0] - b[0], a[1] - b[1]))
            t += 5.0
        }

        Assert.assertTrue("difference=$difference", difference > 3f)
    }

    @Test
    fun stackGetsASpiral() {
        val generator = generatorOf(circle(1000.0, 200f, 200f), circle(1300.0, 200f, 200f), diameter = 73f)
        generator.generateAll()

        var farthest = 0f
        var t = 1050.0

        while (t <= 1250.0) {
            val p = positionAt(generator.track, t)
            farthest = maxOf(farthest, hypot(p[0] - 200f, p[1] - 200f))
            t += 5.0
        }

        Assert.assertTrue("farthest=$farthest", farthest > 5f)
    }

    // Mean speed along the path, in px per ms.
    private fun speedBetween(track: DanceTrack, from: Double, to: Double): Float {
        val previous = positionAt(track, from)
        val current = FloatArray(2)
        var length = 0f
        var t = from

        while (t + DanceTuning.STEP_MS <= to) {
            t += DanceTuning.STEP_MS
            track.positionAt(t, current)
            length += hypot(current[0] - previous[0], current[1] - previous[1])
            previous[0] = current[0]
            previous[1] = current[1]
        }

        return length / (t - from).toFloat()
    }

    @Test
    fun longWaitIsSlowInTheMiddle() {
        // Neighbors on the same line keep the cursor moving at both ends of the measured gap.
        fun ratios(gap: Double): Pair<Float, Float> {
            val circles = Array(4) { circle(1000.0 + it * gap, 31f + it * 150f, 192f) }
            val generator = DanceGenerator(circles, bounds, 73f, 256f, 192f)
            generator.generateAll()

            val start = circles[1].time
            val end = circles[2].time
            val middle = (start + end) / 2
            val inMiddle = speedBetween(generator.track, middle - 76.0, middle + 76.0)

            return inMiddle / speedBetween(generator.track, start, start + 150.0) to
                inMiddle / speedBetween(generator.track, end - 150.0, end)
        }

        val long = ratios(DanceTuning.LONG_WAIT_MS + 300.0)
        Assert.assertTrue("long=$long", long.first < 0.7f && long.second < 0.7f)

        val short = ratios(DanceTuning.LONG_WAIT_MS - 200.0)
        Assert.assertTrue("short=$short", short.first > 0.7f && short.second > 0.7f)
    }

    @Test
    fun velocityChangesStayBoundedOnWholeMaps() {
        val limit = 1.5f * DanceTuning.MAX_ACCELERATION * DanceTuning.STEP_MS.toFloat()

        for (name in mapNames) {
            val generated = generatorFor(name)
            val track = generated.generator.track
            generated.generator.generateAll()

            val targets = generated.targets
            val teleports = (1 until targets.size).filter { targets[it].time <= targets[it - 1].time }.map { targets[it].time }

            for (i in 2 until track.size) {
                val t0 = track.timeAt(i - 2)
                val t1 = track.timeAt(i - 1)
                val t2 = track.timeAt(i)
                if (teleports.any { it in t0..t2 }) continue

                val v1x = (track.xAt(i - 1) - track.xAt(i - 2)) / (t1 - t0)
                val v1y = (track.yAt(i - 1) - track.yAt(i - 2)) / (t1 - t0)
                val v2x = (track.xAt(i) - track.xAt(i - 1)) / (t2 - t1)
                val v2y = (track.yAt(i) - track.yAt(i - 1)) / (t2 - t1)
                val change = hypot(v2x - v1x, v2y - v1y)

                Assert.assertTrue("$name: velocity change $change at $t1", change <= limit)
            }
        }
    }

    @Test
    fun arrivesAtTheOrbitAlongItsTangent() {
        for (turn in intArrayOf(1, -1)) {
            val track = spinnerTrack(turn = turn)
            var t = 2000.0 - 12.0

            while (t <= 2000.0) {
                val before = positionAt(track, t - DanceTuning.STEP_MS)
                val p = positionAt(track, t)
                val vx = (p[0] - before[0]) / DanceTuning.STEP_MS.toFloat()
                val vy = (p[1] - before[1]) / DanceTuning.STEP_MS.toFloat()
                val rx = p[0] - 256f
                val ry = p[1] - 192f
                val r = hypot(rx, ry)
                val tangential = turn * (rx * vy - ry * vx) / r
                val radial = (rx * vx + ry * vy) / r

                Assert.assertTrue("turn=$turn tangential=$tangential radial=$radial at $t", tangential > 2f * abs(radial))
                t += DanceTuning.STEP_MS
            }
        }
    }

    @Test
    fun longSpinKeepsItsRadiusAcrossPieces() {
        val spinner = DanceTarget(DanceTargetKind.Spinner, 2000.0, 256f, 192f, 5500.0)
        val generator = generatorOf(circle(1000.0, 100f, 100f), spinner)
        var calls = 0

        while (generator.advance()) {
            if (generator.track.endTime > spinner.time) calls++
        }

        Assert.assertTrue("calls=$calls", calls >= 5)

        var t = spinner.time + 300.0
        while (t <= spinner.endTime) {
            val p = positionAt(generator.track, t)
            Assert.assertEquals("at $t", DanceTuning.SPINNER_RADIUS, hypot(p[0] - 256f, p[1] - 192f), 3f)
            t += DanceTuning.STEP_MS
        }

        val orbitStep = 2 * PI * DanceTuning.SPINNER_RADIUS / expectedPeriod(spinner.beatLength) * DanceTuning.STEP_MS
        val previous = positionAt(generator.track, spinner.time)
        t = spinner.time + DanceTuning.STEP_MS
        while (t <= spinner.endTime) {
            val p = positionAt(generator.track, t)
            val step = hypot(p[0] - previous[0], p[1] - previous[1])
            Assert.assertTrue("step=$step orbitStep=$orbitStep at $t", step <= 1.2 * orbitStep)
            previous[0] = p[0]
            previous[1] = p[1]
            t += DanceTuning.STEP_MS
        }
    }

    @Test
    fun pieceJointsLieOnTheRaster() {
        val generator = generatorOf(circle(1000.0, 100f, 100f), circle(4000.0, 400f, 300f))
        val track = generator.track
        val ends = ArrayList<Double>()

        while (generator.advance()) {
            if (track.endTime > 1000.0) ends.add(track.endTime)
        }

        Assert.assertTrue("ends=$ends", ends.size >= 2)
        for (end in ends.dropLast(1)) {
            val steps = (end - 1000.0) / DanceTuning.STEP_MS
            Assert.assertEquals("end=$end", round(steps), steps, 0.001 / DanceTuning.STEP_MS)
        }
    }

    @Test
    fun spinnerAsLastTargetEndsTheTrack() {
        val spinner = DanceTarget(DanceTargetKind.Spinner, 2000.0, 256f, 192f, 4000.0)
        val generator = generatorOf(circle(1000.0, 100f, 100f), spinner)
        generator.generateAll()

        Assert.assertTrue(generator.isFinished)
        Assert.assertEquals(spinner.endTime, generator.track.endTime, 0.0)
    }

    @Test
    fun breakGetsAFlight() {
        val generator = generatorOf(circle(1000.0, 100f, 100f), circle(11_000.0, 400f, 300f), diameter = 73f)
        generator.generateAll()

        val previous = positionAt(generator.track, 1000.0)
        val current = FloatArray(2)
        var length = 0f
        var t = 1005.0

        while (t <= 11_000.0) {
            generator.track.positionAt(t, current)
            length += hypot(current[0] - previous[0], current[1] - previous[1])
            previous[0] = current[0]
            previous[1] = current[1]
            t += 5.0
        }

        val direct = hypot(300f, 200f)
        Assert.assertTrue("length=$length direct=$direct", length > 2f * direct)

        val p = positionAt(generator.track, 11_000.0)
        Assert.assertEquals(400f, p[0], 0.01f)
        Assert.assertEquals(300f, p[1], 0.01f)
    }
}
