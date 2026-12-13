package ru.nsu.ccfit.zuev.osu.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class FileUtilsTest {
    @Test
    fun `Test beatmap set folder name drops the no video suffix`() {
        assertEquals("1 Artist - Title", FileUtils.getBeatmapsetFolderName("1 Artist - Title [no video]"))
        assertEquals("1 Artist - Title", FileUtils.getBeatmapsetFolderName("1 Artist - Title [No Video]"))
    }

    @Test
    fun `Test beatmap set folder name keeps names without a trailing no video suffix`() {
        assertEquals("1 Artist - Title", FileUtils.getBeatmapsetFolderName("1 Artist - Title"))
        assertEquals("1 [no video] - Title", FileUtils.getBeatmapsetFolderName("1 [no video] - Title"))
    }
}
