package com.osudroid

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import com.osudroid.resources.R
import com.osudroid.utils.mainThread
import com.reco1l.osu.ui.HorizontalMessageDialog
import com.reco1l.osu.ui.MessageDialog
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.helper.StringTable

/**
 * Advises players who still have the GLES version with its old application ID to move to this one.
 *
 * Android treats that version as a separate app, so it is not replaced by this one and keeps its own options.
 */
object OldPackageAdvice {
    /**
     * The application ID of GLES releases before they shared the one of the standard release stream.
     */
    const val OLD_APPLICATION_ID = "ru.nsu.ccfit.zuev.osuplus.gles"

    private const val DISMISSED_KEY = "oldPackageAdviceDismissed"

    /**
     * Whether the version with the old application ID is installed.
     */
    @JvmStatic
    fun isOldVersionInstalled(context: Context) =
        try {
            context.packageManager.getPackageInfo(OLD_APPLICATION_ID, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    /**
     * Shows the advice if the old version is installed, unless the player chose not to see it again.
     *
     * Must be called after the main scene has finished loading.
     */
    @JvmStatic
    fun showIfNeeded() {
        val activity = GlobalManager.getInstance().mainActivity

        if (Config.getBoolean(DISMISSED_KEY, false) || !isOldVersionInstalled(activity)) {
            return
        }

        mainThread {
            HorizontalMessageDialog()
                .setTitle(StringTable.get(R.string.old_package_title))
                .setMessage(StringTable.get(R.string.old_package_message))
                .addButton(StringTable.get(R.string.old_package_button_open)) {
                    it.dismiss()
                    activity.packageManager.getLaunchIntentForPackage(OLD_APPLICATION_ID)?.let(::startActivity)
                }
                .addButton(StringTable.get(R.string.old_package_button_uninstall)) {
                    it.dismiss()
                    // This only opens the system's confirmation dialog.
                    startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$OLD_APPLICATION_ID")))
                }
                .addButton(StringTable.get(R.string.old_package_button_later), clickListener = MessageDialog::dismiss)
                .addButton(StringTable.get(R.string.old_package_button_dismiss)) {
                    it.dismiss()
                    Config.setBoolean(DISMISSED_KEY, true)
                }
                .show()
        }
    }

    private fun startActivity(intent: Intent) {
        try {
            GlobalManager.getInstance().mainActivity.startActivity(intent)
        } catch (e: Exception) {
            Log.e("OldPackageAdvice", "Failed to start $intent.", e)
        }
    }
}
