package com.osudroid.game.cursor.dance

import com.osudroid.GameMode
import com.osudroid.beatmaps.Beatmap
import com.osudroid.beatmaps.DroidPlayableBeatmap
import com.osudroid.beatmaps.hitobjects.HitCircle
import com.osudroid.beatmaps.hitobjects.HitObject
import com.osudroid.beatmaps.hitobjects.Slider
import com.osudroid.beatmaps.hitobjects.SliderPath
import com.osudroid.beatmaps.hitobjects.SliderPathType
import com.osudroid.beatmaps.hitobjects.Spinner
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderRepeat
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderTick
import com.osudroid.beatmaps.parser.BeatmapParser
import com.osudroid.math.Vector2
import com.osudroid.mods.ModHardRock
import kotlin.math.hypot
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DanceTargetsTest {
    private val mapName = "Kenji Ninuma - DISCOPRINCE (peppy) [Normal]"

    private fun parseMap() =
        BeatmapParser(TestResourceManager.getBeatmapFile(mapName)!!).parse(true).createDroidPlayableBeatmap()

    private fun build(vararg objects: HitObject, mods: List<ModHardRock>? = null): DroidPlayableBeatmap {
        val beatmap = Beatmap(GameMode.Droid).apply {
            for (obj in objects) {
                hitObjects.add(obj)
            }

            for (obj in hitObjects.objects) {
                obj.applyDefaults(controlPoints, difficulty, GameMode.Droid)
                obj.applySamples(controlPoints)
            }
        }

        return beatmap.createDroidPlayableBeatmap(mods)
    }

    @Test
    fun circlesBecomeCircleTargets() {
        val beatmap = build(
            HitCircle(1000.0, Vector2(256, 192), true, 0),
            HitCircle(2000.0, Vector2(320, 192), true, 0),
            HitCircle(3000.0, Vector2(384, 192), true, 0)
        )
        val targets = DanceTargets.fromBeatmap(beatmap)
        val objects = beatmap.hitObjects.objects

        Assert.assertEquals(3, targets.size)

        for (i in targets.indices) {
            Assert.assertEquals(DanceTargetKind.Circle, targets[i].kind)
            Assert.assertEquals(objects[i].startTime, targets[i].time, 0.0)
            Assert.assertEquals(objects[i].gameplayStackedPosition.x, targets[i].x, 0f)
            Assert.assertEquals(objects[i].gameplayStackedPosition.y, targets[i].y, 0f)
        }
    }

    @Test
    fun everyObjectGetsItsTargets() {
        val beatmap = parseMap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        val objects = beatmap.hitObjects.objects

        fun count(kind: DanceTargetKind) = targets.count { it.kind == kind }

        Assert.assertEquals(objects.count { it is HitCircle }, count(DanceTargetKind.Circle))
        Assert.assertEquals(objects.count { it is Slider }, count(DanceTargetKind.SliderHead))
        Assert.assertEquals(objects.count { it is Slider }, count(DanceTargetKind.SliderEnd))
        Assert.assertEquals(objects.count { it is Spinner }, count(DanceTargetKind.Spinner))

        Assert.assertEquals(160, count(DanceTargetKind.Circle))
        Assert.assertEquals(30, count(DanceTargetKind.SliderHead))
        Assert.assertEquals(4, count(DanceTargetKind.Spinner))

        for (i in 1 until targets.size) {
            Assert.assertTrue(targets[i - 1].time <= targets[i].time)
        }

        Assert.assertEquals(objects.first().startTime, targets.first().time, 0.0)
    }

    @Test
    fun sliderTargetsLieOnTheBall() {
        val beatmap = parseMap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        val sliders = beatmap.hitObjects.objects.filterIsInstance<Slider>()
        val ends = targets.filter { it.kind == DanceTargetKind.SliderEnd }
        val heads = targets.filter { it.kind == DanceTargetKind.SliderHead }
        val position = FloatArray(2)

        Assert.assertEquals(sliders.size, ends.size)

        for ((i, slider) in sliders.withIndex()) {
            val end = slider.gameplayStackedEndPosition
            val head = slider.gameplayStackedPosition

            Assert.assertTrue(hypot(ends[i].x - end.x, ends[i].y - end.y) <= 0.5f)

            val ball = ends[i].ball!!

            Assert.assertEquals(slider.gameplayRadius.toFloat(), ball.radius, 0f)

            ball.positionAt(ball.startTime, position)
            Assert.assertTrue(hypot(position[0] - head.x, position[1] - head.y) <= 0.5f)
            Assert.assertEquals(head.x, heads[i].x, 0f)
        }

        val ticks = targets.filter { it.kind == DanceTargetKind.SliderTick }

        Assert.assertTrue(ticks.isNotEmpty())

        for (tick in ticks) {
            tick.ball!!.positionAt(tick.time, position)

            Assert.assertTrue(hypot(tick.x - position[0], tick.y - position[1]) <= 0.5f)
        }
    }

    @Test
    fun ballSamplesHitEveryReversal() {
        val beatmap = parseMap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        val ends = targets.filter { it.kind == DanceTargetKind.SliderEnd }
        val sliders = beatmap.hitObjects.objects.filterIsInstance<Slider>()
        val position = FloatArray(2)

        for ((i, slider) in sliders.withIndex()) {
            for (k in 1 until slider.spanCount) {
                val expected = slider.gameplayStackedPosition + slider.curvePositionAt(k.toDouble() / slider.spanCount)

                ends[i].ball!!.positionAt(slider.startTime + k * slider.spanDuration, position)

                Assert.assertTrue(hypot(position[0] - expected.x, position[1] - expected.y) <= 0.01f)
            }
        }

        Assert.assertTrue(sliders.any { it.spanCount > 1 })
    }

    @Test
    fun valuesComeFromTheParsedMap() {
        val beatmap = parseMap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        val timing = beatmap.controlPoints.timing

        for (target in targets) {
            val expected = DanceTargets.safeBeatLength(timing.controlPointAt(target.time).msPerBeat)
            Assert.assertEquals("beat length at ${target.time}", expected, target.beatLength, 0.0)
        }
        Assert.assertTrue(targets.any { it.beatLength != DanceTuning.DEFAULT_BEAT_MS })

        val spinners = beatmap.hitObjects.objects.filterIsInstance<Spinner>()
        val spinnerTargets = targets.filter { it.kind == DanceTargetKind.Spinner }
        Assert.assertEquals(spinners.size, spinnerTargets.size)

        for ((i, spinner) in spinners.withIndex()) {
            Assert.assertEquals(spinner.endTime, spinnerTargets[i].endTime, 0.0)
            Assert.assertEquals(256f, spinnerTargets[i].x, 0f)
            Assert.assertEquals(192f, spinnerTargets[i].y, 0f)
        }

        for (slider in beatmap.hitObjects.objects.filterIsInstance<Slider>()) {
            val end = targets.single {
                it.kind == DanceTargetKind.SliderEnd && it.ball!!.startTime == slider.startTime && it.time == slider.endTime
            }
            val ticks = targets.count { it.kind == DanceTargetKind.SliderTick && it.ball === end.ball }
            val nested = slider.nestedHitObjects.count {
                (it is SliderTick || it is SliderRepeat) && it.startTime > slider.startTime && it.startTime < slider.endTime
            }

            Assert.assertEquals("slider at ${slider.startTime}", nested, ticks)
        }
    }

    @Test
    fun breaksMarkTheNextObject() {
        val beatmap = parseMap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        val breaks = beatmap.events.breaks
        val marked = targets.filter { it.afterBreak }

        Assert.assertEquals(3, breaks.size)
        Assert.assertEquals(3, marked.size)

        val expected = breaks.map { b -> targets.first { it.startsObject && it.time >= b.endTime } }

        Assert.assertEquals(expected.toSet(), marked.toSet())

        for (target in expected) {
            Assert.assertTrue(target.afterBreak)
        }
    }

    @Test
    fun hardRockUsesFlippedPositions() {
        val beatmap = build(HitCircle(1000.0, Vector2(100, 100), true, 0), mods = listOf(ModHardRock()))
        val targets = DanceTargets.fromBeatmap(beatmap)

        Assert.assertEquals(1, targets.size)
        Assert.assertEquals(284f, targets[0].y, 0f)
    }

    @Test
    fun sliderWithoutLengthBecomesACircle() {
        val slider = Slider(
            1000.0, Vector2(100, 100), 0,
            SliderPath(SliderPathType.Linear, listOf(Vector2(0)), 0.0),
            true, 0, mutableListOf()
        )
        val targets = DanceTargets.fromBeatmap(build(slider))

        Assert.assertEquals(1, targets.size)
        Assert.assertEquals(DanceTargetKind.Circle, targets[0].kind)
    }

    @Test
    fun sliderWithBrokenPathBecomesACircle() {
        val slider = Slider(
            1000.0, Vector2(100, 100), 0,
            SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(Float.NaN, 0f)), 100.0),
            true, 0, mutableListOf()
        )
        val targets = DanceTargets.fromBeatmap(build(slider))

        Assert.assertEquals(1, targets.size)
        Assert.assertEquals(DanceTargetKind.Circle, targets[0].kind)

        for (target in targets) {
            Assert.assertTrue(target.time.isFinite() && target.x.isFinite() && target.y.isFinite())
        }
    }

    @Test
    fun spinnerWithoutDurationIsSkipped() {
        Assert.assertEquals(0, DanceTargets.fromBeatmap(build(Spinner(1000.0, 1000.0, true))).size)
    }

    @Test
    fun objectsWithBrokenPositionAreSkipped() {
        val targets = DanceTargets.fromBeatmap(build(HitCircle(1000.0, Vector2(Float.NaN, 0f), true, 0)))

        Assert.assertEquals(0, targets.size)
    }

    @Test
    fun brokenBeatLengthFallsBack() {
        for (value in listOf(Double.NaN, 0.0, -100.0, Double.POSITIVE_INFINITY)) {
            Assert.assertEquals(DanceTuning.DEFAULT_BEAT_MS, DanceTargets.safeBeatLength(value), 0.0)
        }

        Assert.assertEquals(400.0, DanceTargets.safeBeatLength(400.0), 0.0)
    }

    @Test
    fun standardDiameterUsesStandardCircleSize() {
        Assert.assertEquals(72.96f, DanceTargets.standardDiameter(4f), 0.01f)
    }

    @Test
    fun ballClampsOutsideItsSlider() {
        val targets = DanceTargets.fromBeatmap(parseMap())
        val ball = targets.first { it.ball != null }.ball!!
        val inside = FloatArray(2)
        val outside = FloatArray(2)

        ball.positionAt(ball.startTime, inside)
        ball.positionAt(ball.startTime - 500, outside)
        Assert.assertArrayEquals(inside, outside, 0f)

        ball.positionAt(ball.endTime, inside)
        ball.positionAt(ball.endTime + 500, outside)
        Assert.assertArrayEquals(inside, outside, 0f)
    }
}
