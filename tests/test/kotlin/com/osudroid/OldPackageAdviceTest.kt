package com.osudroid

import android.content.pm.PackageInfo
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

@RunWith(RobolectricTestRunner::class)
class OldPackageAdviceTest {
    @Test
    fun `Old version is only detected when it is installed`() {
        val context = RuntimeEnvironment.getApplication()
        Assert.assertFalse(OldPackageAdvice.isOldVersionInstalled(context))

        Shadows.shadowOf(context.packageManager)
            .installPackage(PackageInfo().apply { packageName = OldPackageAdvice.OLD_APPLICATION_ID })

        Assert.assertTrue(OldPackageAdvice.isOldVersionInstalled(context))
    }

    @Test
    fun `This version is not mistaken for the old one`() {
        Assert.assertNotEquals(OldPackageAdvice.OLD_APPLICATION_ID, BuildConfig.APPLICATION_ID.removeSuffix(".debug"))
    }
}
