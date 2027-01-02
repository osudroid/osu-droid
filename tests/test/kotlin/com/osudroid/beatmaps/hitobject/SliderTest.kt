package com.osudroid.beatmaps.hitobject

import com.osudroid.GameMode
import com.osudroid.beatmaps.hitobjects.Slider
import com.osudroid.beatmaps.hitobjects.SliderPath
import com.osudroid.beatmaps.hitobjects.SliderPathType
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderTick
import com.osudroid.beatmaps.sections.BeatmapControlPoints
import com.osudroid.beatmaps.sections.BeatmapDifficulty
import com.osudroid.math.Vector2
import org.junit.Assert
import org.junit.Test

class SliderTest {
    @Test
    fun `Test duration uses expected distance when path is extended`() {
        createSlider(listOf(Vector2(0), Vector2(150, 0)), 1000.0).apply {
            Assert.assertEquals(1000.0, distance, 1e-2)
            Assert.assertEquals(10000.0, duration, 1e-2)
        }
    }

    @Test
    fun `Test duration uses actual distance when path is not extended`() {
        createUnextendedSlider().apply {
            Assert.assertEquals(150.0, distance, 1e-2)
            Assert.assertEquals(1500.0, duration, 1e-2)
        }
    }

    @Test
    fun `Test duration of repeating slider uses actual distance when path is not extended`() {
        createUnextendedSlider(repeatCount = 1).apply {
            Assert.assertEquals(1500.0, spanDuration, 1e-2)
            Assert.assertEquals(3000.0, duration, 1e-2)
        }
    }

    @Test
    fun `Test slider ticks use actual distance when path is not extended`() {
        val ticks = createUnextendedSlider().nestedHitObjects.filterIsInstance<SliderTick>()

        Assert.assertEquals(1, ticks.size)
        Assert.assertEquals(1000.0, ticks[0].startTime, 1e-2)
        Assert.assertEquals(100f, ticks[0].position.x, 1e-2f)
    }

    // The path is 150 osu!pixels long and cannot be extended to 1000 osu!pixels as its last two anchor points are equal.
    private fun createUnextendedSlider(repeatCount: Int = 0) =
        createSlider(listOf(Vector2(0), Vector2(150, 0), Vector2(150, 0)), 1000.0, repeatCount)

    // With default control points and difficulty, the slider travels 0.1 osu!pixels per millisecond.
    private fun createSlider(controlPoints: List<Vector2>, expectedDistance: Double, repeatCount: Int = 0) =
        Slider(
            startTime = 0.0,
            position = Vector2(0),
            repeatCount = repeatCount,
            path = SliderPath(SliderPathType.Linear, controlPoints, expectedDistance),
            isNewCombo = true,
            comboOffset = 0,
            nodeSamples = mutableListOf()
        ).apply {
            applyDefaults(BeatmapControlPoints(), BeatmapDifficulty(), GameMode.Standard)
        }
}
