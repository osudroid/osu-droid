package ru.nsu.ccfit.zuev.osu.game

import com.edlplan.andengine.TriangleBuilder
import com.edlplan.framework.math.line.LinePath
import com.edlplan.osu.support.slider.DrawLinePath
import com.osudroid.beatmaps.hitobjects.SliderPathType
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameHelperTest {
    @Test
    fun `Test render path does not contain equal last points`() {
        val renderPath = createRenderPath(SliderPathType.Linear, 0f, 1000f, 1000f)

        Assert.assertEquals(2, renderPath.size())
        assertVerticesAreValid(renderPath)
    }

    @Test
    fun `Test render path of Catmull path only removes equal points`() {
        // Points that are close to each other are intentionally kept when the path is calculated.
        val points = FloatArray(150) { (it / 2).toFloat() }
        val renderPath = createRenderPath(SliderPathType.Catmull, *points)

        Assert.assertEquals(75, renderPath.size())
        assertVerticesAreValid(renderPath)
    }

    @Test
    fun `Test render path with a single distinct point`() {
        val renderPath = createRenderPath(SliderPathType.Linear, 50f, 50f)

        Assert.assertEquals(1, renderPath.size())
        assertVerticesAreValid(renderPath)
    }

    private fun createRenderPath(pathType: SliderPathType, vararg points: Float): LinePath {
        val path = GameHelper.SliderPath(pathType, points.size)
        points.forEachIndexed { i, point -> path.set(i, point, point, point - points[0]) }

        return GameHelper.convertSliderPath(path, null)
    }

    private fun assertVerticesAreValid(renderPath: LinePath) {
        val builder = DrawLinePath().reset(renderPath, 30f).computeTriangles(TriangleBuilder())

        Assert.assertTrue(builder.length > 0)
        Assert.assertTrue((0 until builder.length).all { builder.ary[it].isFinite() })
    }
}
