package com.osudroid

import org.json.JSONArray

/**
 * The version of a game release, in the format of `year.monthday.revision` (e.g. `2026.1227.0`).
 */
data class GameVersion(val year: Int, val monthDay: Int, val revision: Int) : Comparable<GameVersion> {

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
    val version: GameVersion,

    /**
     * The URL to download the APK from.
     */
    val downloadUrl: String,

    /**
     * The SHA-256 digest of the APK in lowercase hexadecimal, or `null` if GitHub did not provide one.
     */
    val sha256: String?
) {
    companion object {
        /**
         * Finds the latest release of a [ReleaseStream].
         *
         * Drafts, pre-releases, and releases without an APK for the [stream] are ignored.
         *
         * @param releases The response of GitHub's "list releases" endpoint.
         * @param stream The [ReleaseStream] to look for.
         * @return The latest [GameRelease], or `null` if there is none.
         */
        @JvmStatic
        fun findLatest(releases: JSONArray, stream: ReleaseStream): GameRelease? =
            (0 until releases.length())
                .map(releases::getJSONObject)
                .filterNot { it.optBoolean("draft") || it.optBoolean("prerelease") }
                .mapNotNull { release ->
                    val version = GameVersion.parse(release.getString("tag_name")) ?: return@mapNotNull null
                    val assets = release.getJSONArray("assets")

                    val asset = (0 until assets.length())
                        .map(assets::getJSONObject)
                        .firstOrNull { stream.matchesAsset(it.getString("name")) }
                        ?: return@mapNotNull null

                    GameRelease(
                        stream,
                        version,
                        asset.getString("browser_download_url"),
                        asset.optString("digest")
                            .takeIf { it.startsWith("sha256:") }
                            ?.removePrefix("sha256:")
                            ?.lowercase()
                    )
                }
                .maxByOrNull { it.version }
    }
}
