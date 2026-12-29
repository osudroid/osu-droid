package com.osudroid

import org.junit.Assert
import org.junit.Test
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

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
        Assert.assertEquals(versions, versions.shuffled().sortedBy { it.versionCode })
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
    fun `Latest release is the one with the highest version code`() {
        val releases = listOf(2L, 3L, 1L).map { GameRelease(ReleaseStream.Standard, it, null, "", null) }

        Assert.assertEquals(3L, releases.findLatest()!!.versionCode)
        Assert.assertNull(emptyList<GameRelease>().findLatest())
    }
}
