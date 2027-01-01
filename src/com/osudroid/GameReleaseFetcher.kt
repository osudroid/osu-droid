package com.osudroid

import android.util.Log
import com.reco1l.framework.net.JsonArrayRequest
import com.reco1l.framework.net.JsonObjectRequest
import com.reco1l.framework.net.WebRequest
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import ru.nsu.ccfit.zuev.osu.online.OnlineManager
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

/**
 * Fetches [GameRelease]s from the server, or from GitHub when the server is not available.
 */
class GameReleaseFetcher(
    private val endpointUrl: String = OnlineManager.updateEndpoint,
    private val gitHubUrl: String = "https://api.github.com/repos/osudroid/osu-droid/releases"
) {
    // Blocked connections may hang rather than fail, so limit the time until the next source is used.
    private val client = WebRequest.globalClient.newBuilder()
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Fetches the latest release of a [ReleaseStream].
     *
     * @return The latest [GameRelease], or `null` if there is none.
     * @throws Exception If neither the server nor GitHub are available.
     */
    fun fetchLatest(stream: ReleaseStream): GameRelease? =
        try {
            fetchFromServer(stream)
        } catch (e: Exception) {
            Log.w("GameReleaseFetcher", "The server is not available, using GitHub instead.", e)

            try {
                fetchFromGitHub(stream)
            } catch (gitHubException: Exception) {
                gitHubException.addSuppressed(e)
                throw gitHubException
            }
        }

    /**
     * Fetches a release from GitHub to use in place of one that could not be downloaded.
     *
     * @return The [GameRelease], or `null` if there is no other place to download it from.
     */
    fun fetchFallback(release: GameRelease): GameRelease? =
        try {
            fetchFromGitHub(release.stream)?.takeIf { it.downloadUrl != release.downloadUrl }
        } catch (e: Exception) {
            Log.w("GameReleaseFetcher", "GitHub is not available.", e)
            null
        }

    private fun fetchFromServer(stream: ReleaseStream) =
        JsonObjectRequest(endpointUrl).use { request ->
            request.client = client
            request.buildUrl {
                addQueryParameter("applicationId", stream.endpointApplicationId)
                addQueryParameter("buildType", BuildConfig.BUILD_TYPE)
            }
            request.execute()

            parseEndpointResponse(request.json, stream)
        }

    private fun fetchFromGitHub(stream: ReleaseStream) =
        JsonArrayRequest(gitHubUrl).use { request ->
            request.client = client
            request.buildRequest { header("Accept", "application/vnd.github+json") }
            request.execute()

            parseGitHubResponse(request.json, stream).findLatest()
        }

    companion object {
        /**
         * Parses the response of the server's update endpoint.
         *
         * @param response The response of the update endpoint.
         * @param stream The [ReleaseStream] that was requested.
         */
        fun parseEndpointResponse(response: JSONObject, stream: ReleaseStream) =
            GameRelease(stream, response.getLong("version_code"), null, response.getString("link"), null)

        /**
         * Parses the response of GitHub's "list releases" endpoint.
         *
         * Drafts, pre-releases, and releases without an APK for the [stream] are ignored.
         *
         * @param response The response of GitHub.
         * @param stream The [ReleaseStream] to get the releases of.
         */
        fun parseGitHubResponse(response: JSONArray, stream: ReleaseStream): List<GameRelease> =
            (0 until response.length())
                .map(response::getJSONObject)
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
                        version.versionCode,
                        version,
                        asset.getString("browser_download_url"),
                        asset.optString("digest")
                            .takeIf { it.startsWith("sha256:") }
                            ?.removePrefix("sha256:")
                            ?.lowercase()
                    )
                }
    }
}
