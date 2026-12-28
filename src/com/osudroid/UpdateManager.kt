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
 * Updates the game from its GitHub releases, and switches it between [ReleaseStream]s.
 *
 * Releases are always installed over the current installation, which keeps user data. Android only allows this
 * when the APK has the same package name and signature, and a version code that is not lower.
 */
object UpdateManager
{
    private const val RELEASES_ENDPOINT = "https://api.github.com/repos/osudroid/osu-droid/releases"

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
                val release = fetchLatestRelease(ReleaseStream.current)

                if (release == null || release.version <= currentVersion) {
                    if (!silently) {
                        ToastLogger.showText(R.string.update_info_latest, false)
                    }
                    return@async
                }

                mainThread {
                    MessageDialog()
                        .setTitle("New update available!")
                        .setMessage("${StringTable.get(R.string.update_dialog_message)} (${release.version})")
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
                val release = fetchLatestRelease(stream)

                if (release == null) {
                    showError(StringTable.format(R.string.release_stream_no_release, streamName))
                    return@async
                }

                if (release.version < currentVersion) {
                    showError(StringTable.get(R.string.update_info_older_release))
                    return@async
                }

                mainThread {
                    MessageDialog()
                        .setTitle(StringTable.get(R.string.opt_release_stream_title))
                        .setMessage(
                            StringTable.format(
                                R.string.release_stream_switch_message, streamName, release.version.toString()
                            )
                        )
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


    private val currentVersion
        get() = checkNotNull(GameVersion.parse(BuildConfig.VERSION_NAME)) {
            "Unknown version format: ${BuildConfig.VERSION_NAME}"
        }

    private fun fetchLatestRelease(stream: ReleaseStream): GameRelease? =
        JsonArrayRequest(RELEASES_ENDPOINT).use { request ->
            request.buildRequest { header("Accept", "application/vnd.github+json") }
            request.execute()

            GameRelease.findLatest(request.json, stream)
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
            // Cleaning up old updates.
            apksDirectory.mkdirs()
            apksDirectory.listFiles()?.forEach { it.delete() }

            val file = File(apksDirectory, "${release.stream.assetPrefix}-${release.version}.apk")

            FileRequest(file, release.downloadUrl).use {
                it.observer = DownloadObserver(release, progressDialog)
                it.execute()
            }
        }
    }

    /**
     * Opens the system's installer for a downloaded release, provided that it can replace the current installation.
     */
    private fun install(release: GameRelease, file: File) {

        val activity = GlobalManager.getInstance().mainActivity

        if (release.sha256 != null && calculateSha256(file) != release.sha256) {
            throw IOException("The digest of the downloaded APK does not match that of the release.")
        }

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


    private class DownloadObserver(
        private val release: GameRelease,
        private val progressDialog: ProgressDialog
    ) : IFileRequestObserver {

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

        override fun onDownloadEnd(request: FileRequest) {
            // Exceptions thrown here are passed to onDownloadFail.
            install(release, request.file)
            mainThread { progressDialog.dismiss() }
        }

        override fun onDownloadFail(request: FileRequest, exception: Exception) {
            Log.e("UpdateManager", "Failed to download update.", exception)
            ToastLogger.showText(R.string.update_info_download_failed, false)

            mainThread { progressDialog.dismiss() }
            request.file.delete()
        }

        override fun onDownloadCancel(request: FileRequest) {
            ToastLogger.showText(R.string.update_info_download_canceled, false)

            mainThread { progressDialog.dismiss() }
            request.file.delete()
        }
    }
}
