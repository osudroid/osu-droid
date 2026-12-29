package com.osudroid

import java.util.GregorianCalendar
import java.util.TimeZone

/**
 * The version of a game release, in the format of `year.monthday.revision` (e.g. `2026.1227.0`).
 */
data class GameVersion(val year: Int, val monthDay: Int, val revision: Int) : Comparable<GameVersion> {

    /**
     * The version code of the APKs of this version. Must match `getReleaseVersionCode` in `build.gradle`.
     */
    val versionCode: Long by lazy {
        val date = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthDay / 100 - 1, monthDay % 100)
        }

        date.timeInMillis / 1000 + revision
    }

    override fun compareTo(other: GameVersion) =
        compareValuesBy(this, other, GameVersion::year, GameVersion::monthDay, GameVersion::revision)

    override fun toString() = "$year.$monthDay.$revision"

    companion object {
        // Some release tags have a suffix, such as "2025.1225.0-release".
        private val regex = Regex("^(\\d{4})\\.(\\d{3,4})\\.(\\d{1,4})(?:-.*)?$")

        /**
         * Parses a version name or release tag.
         *
         * @return The parsed [GameVersion], or `null` if [text] is not in a known format.
         */
        @JvmStatic
        fun parse(text: String): GameVersion? {
            val (year, monthDay, revision) = regex.matchEntire(text)?.destructured ?: return null

            return GameVersion(year.toInt(), monthDay.toInt(), revision.toInt())
        }
    }
}

/**
 * A release of the game in a [ReleaseStream].
 */
data class GameRelease(
    val stream: ReleaseStream,

    /**
     * The version code, used to compare this release against the installed one.
     */
    val versionCode: Long,

    /**
     * The version of this release, or `null` if it is not known.
     */
    val version: GameVersion?,

    /**
     * The URL to download the APK from.
     */
    val downloadUrl: String,

    /**
     * The SHA-256 digest of the APK in lowercase hexadecimal, or `null` if it is not known.
     */
    val sha256: String?
)

/**
 * Finds the release with the highest version code.
 *
 * @return The latest [GameRelease], or `null` if there is none.
 */
fun Iterable<GameRelease>.findLatest() = maxByOrNull { it.versionCode }
