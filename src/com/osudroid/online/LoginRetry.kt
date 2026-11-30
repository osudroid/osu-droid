package com.osudroid.online

/**
 * What a refused login asks the client to do next.
 */
enum class LoginRetryAction(val token: String) {
    /**
     * Fetch a new challenge and attest again.
     */
    Retry("RETRY"),

    /**
     * Log in again with a key that is not attested.
     */
    Fallback("FALLBACK_ALLOWED");

    companion object {
        @JvmStatic
        fun findByToken(token: String) = entries.firstOrNull { it.token == token }
    }
}

/**
 * A retry hint sent on the third line of a refused login, such as `RETRY after=2 deadline=10`.
 *
 * @property action What to do next.
 * @property afterMs How long to wait before retrying, in milliseconds.
 * @property deadlineMs How long after the login started to give up, in milliseconds, or `null` if the hint has none.
 * This is only used to shorten our deadline.
 */
data class LoginRetryHint(val action: LoginRetryAction, val afterMs: Long = 0, val deadlineMs: Long? = null) {
    companion object {
        /**
         * The longest wait or deadline taken from a hint, so that an absurd value cannot overflow.
         */
        private const val MAX_SECONDS = 3600L

        /**
         * Reads a hint line. An unknown action means no hint, and unknown or malformed parameters are ignored, so a
         * hint this client does not understand is never acted on.
         *
         * @param line The third line of a refused response, or `null` if there was none.
         * @return The hint, or `null` if there is none this client understands.
         */
        @JvmStatic
        fun parse(line: String?): LoginRetryHint? {
            val parts = line?.trim()?.split(Regex("\\s+")) ?: return null
            val action = LoginRetryAction.findByToken(parts[0]) ?: return null

            var afterMs = 0L
            var deadlineMs: Long? = null

            for (part in parts.drop(1)) {
                val key = part.substringBefore('=', "")
                val seconds = part.substringAfter('=', "").toLongOrNull()?.takeIf { it >= 0 } ?: continue
                val ms = seconds.coerceAtMost(MAX_SECONDS) * 1000

                when (key) {
                    "after" -> afterMs = ms
                    "deadline" -> deadlineMs = ms
                }
            }

            return LoginRetryHint(action, afterMs, deadlineMs)
        }
    }
}

/**
 * Decides whether a refused login is tried again, and when.
 *
 * A login is retried for as long as its refusals carry a hint. This puts a time limit on the whole login, so that
 * hints that keep asking for retries cannot keep a client sending requests forever.
 *
 * @param startedAtMs When the login started.
 * @param deadlineMs How long after [startedAtMs] the login gives up.
 * @param minGapMs The shortest time between the starts of two attempts.
 */
class LoginRetryBudget @JvmOverloads constructor(
    private val startedAtMs: Long,
    private var deadlineMs: Long = DEFAULT_DEADLINE_MS,
    private val minGapMs: Long = DEFAULT_MIN_GAP_MS
) {
    /**
     * A decision to retry.
     *
     * @property action What to do on the next attempt.
     * @property delayMs How long to wait before it.
     */
    data class Decision(val action: LoginRetryAction, val delayMs: Long)

    /**
     * Which attempt is being made, starting at 1 once [startAttempt] is called.
     */
    var attempt = 0
        private set

    private var lastAttemptAtMs = startedAtMs
    private var legacyRetryUsed = false

    /**
     * Records that an attempt is about to be sent.
     *
     * @return The attempt's number, starting at 1.
     */
    fun startAttempt(nowMs: Long): Int {
        lastAttemptAtMs = nowMs

        return ++attempt
    }

    /**
     * Decides what to do after a refused attempt.
     *
     * @param hintLine The third line of the refused response, or `null` if there was none.
     * @param failMessage The second line of the refused response.
     * @param nowMs The current time.
     * @return What to do next, or `null` to give up.
     */
    fun decideNext(hintLine: String?, failMessage: String?, nowMs: Long): Decision? {
        val hint = LoginRetryHint.parse(hintLine) ?: getLegacyHint(hintLine, failMessage) ?: return null

        hint.deadlineMs?.let { deadlineMs = minOf(deadlineMs, it) }

        val retryAt = maxOf(nowMs + hint.afterMs, lastAttemptAtMs + minGapMs)

        if (retryAt > startedAtMs + deadlineMs) {
            return null
        }

        return Decision(hint.action, retryAt - nowMs)
    }

    /**
     * A refusal without a hint is retried once if its message is `CHALLENGE_EXPIRED`, as logins always were.
     */
    private fun getLegacyHint(hintLine: String?, failMessage: String?): LoginRetryHint? {
        if (hintLine != null || failMessage != "CHALLENGE_EXPIRED" || legacyRetryUsed) {
            return null
        }

        legacyRetryUsed = true

        return LoginRetryHint(LoginRetryAction.Retry)
    }

    companion object {
        const val DEFAULT_DEADLINE_MS = 30_000L
        const val DEFAULT_MIN_GAP_MS = 1_000L
    }
}
