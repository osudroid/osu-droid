package com.osudroid

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameReleaseFetcherTest {
    private val endpoint = Server()
    private val gitHub = Server()
    private val fetcher = GameReleaseFetcher("${endpoint.url}?lang=", gitHub.url)

    @After
    fun tearDown() {
        endpoint.close()
        gitHub.close()
    }

    @Test
    fun `Server is used when it is available`() {
        endpoint.body = ENDPOINT_RESPONSE
        gitHub.body = GITHUB_RESPONSE

        val release = fetcher.fetchLatest(ReleaseStream.Standard)!!

        Assert.assertEquals("https://example.com/endpoint.apk", release.downloadUrl)
        Assert.assertTrue(gitHub.requests.isEmpty())
    }

    @Test
    fun `GitHub is used when the server cannot be reached`() {
        endpoint.close()
        gitHub.body = GITHUB_RESPONSE

        val release = fetcher.fetchLatest(ReleaseStream.Standard)!!

        Assert.assertEquals("https://example.com/github.apk", release.downloadUrl)
        Assert.assertEquals(GameVersion(2026, 1227, 0), release.version)
    }

    @Test
    fun `GitHub is used when the server responds with an error or a block page`() {
        gitHub.body = GITHUB_RESPONSE

        endpoint.status = "500 Internal Server Error"
        endpoint.body = "{}"
        Assert.assertEquals("https://example.com/github.apk", fetcher.fetchLatest(ReleaseStream.Standard)!!.downloadUrl)

        endpoint.status = "200 OK"
        endpoint.body = "<html>This site is blocked</html>"
        Assert.assertEquals("https://example.com/github.apk", fetcher.fetchLatest(ReleaseStream.Standard)!!.downloadUrl)
    }

    @Test
    fun `Server is asked for the requested stream`() {
        endpoint.body = ENDPOINT_RESPONSE

        fetcher.fetchLatest(ReleaseStream.Standard)
        fetcher.fetchLatest(ReleaseStream.GLES)

        Assert.assertTrue("applicationId=ru.nsu.ccfit.zuev.osuplus&" in endpoint.requests[0])
        Assert.assertTrue("applicationId=ru.nsu.ccfit.zuev.osuplus.gles&" in endpoint.requests[1])
    }

    @Test
    fun `Fetching fails when nothing is available`() {
        endpoint.close()
        gitHub.close()

        Assert.assertThrows(Exception::class.java) { fetcher.fetchLatest(ReleaseStream.Standard) }
    }

    @Test
    fun `Fallback is only provided when it is in another place`() {
        endpoint.body = ENDPOINT_RESPONSE
        gitHub.body = GITHUB_RESPONSE

        val release = fetcher.fetchLatest(ReleaseStream.Standard)!!
        val fallback = fetcher.fetchFallback(release)!!

        Assert.assertEquals("https://example.com/github.apk", fallback.downloadUrl)
        Assert.assertNull(fetcher.fetchFallback(fallback))

        gitHub.close()
        Assert.assertNull(fetcher.fetchFallback(release))
    }

    @Test
    fun `Update endpoint responses are parsed`() {
        val response = JSONObject("""{"version_code": "1798383552", "link": "https://example.com/a.apk", "changelog": ""}""")

        Assert.assertEquals(
            GameRelease(ReleaseStream.GLES, 1798383552, null, "https://example.com/a.apk", null),
            GameReleaseFetcher.parseEndpointResponse(response, ReleaseStream.GLES)
        )
    }

    @Test
    fun `GitHub responses are parsed`() {
        val asset = """{
            "name": "osudroid-2026.1227.0-release.apk",
            "browser_download_url": "https://example.com/a.apk",
            "digest": "sha256:ABCDEF"
        }"""

        val releases = GameReleaseFetcher.parseGitHubResponse(
            JSONArray("""[{"tag_name": "2026.1227.0", "assets": [$asset]}]"""),
            ReleaseStream.Standard
        )

        val version = GameVersion(2026, 1227, 0)

        Assert.assertEquals(
            listOf(GameRelease(ReleaseStream.Standard, version.versionCode, version, "https://example.com/a.apk", "abcdef")),
            releases
        )
    }

    @Test
    fun `GitHub releases that cannot be used are ignored`() {
        fun release(tag: String, assetPrefix: String, flags: String = "") =
            """{"tag_name": "$tag", $flags "assets": [
                {"name": "$assetPrefix-2026.1227.0-release.apk", "browser_download_url": "", "digest": null}
            ]}"""

        val response = listOf(
            release("2026.1229.0", "osudroid-gles", """"draft": true,"""),
            release("2026.1228.0", "osudroid-gles", """"prerelease": true,"""),
            release("2026.1227.0", "osudroid"),
            release("nightly", "osudroid-gles"),
            release("2026.606.0", "osudroid-gles")
        ).joinToString(",", "[", "]")

        val release = GameReleaseFetcher.parseGitHubResponse(JSONArray(response), ReleaseStream.GLES).single()

        Assert.assertEquals(GameVersion(2026, 606, 0), release.version)
        Assert.assertNull(release.sha256)
    }

    /**
     * A minimal HTTP server that always gives the same response.
     */
    private class Server : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

        val url = "http://127.0.0.1:${socket.localPort}/"
        val requests = CopyOnWriteArrayList<String>()

        @Volatile
        var status = "200 OK"

        @Volatile
        var body = ""

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    runCatching {
                        socket.accept().use { client ->
                            val reader = client.getInputStream().bufferedReader()

                            requests += reader.readLine()

                            // Skip the headers.
                            do {
                                val line = reader.readLine()
                            } while (!line.isNullOrEmpty())

                            val bytes = body.toByteArray()
                            client.getOutputStream().run {
                                write("HTTP/1.1 $status\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                write(bytes)
                                flush()
                            }
                        }
                    }
                }
            }
        }

        override fun close() = socket.close()
    }

    private companion object {
        const val GITHUB_RESPONSE = """[{"tag_name": "2026.1227.0", "assets": [{
            "name": "osudroid-2026.1227.0-release.apk", "browser_download_url": "https://example.com/github.apk"
        }]}]
"""
        const val ENDPOINT_RESPONSE = """{"version_code": 1798383552, "link": "https://example.com/endpoint.apk"}"""
    }
}
