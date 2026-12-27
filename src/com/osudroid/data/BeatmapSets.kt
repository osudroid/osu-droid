package com.osudroid.data

import androidx.room.ColumnInfo
import androidx.room.Relation
import ru.nsu.ccfit.zuev.osu.Config

/**
 * Defines a beatmap set, they're virtually created by the database using DISTINCT operation. This means it doesn't have
 * a table.
 *
 * A beatmap set is identified only by its [directory], as its beatmaps may have differing [BeatmapInfo.setId]s.
 */
data class BeatmapSetInfo(

    /**
     * The directory name.
     */
    @ColumnInfo(name = "setDirectory")
    val directory: String,

    /**
     * The list of beatmaps.
     */
    @Relation(parentColumn = "setDirectory", entityColumn = "setDirectory")
    val beatmaps: List<BeatmapInfo>

) {

    /**
     * The beatmap set size.
     */
    val count
        get() = beatmaps.size

    /**
     * The absolute path.
     */
    val path
        get() = "${Config.getBeatmapPath()}${directory}"


    /**
     * Get a beatmap from its index.
     */
    @JvmName("getBeatmap")
    operator fun get(index: Int): BeatmapInfo {
        return beatmaps[index]
    }

}