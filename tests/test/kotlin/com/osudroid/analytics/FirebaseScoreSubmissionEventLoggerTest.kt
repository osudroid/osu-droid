package com.osudroid.analytics

import org.junit.Assert
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseScoreSubmissionEventLoggerTest {
    private val bridge = FakeFirebaseBridge()
    private val logger = FirebaseScoreSubmissionEventLogger(bridge)

    @Test
    fun `Test submission outcomes are logged with their names and parameters`() {
        logger.logSubmissionSucceeded()
        logger.logSubmissionSkipped(ScoreSubmissionSkipReason.UnrankedMod)
        logger.logSubmissionFailed(ScoreSubmissionFailReason.EmptyResponse, 500)
        logger.logSubmissionFailed(ScoreSubmissionFailReason.TimedOut, null)

        Assert.assertEquals(
            listOf(
                "score_submission_succeeded" to emptyMap(),
                "score_submission_skipped" to mapOf("reason" to "unranked_mod"),
                "score_submission_failed" to mapOf("reason" to "empty_response", "http_status" to 500),
                "score_submission_failed" to mapOf<String, Any>("reason" to "timed_out")
            ),
            bridge.events
        )
    }

    @Test
    fun `Test a skip that is not reported logs nothing`() {
        logger.logSubmissionSkipped(ScoreSubmissionSkipReason.OnlineModeOff)

        Assert.assertTrue(bridge.events.isEmpty())
    }

    @Test
    fun `Test submission exceptions are recorded`() {
        val exception = RuntimeException()

        logger.recordSubmissionException(exception)

        Assert.assertEquals(listOf(exception), bridge.exceptions)
    }
}
