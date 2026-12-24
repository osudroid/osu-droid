package com.osudroid.analytics

import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseEventLoggerTest {
    private class TestLogger(bridge: IFirebaseBridge) : FirebaseEventLogger(bridge) {
        fun logEvent(name: String, params: Map<FirebaseParameterName, Any> = emptyMap()) = log(name, params)
        fun record(e: Throwable) = recordException(e)
    }

    private object ThrowingFirebaseBridge : IFirebaseBridge {
        override fun logEvent(name: String, params: Map<String, Any>): Unit = throw IllegalStateException()
        override fun recordException(e: Throwable): Unit = throw IllegalStateException()
    }

    private val bridge = FakeFirebaseBridge()
    private val logger = TestLogger(bridge)

    @Test
    fun `Test invalid event names are dropped`() {
        listOf("", "1event", "my-event", "firebase_x", "google_x", "ga_x", "a".repeat(41)).forEach(logger::logEvent)
        logger.logEvent("a".repeat(40))

        Assert.assertEquals(listOf("a".repeat(40)), bridge.events.map { it.first })
    }

    @Test
    fun `Test parameters are logged by their codes`() {
        logger.logEvent(
            "event",
            mapOf(FirebaseParameterName.Reason to "text", FirebaseParameterName.HttpStatus to 500)
        )

        Assert.assertEquals(mapOf("reason" to "text", "http_status" to 500), bridge.events.single().second)
    }

    @Test
    fun `Test long string values are cut`() {
        logger.logEvent("event", mapOf(FirebaseParameterName.Reason to "a".repeat(101)))

        Assert.assertEquals(mapOf("reason" to "a".repeat(100)), bridge.events.single().second)
    }

    @Test
    fun `Test parameter names are valid and unique`() {
        val codes = FirebaseParameterName.entries.map { it.code }

        for (code in codes) {
            Assert.assertTrue(code, Regex("[a-zA-Z][a-zA-Z0-9_]{0,39}").matches(code))
            Assert.assertTrue(code, listOf("firebase_", "google_", "ga_").none(code::startsWith))
        }

        Assert.assertEquals(codes.distinct(), codes)
    }

    @Test
    fun `Test exceptions are handed to the bridge`() {
        val exception = RuntimeException()

        logger.record(exception)

        Assert.assertEquals(listOf(exception), bridge.exceptions)
    }

    @Test
    fun `Test errors from the bridge are not thrown`() {
        TestLogger(ThrowingFirebaseBridge).apply {
            logEvent("event")
            record(RuntimeException())
        }
    }
}
