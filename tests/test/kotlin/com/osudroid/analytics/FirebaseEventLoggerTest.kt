package com.osudroid.analytics

import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseEventLoggerTest {
    private class TestLogger(bridge: IFirebaseBridge) : FirebaseEventLogger(bridge) {
        fun logEvent(name: String, params: Map<String, Any> = emptyMap()) = log(name, params)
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
    fun `Test invalid parameter names are dropped and long strings are cut`() {
        logger.logEvent("event", mapOf("bad-name" to 1, "text" to "a".repeat(101), "number" to 5))

        Assert.assertEquals(mapOf("text" to "a".repeat(100), "number" to 5), bridge.events.single().second)
    }

    @Test
    fun `Test only the first 25 parameters are kept`() {
        logger.logEvent("event", (1..30).associateBy { "p$it" })

        Assert.assertEquals((1..25).map { "p$it" }, bridge.events.single().second.keys.toList())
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
