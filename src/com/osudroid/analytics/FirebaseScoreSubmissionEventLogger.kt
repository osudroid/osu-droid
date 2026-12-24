package com.osudroid.analytics

/**
 * Logs score submission events to Firebase.
 */
class FirebaseScoreSubmissionEventLogger @JvmOverloads constructor(
    bridge: IFirebaseBridge = FirebaseBridge
) : FirebaseEventLogger(bridge), IScoreSubmissionFirebaseEvents {
    override fun logSubmissionSucceeded() = log(Event.Succeeded.code)

    override fun logSubmissionSkipped(reason: ScoreSubmissionSkipReason) {
        if (reason.isReported) {
            log(Event.Skipped.code, mapOf(FirebaseParameterName.Reason to reason.code))
        }
    }

    override fun logSubmissionFailed(reason: ScoreSubmissionFailReason, httpStatus: Int?) {
        val params = mutableMapOf<FirebaseParameterName, Any>(FirebaseParameterName.Reason to reason.code)

        if (httpStatus != null) {
            params[FirebaseParameterName.HttpStatus] = httpStatus
        }

        log(Event.Failed.code, params)
    }

    override fun recordSubmissionException(e: Throwable) = recordException(e)
}

private enum class Event(val code: String) {
    Succeeded("score_submission_succeeded"),
    Skipped("score_submission_skipped"),
    Failed("score_submission_failed")
}
