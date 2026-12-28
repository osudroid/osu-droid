package com.osudroid

import android.app.ActivityManager
import android.content.*
import android.net.*
import android.util.*
import androidx.core.content.*
import androidx.core.content.pm.PackageInfoCompat
import com.osudroid.resources.R
import com.osudroid.utils.*
import com.reco1l.framework.net.*
import com.reco1l.osu.ui.*
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.helper.*
import ru.nsu.ccfit.zuev.osuplus.BuildConfig
import java.io.*
import java.security.DigestInputStream
import java.security.MessageDigest

/**
 * Updates the game to its latest release, and switches it between [ReleaseStream]s.
 *
 * Releases are always installed over the current installation, which keeps user data. Android only allows this
 * when the APK has the same package name and signature, and a version code that is not lower.
 */
object UpdateManager
{
    private val releaseFetcher = GameReleaseFetcher()

    private val apksDirectory = File(Config.getCachePath(), "updates").apply(File::mkdirs)


    @JvmStatic
    fun onActivityStart() = mainThread {

        val activity = GlobalManager.getInstance().mainActivity

        // -1 indicates the first run of the game.
        val version = Config.getLong("version", -1)

        // Ignoring debug because otherwise every compiled build will show the dialog.
        if (!BuildConfig.DEBUG && version != -1L && version < activity.versionCode) {

            MessageDialog()
                .setTitle(StringTable.get(R.string.update_info_updated))
                .setMessage("Game was updated to a newer version.\nDo you want to see the changelog?")
                .addButton("Yes") {
                    it.dismiss()

                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ReleaseStream.current.changelogUrl))
                    GlobalManager.getInstance().mainActivity.startActivity(intent)
                }
                .addButton("No", clickListener = MessageDialog::dismiss)
                .show()
        }

        Config.setLong("version", activity.versionCode)

        // Published releases cannot be installed over a debug build, as its package name is different.
        if (!BuildConfig.DEBUG) {
            checkNewUpdates(true)
        }
    }

    /**
     * Check for new game updates in the current [ReleaseStream].
     *
     * @param silently If `true`, no prompts will be shown unless there's new updates.
     */
    @JvmStatic
    fun checkNewUpdates(silently: Boolean) {

        if (!silently) {
            ToastLogger.showText(R.string.update_info_checking, false)
        }

        async {
            try {
                val release = releaseFetcher.fetchLatest(ReleaseStream.current)

                if (release == null || !canReplaceInstalled(release)) {
                    if (!silently) {
                        ToastLogger.showText(R.string.update_info_latest, false)
                    }
                    return@async
                }

                val versionSuffix = release.version?.let { " ($it)" }.orEmpty()

                mainThread {
                    MessageDialog()
                        .setTitle("New update available!")
                        .setMessage(StringTable.get(R.string.update_dialog_message) + versionSuffix)
                        .addButton(StringTable.get(R.string.update_dialog_button_update)) {
                            it.dismiss()
                            download(release)
                        }
                        .addButton("Update later") { it.dismiss() }
                        .show()
                }
            } catch (e: Exception) {
                Log.e("UpdateManager", "Failed to check for updates.", e)

                if (!silently) {
                    ToastLogger.showText(R.string.update_info_check_failed, false)
                }
            }
        }
    }

    /**
     * Replaces the game with the latest release of another [ReleaseStream], after asking for confirmation.
     *
     * @param stream The [ReleaseStream] to switch to. Nothing happens if this is the current one.
     */
    @JvmStatic
    fun switchStream(stream: ReleaseStream) {

        if (stream == ReleaseStream.current) {
            return
        }

        val streamName = StringTable.get(stream.nameResId)

        // The game would crash at launch, leaving no way to switch back.
        if (!isSupported(stream)) {
            showError(StringTable.format(R.string.release_stream_unsupported, streamName))
            return
        }

        ToastLogger.showText(R.string.update_info_checking, false)

        async {
            try {
                val release = releaseFetcher.fetchLatest(stream)

                if (release == null) {
                    showError(StringTable.format(R.string.release_stream_no_release, streamName))
                    return@async
                }

                if (!canReplaceInstalled(release)) {
                    showError(StringTable.get(R.string.update_info_older_release))
                    return@async
                }

                mainThread {
                    MessageDialog()
                        .setTitle(StringTable.get(R.string.opt_release_stream_title))
                        .setMessage(StringTable.format(R.string.release_stream_switch_message, streamName))
                        .addButton(StringTable.get(R.string.release_stream_switch_button)) {
                            it.dismiss()
                            download(release)
                        }
                        .addButton(StringTable.get(R.string.release_stream_cancel_button)) { it.dismiss() }
                        .show()
                }
            } catch (e: Exception) {
                Log.e("UpdateManager", "Failed to find the latest release of $stream.", e)
                ToastLogger.showText(R.string.update_info_check_failed, false)
            }
        }
    }


    /**
     * Whether installing a release is both possible and useful, according to its version code.
     */
    private fun canReplaceInstalled(release: GameRelease): Boolean {
        val installedVersionCode = GlobalManager.getInstance().mainActivity.versionCode

        return if (release.stream == ReleaseStream.current) release.versionCode > installedVersionCode
        else release.versionCode >= installedVersionCode
    }

    private fun isSupported(stream: ReleaseStream): Boolean {
        val activityManager = GlobalManager.getInstance().mainActivity.getSystemService<ActivityManager>()
            ?: return true

        return activityManager.deviceConfigurationInfo.reqGlEsVersion >= stream.minimumGlEsVersion
    }


    /**
     * Downloads a release and opens the system's installer. Must be called on the main thread.
     */
    private fun download(release: GameRelease) {

        val progressDialog = ProgressDialog().apply {
            indeterminate = true
            setAllowDismiss(false)
            max = 100
            title = "Downloading update"
            message = StringTable.format(R.string.update_info_downloading, 0)
            show()
        }

        async {
            try {
                // Cleaning up old updates.
                apksDirectory.mkdirs()
                apksDirectory.listFiles()?.forEach { it.delete() }

                val file = try {
                    downloadApk(release, progressDialog)
                } catch (e: Exception) {
                    // GitHub serves downloads from other hosts than its API, so they may be blocked separately.
                    val fallback = releaseFetcher.fetchFallback(release)?.takeIf(::canReplaceInstalled) ?: throw e

                    Log.w("UpdateManager", "Failed to download from GitHub, using the update endpoint instead.", e)
                    downloadApk(fallback, progressDialog)
                }

                install(file)
            } catch (e: Exception) {
                Log.e("UpdateManager", "Failed to download update.", e)
                ToastLogger.showText(R.string.update_info_download_failed, false)
            } finally {
                mainThread { progressDialog.dismiss() }
            }
        }
    }

    /**
     * Downloads and verifies the APK of a release.
     */
    private fun downloadApk(release: GameRelease, progressDialog: ProgressDialog): File {
        val file = File(apksDirectory, "${release.stream.assetPrefix}-${release.versionCode}.apk")

        try {
            FileRequest(file, release.downloadUrl).use {
                it.observer = DownloadObserver(progressDialog)
                it.execute()
            }

            if (release.sha256 != null && calculateSha256(file) != release.sha256) {
                throw IOException("The digest of the downloaded APK does not match that of the release.")
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }

        return file
    }

    /**
     * Opens the system's installer for a downloaded release, provided that it can replace the current installation.
     */
    private fun install(file: File) {

        val activity = GlobalManager.getInstance().mainActivity

        val packageInfo = activity.packageManager.getPackageArchiveInfo(file.path, 0)
            ?: throw IOException("The downloaded file is not a valid APK.")

        val error = when {
            // This would add a second app rather than replace this one.
            packageInfo.packageName != BuildConfig.APPLICATION_ID -> R.string.update_info_different_package

            // Android refuses to install this.
            PackageInfoCompat.getLongVersionCode(packageInfo) < activity.versionCode -> R.string.update_info_older_release

            else -> null
        }

        if (error != null) {
            Log.w(
                "UpdateManager",
                "Cannot install ${packageInfo.packageName} (${PackageInfoCompat.getLongVersionCode(packageInfo)}) over " +
                    "${BuildConfig.APPLICATION_ID} (${activity.versionCode})."
            )

            file.delete()
            showError(StringTable.get(error))
            return
        }

        val uri = FileProvider.getUriForFile(activity, "${BuildConfig.APPLICATION_ID}.fileProvider", file)

        val intent = Intent(Intent.ACTION_VIEW)
        intent.setDataAndType(uri, "application/vnd.android.package-archive")
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        activity.startActivity(intent)
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")

        DigestInputStream(file.inputStream(), digest).use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (stream.read(buffer) != -1) Unit
        }

        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun showError(message: String) = mainThread {
        MessageDialog()
            .setTitle(StringTable.get(R.string.opt_category_updates))
            .setMessage(message)
            .addButton("OK", clickListener = MessageDialog::dismiss)
            .show()
    }


    private class DownloadObserver(private val progressDialog: ProgressDialog) : IFileRequestObserver {

        private var lastProgress = -1

        override fun onDownloadUpdate(request: FileRequest) {
            val progress = request.progress.toInt()

            // This is called for every chunk, so only update the dialog when there is something to show.
            if (progress == lastProgress) {
                return
            }
            lastProgress = progress

            mainThread {
                progressDialog.indeterminate = false
                progressDialog.progress = progress
                progressDialog.setMessage(StringTable.format(R.string.update_info_downloading, progress))
            }
        }

        // Let the caller of FileRequest.execute() handle it.
        override fun onDownloadFail(request: FileRequest, exception: Exception) = throw exception
    }
}
