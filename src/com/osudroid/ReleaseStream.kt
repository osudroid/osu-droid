package com.osudroid

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.getSystemService
import com.osudroid.resources.R
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

/**
 * A stream of game releases.
 *
 * All streams are published in the same GitHub release, each with its own APK.
 */
enum class ReleaseStream(
    /**
     * The prefix of the names of APKs belonging to this stream. Must match `releaseStream` in `build.gradle`.
     */
    val assetPrefix: String,

    /**
     * The resource ID of the name of this stream.
     */
    @param:StringRes
    val nameResId: Int,

    /**
     * The URL to the changelog of the latest release in this stream.
     */
    val changelogUrl: String,

    /**
     * The application ID that identifies this stream in the update endpoint.
     *
     * This is not necessarily the actual application ID, which is the same in all streams.
     */
    val endpointApplicationId: String
) {
    Standard(
        "osudroid",
        R.string.release_stream_standard,
        "https://osudroid.moe/changelog/latest",
        "ru.nsu.ccfit.zuev.osuplus"
    ),

    GLES(
        "osudroid-gles",
        R.string.release_stream_gles,
        "https://osudroid.moe/changelog/gles/latest",
        "ru.nsu.ccfit.zuev.osuplus.gles"
    );

    // The version must directly follow the prefix, as the prefix of one stream may start with that of another.
    private val assetRegex = Regex("^${Regex.escape(assetPrefix)}-\\d[\\d.]*-release\\.apk$")

    /**
     * Whether an asset of a GitHub release is the APK of this stream.
     */
    fun matchesAsset(assetName: String) = assetRegex.matches(assetName)

    companion object {
        /**
         * The [ReleaseStream] that this build of the game belongs to.
         */
        @JvmStatic
        val current = entries.first { it.assetPrefix == BuildConfig.RELEASE_STREAM }
    }
}

/**
 * Whether the device meets the requirements to run releases of this [ReleaseStream].
 */
fun ReleaseStream.isSupportedByDevice(context: Context) = when (this) {
    ReleaseStream.Standard -> true

    ReleaseStream.GLES -> {
        val configuration = context.getSystemService<ActivityManager>()?.deviceConfigurationInfo

        // Encoded as (major << 16 | minor). OpenGL ES 3.0 is the lowest version that the renderer can use.
        configuration == null || configuration.reqGlEsVersion >= 0x00030000
    }
}
