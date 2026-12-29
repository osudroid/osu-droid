package com.osudroid

import android.app.ActivityManager
import android.content.pm.ConfigurationInfo
import androidx.core.content.getSystemService
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class ReleaseStreamTest {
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
    fun `GLES stream requires OpenGL ES 3`() {
        val context = RuntimeEnvironment.getApplication()

        fun setGlEsVersion(version: Int) =
            Shadows.shadowOf(context.getSystemService<ActivityManager>()!!)
                .setDeviceConfigurationInfo(ConfigurationInfo().apply { reqGlEsVersion = version })

        setGlEsVersion(0x00020000)
        Assert.assertTrue(ReleaseStream.Standard.isSupportedByDevice(context))
        Assert.assertFalse(ReleaseStream.GLES.isSupportedByDevice(context))

        setGlEsVersion(0x00030000)
        Assert.assertTrue(ReleaseStream.GLES.isSupportedByDevice(context))
    }
}
