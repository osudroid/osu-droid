package com.osudroid.beatmaps.hitobject

import com.osudroid.GameMode
import com.osudroid.beatmaps.Beatmap
import com.osudroid.beatmaps.hitobjects.Slider
import com.osudroid.beatmaps.hitobjects.SliderPath
import com.osudroid.beatmaps.hitobjects.SliderPathType
import com.osudroid.beatmaps.parser.sections.BeatmapHitObjectsParser
import com.osudroid.math.Vector2
import com.osudroid.utils.PathApproximation
import org.junit.Assert
import org.junit.Test

class SliderPathTest {
    @Test
    fun `Test bezier path without stopping points`() {
        parsePath("387,350,73381,6,0,B|262:394|299:299|153:344,1,215.999993408203,10|0,2:0|3:0,2:0:0:0:").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test bezier path with stopping points`() {
        parsePath("45,352,22787,6,0,B|-27:363|-27:363|3:269,1,170.999994781494,4|10,1:2|2:0,2:0:0:0:").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            Assert.assertTrue(Vector2(-72, 11) in calculatedPath)
            testPathValidity()
        }
    }

    @Test
    fun `Test linear path`() {
        parsePath("36,53,24587,2,0,L|102:42,1,56.9999982604981,10|0,1:2|2:0,2:0:0:0:").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test perfect curve path with 3 anchor points`() {
        parsePath("117,124,25187,6,0,P|167:148|196:196,1,113.999996520996,4|2,1:2|2:0,2:0:0:0:").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test perfect curve path with more than 3 anchor points`() {
        parsePath("117,124,25187,6,0,P|167:148|196:196|225:225,1,113.999996520996,4|2,1:2|2:0,2:0:0:0:").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test catmull path`() {
        parsePath("416,320,11119,6,0,C|416:320|128:320,1,280").apply {
            Assert.assertEquals(expectedDistance!!, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test catmull path with two equal last anchor points`() {
        parsePath("416,320,11119,6,0,C|416:320|128:320|128:320,1,300").apply {
            Assert.assertEquals(300.0, cumulativeLength.last(), 1e-2)
            // Slightly less than 300 as the length removed when simplifying the path still counts towards its distance.
            Assert.assertEquals(-299.682f, calculatedPath.last().x, 1e-2f)
            testPathValidity()
        }
    }

    @Test
    fun `Test linear path with two equal last anchor points is not extended`() {
        SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(100, 0), Vector2(100, 0)), 200.0).apply {
            Assert.assertEquals(controlPoints, calculatedPath)
            Assert.assertEquals(100.0, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test path with more than two equal consecutive anchor points only keeps one of them`() {
        val start = Vector2(0f)
        val middle = Vector2(100f, 0f)
        val end = Vector2(200f, 0f)

        SliderPath(SliderPathType.Linear, listOf(start, middle, middle, middle, end), 200.0).apply {
            Assert.assertEquals(listOf(start, middle, end), calculatedPath)
        }
    }

    @Test
    fun `Test perfect curve path starts at first anchor point`() {
        // The first point of this arc is not exactly at the first anchor point due to rounding.
        val controlPoints = listOf(Vector2(0f), Vector2(68f, -36f), Vector2(156f, -28f))

        SliderPath(SliderPathType.PerfectCurve, controlPoints, 160.0).apply {
            Assert.assertEquals(controlPoints[0], calculatedPath[0])
            Assert.assertEquals(17, calculatedPath.size)
        }
    }

    @Test
    fun `Test positionAt in linear path with two equal last anchor points`() {
        SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(100, 0), Vector2(100, 0)), 200.0).apply {
            Assert.assertEquals(50f, positionAt(0.5).x, 1e-2f)
            Assert.assertEquals(100f, positionAt(1.0).x, 1e-2f)
        }
    }

    @Test
    fun `Test bezier path with two equal last anchor points is extended`() {
        SliderPath(SliderPathType.Bezier, listOf(Vector2(0), Vector2(100, 0), Vector2(100, 0)), 150.0).apply {
            Assert.assertEquals(150.0, cumulativeLength.last(), 1e-2)
            Assert.assertEquals(150f, calculatedPath.last().x, 1e-2f)
            testPathValidity()
        }
    }

    @Test
    fun `Test bezier path with two equal last anchor points keeps them in the same segment`() {
        val controlPoints = listOf(Vector2(0), Vector2(100, 0), Vector2(100, 100), Vector2(100, 100))
        val expectedPath = PathApproximation.approximateBezier(controlPoints)

        SliderPath(SliderPathType.Bezier, controlPoints, 1000.0).apply {
            // The last point is moved by the extension.
            Assert.assertEquals(expectedPath.dropLast(1), calculatedPath.dropLast(1))
            testPathValidity()
        }
    }

    @Test
    fun `Test bezier path with three equal last anchor points is not extended`() {
        SliderPath(SliderPathType.Bezier, listOf(Vector2(0), Vector2(100, 0), Vector2(100, 0), Vector2(100, 0)), 200.0).apply {
            Assert.assertEquals(100.0, cumulativeLength.last(), 1e-2)
            testPathValidity()
        }
    }

    @Test
    fun `Test catmull path with equal middle anchor points is not split`() {
        SliderPath(SliderPathType.Catmull, listOf(Vector2(0), Vector2(300, 0), Vector2(300, 0), Vector2(600, 0)), 600.0).apply {
            // A spline overshoots the repeated anchor point before moving back towards it.
            Assert.assertTrue(calculatedPath.zipWithNext().any { (a, b) -> b.x < a.x })
            testPathValidity()
        }
    }

    @Test
    fun `Test negative length path`() {
        SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(0)), -1.0).apply {
            Assert.assertEquals(1, calculatedPath.size)
            testPathValidity()
        }
    }

    @Test
    fun `Test positionAt without control points`() {
        SliderPath(SliderPathType.Linear, listOf(), 0.0).apply {
            Assert.assertEquals(Vector2(0), positionAt(0.0))
        }
    }

    @Test
    fun `Test positionAt with control points`() {
        SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(100, 0)), 100.0).apply {
            Assert.assertEquals(0f, positionAt(0.0).x, 1e-2f)
            Assert.assertEquals(10f, positionAt(0.1).x, 1e-2f)
            Assert.assertEquals(20f, positionAt(0.2).x, 1e-2f)
            Assert.assertEquals(25f, positionAt(0.25).x, 1e-2f)
            Assert.assertEquals(50f, positionAt(0.5).x, 1e-2f)
            Assert.assertEquals(75f, positionAt(0.75).x, 1e-2f)
            Assert.assertEquals(100f, positionAt(1.0).x, 1e-2f)
        }
    }

    @Test
    fun `Test positionAt with extremely close control points`() {
        SliderPath(SliderPathType.Linear, listOf(Vector2(0), Vector2(1e-3f, 0f)), 1e-3).apply {
            Assert.assertEquals(0f, positionAt(0.0).x, 1e-2f)
            Assert.assertEquals(0.0005f, positionAt(0.5).x, 1e-2f)
            Assert.assertEquals(0.001f, positionAt(1.0).x, 1e-2f)
        }
    }

    private fun parsePath(line: String): SliderPath {
        val beatmap = Beatmap(GameMode.Standard)
        BeatmapHitObjectsParser.parse(beatmap, line)

        return (beatmap.hitObjects.objects.first() as Slider).path
    }

    private fun SliderPath.testPathValidity() {
        Assert.assertEquals(cumulativeLength.size, calculatedPath.size)
        Assert.assertFalse(distance.isNaN())

        for (i in calculatedPath.indices) {
            val point = calculatedPath[i]
            val length = cumulativeLength[i]

            Assert.assertFalse(point.x.isNaN())
            Assert.assertFalse(point.y.isNaN())
            Assert.assertTrue(point.x.isFinite())
            Assert.assertTrue(point.y.isFinite())

            Assert.assertFalse(length.isNaN())
        }
    }
}