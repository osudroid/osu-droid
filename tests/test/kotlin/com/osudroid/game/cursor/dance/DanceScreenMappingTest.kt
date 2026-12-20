package com.osudroid.game.cursor.dance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanceScreenMappingTest {

    private fun mapping(width: Float) = DanceScreenMapping(width, 720f, 768f, 576f)

    @Test
    fun centreOfThePlayfieldIsTheCentreOfTheScreen() {
        val mapping = mapping(1280f)

        assertEquals(640f, mapping.toScreenX(256f), 0.01f)
        assertEquals(360f, mapping.toScreenY(192f), 0.01f)
    }

    @Test
    fun cornersOfThePlayfield() {
        val mapping = mapping(1280f)

        assertEquals(256f, mapping.toScreenX(0f), 0.01f)
        assertEquals(1024f, mapping.toScreenX(512f), 0.01f)
        assertEquals(72f, mapping.toScreenY(0f), 0.01f)
        assertEquals(648f, mapping.toScreenY(384f), 0.01f)
    }

    @Test
    fun boundsAreTheScreenInOsuPixels() {
        val bounds = mapping(1280f).bounds(12f)

        assertEquals(-256f / 1.5f + 12f, bounds.minX, 0.01f)
        assertEquals(1024f / 1.5f - 12f, bounds.maxX, 0.01f)
        assertEquals(-72f / 1.5f + 12f, bounds.minY, 0.01f)
        assertEquals(648f / 1.5f - 12f, bounds.maxY, 0.01f)
    }

    @Test
    fun axesScaleIndependently() {
        val mapping = DanceScreenMapping(1000f, 800f, 512f, 768f)
        val bounds = mapping.bounds(0f)

        assertEquals(344f, mapping.toScreenX(100f), 0.01f)
        assertEquals(216f, mapping.toScreenY(100f), 0.01f)
        assertEquals(-244f, bounds.minX, 0.01f)
        assertEquals(756f, bounds.maxX, 0.01f)
        assertEquals(-8f, bounds.minY, 0.01f)
        assertEquals(392f, bounds.maxY, 0.01f)
    }

    @Test
    fun boundsAlwaysContainThePlayfield() {
        for (width in floatArrayOf(960f, 1280f, 1600f, 1680f)) {
            val bounds = mapping(width).bounds(DanceTuning.SCREEN_INSET)

            assertTrue("minX at $width", bounds.minX <= 0f)
            assertTrue("maxX at $width", bounds.maxX >= 512f)
            assertTrue("minY at $width", bounds.minY <= 0f)
            assertTrue("maxY at $width", bounds.maxY >= 384f)
        }
    }
}
