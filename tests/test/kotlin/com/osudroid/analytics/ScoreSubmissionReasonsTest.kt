package com.osudroid.analytics

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nsu.ccfit.zuev.osu.online.PostBuilder

@RunWith(RobolectricTestRunner::class)
class ScoreSubmissionReasonsTest {
    private class EmptyPostBuilder : PostBuilder() {
        override fun addParamInternal(key: String, value: String) = Unit
        override fun getRequestBody(): RequestBody = "".toRequestBody()
    }

    private fun createClientAnswering(status: Int) = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("")
            .body("".toResponseBody())
            .build()
    }.build()

    private val failingClient = OkHttpClient.Builder().addInterceptor { throw IOException() }.build()

    private fun resolve(
        wantsOnline: Boolean = true,
        isOnline: Boolean = true,
        isMultiplayer: Boolean = false,
        submitsOnMultiplayer: Boolean = true,
        hasUnrankedMod: Boolean = false,
        isSliderLockRemoved: Boolean = false
    ) = resolveScoreSubmissionSkipReason(
        wantsOnline, isOnline, isMultiplayer, submitsOnMultiplayer, hasUnrankedMod, isSliderLockRemoved
    )

    @Test
    fun `Test each condition gives its skip reason`() {
        Assert.assertNull(resolve())
        Assert.assertNull(resolve(wantsOnline = false))
        Assert.assertNull(resolve(submitsOnMultiplayer = false))
        Assert.assertEquals(ScoreSubmissionSkipReason.OnlineModeOff, resolve(wantsOnline = false, isOnline = false))
        Assert.assertEquals(ScoreSubmissionSkipReason.NotLoggedIn, resolve(isOnline = false))
        Assert.assertEquals(
            ScoreSubmissionSkipReason.MultiplayerSubmitOff,
            resolve(isMultiplayer = true, submitsOnMultiplayer = false)
        )
        Assert.assertEquals(ScoreSubmissionSkipReason.UnrankedMod, resolve(hasUnrankedMod = true))
        Assert.assertEquals(ScoreSubmissionSkipReason.SliderLockRemoved, resolve(isSliderLockRemoved = true))
    }

    @Test
    fun `Test the first matching condition wins`() {
        Assert.assertEquals(
            ScoreSubmissionSkipReason.NotLoggedIn,
            resolve(isOnline = false, isMultiplayer = true, submitsOnMultiplayer = false, hasUnrankedMod = true)
        )
        Assert.assertEquals(
            ScoreSubmissionSkipReason.UnrankedMod,
            resolve(hasUnrankedMod = true, isSliderLockRemoved = true)
        )
    }

    @Test
    fun `Test request failures give their fail reason`() {
        fun resolveFor(cause: Throwable, wasNotSent: Boolean) =
            resolveScoreSubmissionFailReason(PostBuilder.RequestException(cause, wasNotSent))

        Assert.assertEquals(ScoreSubmissionFailReason.NotSent, resolveFor(ConnectException(), true))
        Assert.assertEquals(ScoreSubmissionFailReason.NotSent, resolveFor(SocketTimeoutException(), true))
        Assert.assertEquals(ScoreSubmissionFailReason.TimedOut, resolveFor(SocketTimeoutException(), false))
        Assert.assertEquals(ScoreSubmissionFailReason.ConnectionLost, resolveFor(IOException(), false))
    }

    @Test
    fun `Test the last HTTP status is kept and cleared by the next request`() {
        val post = EmptyPostBuilder()

        post.request(createClientAnswering(500), "https://example.invalid/")
        Assert.assertEquals(500, post.lastHttpStatus)

        Assert.assertThrows(PostBuilder.RequestException::class.java) {
            post.request(failingClient, "https://example.invalid/")
        }
        Assert.assertNull(post.lastHttpStatus)
    }
}
