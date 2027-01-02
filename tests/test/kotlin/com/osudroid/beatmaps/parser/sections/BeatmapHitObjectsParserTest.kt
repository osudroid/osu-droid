package com.osudroid.beatmaps.parser.sections

import com.osudroid.GameMode
import com.osudroid.beatmaps.Beatmap
import com.osudroid.beatmaps.constants.SampleBank
import com.osudroid.beatmaps.hitobjects.BankHitSampleInfo
import com.osudroid.beatmaps.hitobjects.Slider
import com.osudroid.beatmaps.sections.BeatmapControlPoints
import com.osudroid.beatmaps.sections.BeatmapDifficulty
import com.osudroid.utils.HitObjectGenerationUtils
import org.junit.Assert
import org.junit.Test

class BeatmapHitObjectsParserTest {
    @Test
    fun `Test hit sample addition bank defaulting to normal bank if not specified`() {
        val beatmap = Beatmap(GameMode.Standard)
        val line = "461,307,72830,6,0,L|476:225,1,78.7500030040742,4|0,3:0|0:0,0:0:0:0:"

        BeatmapHitObjectsParser.parse(beatmap, line)

        val obj = beatmap.hitObjects.objects[0]
        Assert.assertTrue(obj is Slider)

        obj as Slider

        val samples = obj.nodeSamples[0]

        Assert.assertEquals(2, samples.size)

        val firstSample = samples[0]
        val secondSample = samples[1]

        Assert.assertTrue(firstSample is BankHitSampleInfo)
        Assert.assertTrue(secondSample is BankHitSampleInfo)

        firstSample as BankHitSampleInfo
        secondSample as BankHitSampleInfo

        Assert.assertEquals(SampleBank.Drum, firstSample.bank)
        Assert.assertEquals(SampleBank.Drum, secondSample.bank)
    }

    @Test
    fun `Test slider with zero length uses the length of its anchor points`() {
        val slider = parseSlider("100,100,0,2,0,L|200:100,1,0")

        Assert.assertEquals(100.0, slider.distance, 1e-2)
        Assert.assertEquals(100f, slider.path.positionAt(1.0).x, 1e-2f)
    }

    @Test
    fun `Test slider without distance has its repeats removed`() {
        val slider = parseSlider("100,100,0,2,0,L|100:100,5,50,2|0|0|0|0|8")

        Assert.assertEquals(0.0, slider.distance, 1e-2)
        Assert.assertEquals(0, slider.repeatCount)

        // The samples of the head and tail should be kept.
        Assert.assertEquals(2, slider.nodeSamples.size)
        Assert.assertEquals(BankHitSampleInfo.HIT_WHISTLE, (slider.nodeSamples[0][1] as BankHitSampleInfo).name)
        Assert.assertEquals(BankHitSampleInfo.HIT_CLAP, (slider.nodeSamples[1][1] as BankHitSampleInfo).name)
    }

    @Test
    fun `Test Catmull slider with equal middle anchor points is only split in osu!lazer beatmap format`() {
        val line = "0,0,0,2,0,C|300:0|300:0|600:0,1,600"

        // A spline overshoots the repeated anchor point before moving back towards it.
        fun movesBackwards(formatVersion: Int) =
            parseSlider(line, formatVersion).path.calculatedPath.zipWithNext().any { (a, b) -> b.x < a.x }

        Assert.assertTrue(movesBackwards(14))
        Assert.assertFalse(movesBackwards(128))
    }

    @Test
    fun `Test flipping Catmull slider in osu!lazer beatmap format keeps it split`() {
        val slider = parseSlider("0,0,0,2,0,C|300:0|300:0|600:0,1,600", 128)

        slider.applyDefaults(BeatmapControlPoints(), BeatmapDifficulty(), GameMode.Standard)
        HitObjectGenerationUtils.flipSliderInPlaceHorizontally(slider)

        Assert.assertEquals(-600f, slider.path.calculatedPath.last().x, 1e-2f)
        Assert.assertFalse(slider.path.calculatedPath.zipWithNext().any { (a, b) -> b.x > a.x })
    }

    private fun parseSlider(line: String, formatVersion: Int = 14) = Beatmap(GameMode.Standard).let {
        it.formatVersion = formatVersion
        BeatmapHitObjectsParser.parse(it, line)
        it.hitObjects.objects[0] as Slider
    }
}
