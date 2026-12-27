package com.osudroid.analytics

/**
 * Firebase events of score submission.
 */
interface IScoreSubmissionFirebaseEvents {
    /**
     * Logs that a score was submitted.
     */
    fun logSubmissionSucceeded()

    /**
     * Logs that a score was not submitted.
     *
     * @param reason The reason why the score was not submitted.
     */
    fun logSubmissionSkipped(reason: ScoreSubmissionSkipReason)

    /**
     * Logs that a score submission failed.
     *
     * @param httpStatus The HTTP status of the response, or `null` if there was no response.
     */
    fun logSubmissionFailed(reason: ScoreSubmissionFailReason, httpStatus: Int?)

    /**
     * Records an unexpected exception from a score submission.
     *
     * @param e The exception.
     */
    fun recordSubmissionException(e: Throwable)
}
