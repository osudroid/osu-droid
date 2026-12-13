package com.osudroid.beatmaplisting

import java.io.File
import ru.nsu.ccfit.zuev.osu.helper.FileUtils

/**
 * Imports beatmap set archives.
 */
object BeatmapArchiveImporter {

    private val noVideoSuffix = Regex(" \\[no video]$", RegexOption.IGNORE_CASE)

    /**
     * Returns the name of the folder [archive] belongs in. A trailing " [no video]" suffix (case-insensitive) is
     * stripped so that a no-video download and its video counterpart land in the same folder.
     */
    @JvmStatic
    fun getFolderName(archive: File) = archive.nameWithoutExtension.replace(noVideoSuffix, "")

    /**
     * Extracts [archive] into the folder of [targetPath] named by [getFolderName].
     *
     * @return Whether the extraction succeeded.
     */
    @JvmStatic
    fun extract(archive: File, targetPath: String) =
        FileUtils.extractZip(archive, targetPath, getFolderName(archive))
}
