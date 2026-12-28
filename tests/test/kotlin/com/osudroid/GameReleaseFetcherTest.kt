package com.osudroid

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GameReleaseFetcherTest {
    private val gitHub = Server()
    private val endpoint = Server()
    private val fetcher = GameReleaseFetcher(gitHub.url, "${endpoint.url}?lang=")

    @After
    fun tearDown() {
        gitHub.close()
        endpoint.close()
    }

    @Test
    fun `GitHub is used when it is available`() {
        gitHub.body = GITHUB_RESPONSE

        val release = fetcher.fetchLatest(ReleaseStream.Standard)!!

        Assert.assertEquals(GameVersion(2026, 1227, 0), release.version)
        Assert.assertTrue(endpoint.requests.isEmpty())
    }

    @Test
    fun `Update endpoint is used when GitHub cannot be reached`() {
        gitHub.close()
        endpoint.body = ENDPOINT_RESPONSE

        val release = fetcher.fetchLatest(ReleaseStream.Standard)!!

        Assert.assertEquals("https://example.com/endpoint.apk", release.downloadUrl)
        Assert.assertEquals(1798383552, release.versionCode)
    }

    @Test
    fun `Update endpoint is used when GitHub responds with an error or a block page`() {
        endpoint.body = ENDPOINT_RESPONSE

        gitHub.status = "403 Forbidden"
        gitHub.body = """{"message": "API rate limit exceeded"}"""
        Assert.assertEquals("https://example.com/endpoint.apk", fetcher.fetchLatest(ReleaseStream.Standard)!!.downloadUrl)

        gitHub.status = "200 OK"
        gitHub.body = "<html>This site is blocked</html>"
        Assert.assertEquals("https://example.com/endpoint.apk", fetcher.fetchLatest(ReleaseStream.Standard)!!.downloadUrl)
    }

    @Test
    fun `Update endpoint is asked for the requested stream`() {
        gitHub.close()
        endpoint.body = ENDPOINT_RESPONSE

        fetcher.fetchLatest(ReleaseStream.Standard)
        fetcher.fetchLatest(ReleaseStream.GLES)

        Assert.assertTrue("applicationId=ru.nsu.ccfit.zuev.osuplus&" in endpoint.requests[0])
        Assert.assertTrue("applicationId=ru.nsu.ccfit.zuev.osuplus.gles&" in endpoint.requests[1])
    }

    @Test
    fun `Fetching fails when nothing is available`() {
        gitHub.close()
        endpoint.close()

        Assert.assertThrows(Exception::class.java) { fetcher.fetchLatest(ReleaseStream.Standard) }
    }

    @Test
    fun `Fallback is only provided when it is in another place`() {
        gitHub.body = GITHUB_RESPONSE
        endpoint.body = ENDPOINT_RESPONSE

        val fallback = fetcher.fetchFallback(fetcher.fetchLatest(ReleaseStream.Standard)!!)!!

        Assert.assertEquals("https://example.com/endpoint.apk", fallback.downloadUrl)
        Assert.assertNull(fetcher.fetchFallback(fallback))

        endpoint.close()
        Assert.assertNull(fetcher.fetchFallback(fallback))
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
