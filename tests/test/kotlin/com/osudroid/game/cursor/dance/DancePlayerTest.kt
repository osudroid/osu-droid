package com.osudroid.game.cursor.dance

import com.osudroid.beatmaps.parser.BeatmapParser
import kotlin.math.hypot
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DancePlayerTest {
    private val mapName = "Kenji Ninuma - DISCOPRINCE (peppy) [Normal]"
    private val bounds = DanceBounds(-150f, -40f, 662f, 424f)
    private val frame = 16.667

    private class Setup(val generator: DanceGenerator, val player: DancePlayer, val targets: Array<DanceTarget>)

    private fun setup(): Setup {
        val beatmap = BeatmapParser(TestResourceManager.getBeatmapFile(mapName)!!).parse(true).createDroidPlayableBeatmap()
        val targets = DanceTargets.fromBeatmap(beatmap)
        DanceTurn.apply(targets)

        val diameter = DanceTargets.standardDiameter(beatmap.difficulty.difficultyCS)
        val generator = DanceGenerator(targets, bounds, diameter, 256f, 192f)

        return Setup(generator, DancePlayer(generator), targets)
    }

    private fun positionAt(player: DancePlayer, time: Double): FloatArray {
        val out = FloatArray(2)
        player.positionAt(time, out)
        return out
    }

    private fun playUntil(setup: Setup, end: Double) {
        val out = FloatArray(2)
        var t = setup.generator.track.startTime

        while (t <= end) {
            setup.player.positionAt(t, out)
            t += frame
        }
    }

    private fun lastEnd(targets: Array<DanceTarget>): Double {
        val last = targets.last()
        return if (last.kind == DanceTargetKind.Spinner) last.endTime else last.time
    }

    private fun assertOnTheNotes(setup: Setup, from: Double, to: Double) {
        var checked = 0
        var previousTime = Double.NEGATIVE_INFINITY

        for (target in setup.targets) {
            val before = previousTime
            previousTime = target.time

            if (target.kind != DanceTargetKind.Circle && target.kind != DanceTargetKind.SliderHead) continue
            if (target.time <= before) continue
            if (target.time !in from..to) continue

            val p = positionAt(setup.player, target.time)
            val distance = hypot(p[0] - target.x, p[1] - target.y)

            Assert.assertTrue("$distance px off ${target.kind} at ${target.time}", distance <= 1f)
            checked++
        }

        Assert.assertTrue("no target checked in $from..$to", checked > 0)
    }

    @Test
    fun frameByFrameMatchesTheWholeTrack() {
        val played = setup()
        val whole = setup().generator
        whole.generateAll()

        val a = FloatArray(2)
        val b = FloatArray(2)
        var t = played.generator.track.startTime

        while (t <= whole.track.endTime) {
            played.player.positionAt(t, a)
            whole.track.positionAt(t, b)
            Assert.assertEquals("x at $t", b[0], a[0], 0f)
            Assert.assertEquals("y at $t", b[1], a[1], 0f)
            t += frame
        }
    }

    @Test
    fun computesOnlyALittleAhead() {
        val setup = setup()
        val track = setup.generator.track
        val out = FloatArray(2)
        var t = track.startTime

        while (t <= 60_000.0) {
            setup.player.positionAt(t, out)

            if (!setup.generator.isFinished) {
                Assert.assertTrue("end ${track.endTime} too early at $t", track.endTime >= t + DanceTuning.LOOKAHEAD_MS)
                Assert.assertTrue(
                    "end ${track.endTime} too far ahead at $t",
                    track.endTime <= t + DanceTuning.LOOKAHEAD_MS + 2 * DanceTuning.MAX_CHUNK_MS
                )
            }

            t += frame
        }
    }

    @Test
    fun forwardJumpRestartsAndIsBackOnTheNotes() {
        val setup = setup()
        playUntil(setup, 10_000.0)

        positionAt(setup.player, 90_000.0)

        Assert.assertTrue(setup.generator.track.startTime > 80_000.0)
        assertOnTheNotes(setup, 90_000.0, 100_000.0)
    }

    @Test
    fun backwardJumpInsideTheTrackOnlyReads() {
        val setup = setup()
        playUntil(setup, 20_000.0)

        val track = setup.generator.track
        val start = track.startTime
        val end = track.endTime

        positionAt(setup.player, 15_000.0)

        Assert.assertEquals(start, track.startTime, 0.0)
        Assert.assertEquals(end, track.endTime, 0.0)
    }

    @Test
    fun backwardJumpBeforeARestartedTrackRestarts() {
        val setup = setup()
        playUntil(setup, 10_000.0)
        positionAt(setup.player, 90_000.0)

        positionAt(setup.player, 20_000.0)

        Assert.assertTrue(setup.generator.track.startTime < 20_000.0)
        assertOnTheNotes(setup, 20_000.0, 30_000.0)
    }

    @Test
    fun jumpIntoABreakLandsOnTheNextNote() {
        val setup = setup()
        val track = setup.generator.track
        playUntil(setup, 10_000.0)
        positionAt(setup.player, 40_000.0)

        val start = track.startTime
        val target = setup.targets.first { it.time > 47_100.0 }
        val out = FloatArray(2)
        var t = 40_000.0

        while (t < target.time) {
            setup.player.positionAt(t, out)
            t += frame
        }

        setup.player.positionAt(target.time, out)

        Assert.assertTrue(hypot(out[0] - target.x, out[1] - target.y) <= 1f)
        Assert.assertEquals(start, track.startTime, 0.0)
    }

    @Test
    fun nanTimeChangesNothing() {
        val setup = setup()
        val track = setup.generator.track
        playUntil(setup, 10_000.0)

        val start = track.startTime
        val end = track.endTime
        val out = floatArrayOf(7f, 9f)

        setup.player.positionAt(Double.NaN, out)

        Assert.assertEquals(start, track.startTime, 0.0)
        Assert.assertEquals(end, track.endTime, 0.0)
        Assert.assertEquals(7f, out[0], 0f)
        Assert.assertEquals(9f, out[1], 0f)
    }

    @Test
    fun shortForwardJumpOnlyCatchesUp() {
        val setup = setup()
        val whole = setup().generator
        whole.generateAll()

        val track = setup.generator.track
        playUntil(setup, 10_000.0)

        val start = track.startTime
        val time = track.endTime + DanceTuning.RESTART_GAP_MS / 2
        val a = FloatArray(2)
        val b = FloatArray(2)

        setup.player.positionAt(time, a)
        whole.track.positionAt(time, b)

        Assert.assertEquals(start, track.startTime, 0.0)
        Assert.assertEquals(b[0], a[0], 0f)
        Assert.assertEquals(b[1], a[1], 0f)
    }

    @Test
    fun forwardJumpJustPastTheGapRestarts() {
        val setup = setup()
        val track = setup.generator.track
        playUntil(setup, 10_000.0)

        val start = track.startTime
        positionAt(setup.player, track.endTime + DanceTuning.RESTART_GAP_MS + 1.0)

        Assert.assertTrue(track.startTime > start)
    }

    @Test
    fun beforeTheFirstObjectStaysAtTheStart() {
        val setup = setup()
        val track = setup.generator.track

        val first = positionAt(setup.player, -60_000.0)
        val start = track.startTime
        val second = positionAt(setup.player, -60_000.0)

        Assert.assertEquals(256f, first[0], 0f)
        Assert.assertEquals(192f, first[1], 0f)
        Assert.assertEquals(256f, second[0], 0f)
        Assert.assertEquals(192f, second[1], 0f)
        Assert.assertEquals(start, track.startTime, 0.0)
    }

    @Test
    fun afterTheLastObjectStaysWhereItEnded() {
        val setup = setup()
        val track = setup.generator.track
        playUntil(setup, lastEnd(setup.targets) + 1000.0)

        val atEnd = positionAt(setup.player, track.endTime)
        val start = track.startTime
        val late = lastEnd(setup.targets) + 5000.0

        val first = positionAt(setup.player, late)
        val second = positionAt(setup.player, late)

        Assert.assertEquals(atEnd[0], first[0], 0f)
        Assert.assertEquals(atEnd[1], first[1], 0f)
        Assert.assertEquals(atEnd[0], second[0], 0f)
        Assert.assertEquals(atEnd[1], second[1], 0f)
        Assert.assertEquals(start, track.startTime, 0.0)
    }

    @Test
    fun jumpPastTheEndFinishes() {
        val setup = setup()
        val track = setup.generator.track
        playUntil(setup, 10_000.0)

        val late = lastEnd(setup.targets) + 5000.0
        val p = positionAt(setup.player, late)

        Assert.assertTrue(setup.generator.isFinished)
        Assert.assertTrue(p[0].isFinite() && p[1].isFinite())
        Assert.assertTrue(p[0] >= bounds.minX && p[0] <= bounds.maxX)
        Assert.assertTrue(p[1] >= bounds.minY && p[1] <= bounds.maxY)

        val start = track.startTime
        positionAt(setup.player, late)
        Assert.assertEquals(start, track.startTime, 0.0)
    }
}
