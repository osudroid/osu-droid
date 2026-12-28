package com.osudroid

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

@RunWith(RobolectricTestRunner::class)
class GameReleaseTest {
    @Test
    fun `Versions are parsed from version names and release tags`() {
        Assert.assertEquals(GameVersion(2026, 1227, 0), GameVersion.parse("2026.1227.0"))
        Assert.assertEquals(GameVersion(2026, 910, 1), GameVersion.parse("2026.910.1"))
        Assert.assertEquals(GameVersion(2025, 1225, 0), GameVersion.parse("2025.1225.0-release"))
        Assert.assertNull(GameVersion.parse("1.8.3"))
        Assert.assertNull(GameVersion.parse("nightly"))
    }

    @Test
    fun `Versions are ordered by year, date, and revision`() {
        val versions = listOf("2025.1225.0", "2026.207.0", "2026.910.0", "2026.1130.0", "2026.1130.1", "2026.1227.0")
            .map { GameVersion.parse(it)!! }

        Assert.assertEquals(versions, versions.shuffled().sorted())
    }

    @Test
    fun `Version codes match those of builds`() {
        Assert.assertEquals(1798416000L, GameVersion(2026, 1228, 0).versionCode)
        Assert.assertEquals(1798416002L, GameVersion(2026, 1228, 2).versionCode)
        Assert.assertEquals(
            BuildConfig.VERSION_CODE.toLong(),
            GameVersion.parse(BuildConfig.VERSION_NAME)!!.versionCode
        )
    }

    @Test
    fun `Update endpoint responses are parsed`() {
        val response = JSONObject("""{"version_code": "1798383552", "link": "https://example.com/a.apk", "changelog": ""}""")

        Assert.assertEquals(
            GameRelease(ReleaseStream.GLES, 1798383552, null, "https://example.com/a.apk", null),
            GameRelease.fromEndpoint(response, ReleaseStream.GLES)
        )
    }

    @Test
    fun `Assets only match the stream they belong to`() {
        val standard = "osudroid-2026.1227.0-release.apk"
        val gles = "osudroid-gles-2026.1227.0-release.apk"

        Assert.assertTrue(ReleaseStream.Standard.matchesAsset(standard))
        Assert.assertFalse(ReleaseStream.Standard.matchesAsset(gles))
        Assert.assertTrue(ReleaseStream.GLES.matchesAsset(gles))
        Assert.assertFalse(ReleaseStream.GLES.matchesAsset(standard))
        Assert.assertFalse(ReleaseStream.Standard.matchesAsset("osudroid-2026.1227.0-debug.apk"))
    }

    @Test
    fun `Latest release is chosen by version regardless of order`() {
        val releases = releases(
            release("2025.1225.0-release", asset("osudroid-2025.1225.0-release.apk")),
            release("2026.1227.0", asset("osudroid-gles-2026.1227.0-release.apk"), asset("osudroid-2026.1227.0-release.apk")),
            release("2026.910.0", asset("osudroid-2026.910.0-release.apk"))
        )

        val latest = GameRelease.findLatest(releases, ReleaseStream.Standard)!!

        Assert.assertEquals(GameVersion(2026, 1227, 0), latest.version)
        Assert.assertEquals("https://example.com/osudroid-2026.1227.0-release.apk", latest.downloadUrl)
        Assert.assertEquals("abcdef", latest.sha256)
    }

    @Test
    fun `Releases that cannot be used are ignored`() {
        val releases = releases(
            release("2026.1229.0", asset("osudroid-gles-2026.1229.0-release.apk"), flags = """"draft": true,"""),
            release("2026.1228.0", asset("osudroid-gles-2026.1228.0-release.apk"), flags = """"prerelease": true,"""),
            release("2026.1227.0", asset("osudroid-2026.1227.0-release.apk")),
            release("nightly", asset("osudroid-gles-2026.1226.0-release.apk")),
            release("2026.606.0", asset("osudroid-gles-2026.606.0-release.apk", digest = "null"))
        )

        val latest = GameRelease.findLatest(releases, ReleaseStream.GLES)!!

        Assert.assertEquals(GameVersion(2026, 606, 0), latest.version)
        Assert.assertNull(latest.sha256)
    }

    @Test
    fun `No release is found when the stream has none`() {
        val releases = releases(release("2026.330.0", asset("osudroid-2026.330.0-release.apk")))

        Assert.assertNull(GameRelease.findLatest(releases, ReleaseStream.GLES))
        Assert.assertNull(GameRelease.findLatest(JSONArray(), ReleaseStream.Standard))
    }

    private fun releases(vararg releases: String) = JSONArray(releases.joinToString(",", "[", "]"))

    private fun release(tag: String, vararg assets: String, flags: String = "") =
        """{"tag_name": "$tag", $flags "assets": [${assets.joinToString(",")}]}"""

    private fun asset(name: String, digest: String = "\"sha256:ABCDEF\"") =
        """{"name": "$name", "browser_download_url": "https://example.com/$name", "digest": $digest}"""
}
