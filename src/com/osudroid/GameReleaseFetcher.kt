package com.osudroid

import android.util.Log
import com.reco1l.framework.net.JsonArrayRequest
import com.reco1l.framework.net.JsonObjectRequest
import com.reco1l.framework.net.WebRequest
import java.util.concurrent.TimeUnit
import ru.nsu.ccfit.zuev.osu.online.OnlineManager
import ru.nsu.ccfit.zuev.osuplus.BuildConfig

/**
 * Fetches [GameRelease]s from GitHub, or from the update endpoint where GitHub is not available.
 */
class GameReleaseFetcher(
    private val gitHubUrl: String = "https://api.github.com/repos/osudroid/osu-droid/releases",
    private val endpointUrl: String = OnlineManager.updateEndpoint
) {
    // Blocked connections may hang rather than fail, so limit the time until the update endpoint is used.
    private val gitHubClient = WebRequest.globalClient.newBuilder()
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Fetches the latest release of a [ReleaseStream].
     *
     * @return The latest [GameRelease], or `null` if there is none.
     * @throws Exception If neither GitHub nor the update endpoint are available.
     */
    fun fetchLatest(stream: ReleaseStream): GameRelease? =
        try {
            fetchFromGitHub(stream)
        } catch (e: Exception) {
            Log.w("GameReleaseFetcher", "GitHub is not available, using the update endpoint instead.", e)

            try {
                fetchFromEndpoint(stream)
            } catch (endpointException: Exception) {
                endpointException.addSuppressed(e)
                throw endpointException
            }
        }

    /**
     * Fetches a release from the update endpoint to use in place of one that could not be downloaded.
     *
     * @return The [GameRelease], or `null` if there is no other place to download it from.
     */
    fun fetchFallback(release: GameRelease): GameRelease? =
        try {
            fetchFromEndpoint(release.stream).takeIf { it.downloadUrl != release.downloadUrl }
        } catch (e: Exception) {
            Log.w("GameReleaseFetcher", "The update endpoint is not available.", e)
            null
        }

    private fun fetchFromGitHub(stream: ReleaseStream) =
        JsonArrayRequest(gitHubUrl).use { request ->
            request.client = gitHubClient
            request.buildRequest { header("Accept", "application/vnd.github+json") }
            request.execute()

            GameRelease.findLatest(request.json, stream)
        }

    private fun fetchFromEndpoint(stream: ReleaseStream) =
        JsonObjectRequest(endpointUrl).use { request ->
            request.buildUrl {
                addQueryParameter("applicationId", stream.endpointApplicationId)
                addQueryParameter("buildType", BuildConfig.BUILD_TYPE)
            }
            request.execute()

            GameRelease.fromEndpoint(request.json, stream)
        }
}
