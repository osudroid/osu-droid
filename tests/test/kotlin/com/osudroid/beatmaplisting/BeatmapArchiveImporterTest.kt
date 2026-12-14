package com.osudroid.beatmaplisting

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class BeatmapArchiveImporterTest {
    @Test
    fun `Test folder name drops the no video suffix`() {
        assertEquals("1 Artist - Title", folderNameOf("1 Artist - Title [no video].osz"))
        assertEquals("1 Artist - Title", folderNameOf("1 Artist - Title [No Video].osz"))
    }

    @Test
    fun `Test folder name keeps names without a trailing no video suffix`() {
        assertEquals("1 Artist - Title", folderNameOf("1 Artist - Title.osz"))
        assertEquals("1 [no video] - Title", folderNameOf("1 [no video] - Title.osz"))
    }

    private fun folderNameOf(archiveName: String) = BeatmapArchiveImporter.getFolderName(File(archiveName))
}
