package com.osudroid.online

import org.junit.Assert
import org.junit.Test

class LoginRetryTest {
    @Suppress("KotlinMisorderedAssertEqualsArguments")
    @Test
    fun `Known actions are parsed`() {
        Assert.assertEquals(LoginRetryHint(LoginRetryAction.Retry), LoginRetryHint.parse("RETRY"))
        Assert.assertEquals(LoginRetryHint(LoginRetryAction.Fallback), LoginRetryHint.parse("FALLBACK_ALLOWED"))
    }

    @Suppress("KotlinMisorderedAssertEqualsArguments")
    @Test
    fun `Parameters are parsed in seconds`() {
        Assert.assertEquals(
            LoginRetryHint(LoginRetryAction.Retry, afterMs = 2_000, deadlineMs = 10_000),
            LoginRetryHint.parse("RETRY after=2 deadline=10")
        )
        Assert.assertEquals(
            LoginRetryHint(LoginRetryAction.Retry, deadlineMs = 10_000),
            LoginRetryHint.parse("  RETRY   deadline=10 ")
        )
    }

    @Test
    fun `No line or an unknown action means no hint`() {
        Assert.assertNull(LoginRetryHint.parse(null))
        Assert.assertNull(LoginRetryHint.parse(""))
        Assert.assertNull(LoginRetryHint.parse("   "))
        Assert.assertNull(LoginRetryHint.parse("RETRY_TEE_ONLY after=2"))
        Assert.assertNull(LoginRetryHint.parse("retry"))
    }

    @Suppress("KotlinMisorderedAssertEqualsArguments")
    @Test
    fun `Unknown and malformed parameters are ignored`() {
        Assert.assertEquals(
            LoginRetryHint(LoginRetryAction.Retry, afterMs = 1_000),
            LoginRetryHint.parse("RETRY colour=blue after=1 deadline=-5 after deadline=x =3")
        )
    }

    @Test
    fun `Huge values are capped`() {
        val hint = LoginRetryHint.parse("RETRY after=99999999999999999999 deadline=99999")!!

        // A value that does not fit in a Long is malformed, and one that does is capped at an hour.
        Assert.assertEquals(0L, hint.afterMs)
        Assert.assertEquals(3_600_000L, hint.deadlineMs)
    }

    @Test
    fun `No hint means no retry`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        Assert.assertNull(budget.decideNext(null, "Attestation verification failed", 500))
        Assert.assertNull(budget.decideNext("SOMETHING_NEW", "Attestation verification failed", 500))
    }

    @Test
    fun `Retry waits at least the minimum gap after the last attempt started`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        Assert.assertEquals(LoginRetryBudget.Decision(LoginRetryAction.Retry, 700), budget.decideNext("RETRY", "x", 300))
        Assert.assertEquals(LoginRetryBudget.Decision(LoginRetryAction.Fallback, 0), budget.decideNext("FALLBACK_ALLOWED", "x", 1_500))
    }

    @Test
    fun `Retry waits for the hint's delay`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        Assert.assertEquals(LoginRetryBudget.Decision(LoginRetryAction.Retry, 5_000), budget.decideNext("RETRY after=5", "x", 2_000))
    }

    @Test
    fun `Hints are followed until the deadline`() {
        val budget = LoginRetryBudget(0, deadlineMs = 10_000)
        var now = 0L
        var attempts: Int

        while (true) {
            attempts = budget.startAttempt(now)
            now += 200
            val decision = budget.decideNext("RETRY", "x", now) ?: break
            now += decision.delayMs
        }

        // Attempts start at 0, 1000, ..., 10000 seconds, and the one after that would be past the deadline.
        Assert.assertEquals(11, attempts)
        Assert.assertEquals(11, budget.attempt)
    }

    @Test
    fun `A retry that would start after the deadline is not made`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        Assert.assertNull(budget.decideNext("RETRY after=31", "x", 100))
    }

    @Test
    fun `A hint can shorten the deadline but not extend it`() {
        val shortened = LoginRetryBudget(0)
        shortened.startAttempt(0)

        Assert.assertNotNull(shortened.decideNext("RETRY deadline=5", "x", 100))
        shortened.startAttempt(4_500)
        Assert.assertNull(shortened.decideNext("RETRY", "x", 4_600))

        val notExtended = LoginRetryBudget(0, deadlineMs = 3_000)
        notExtended.startAttempt(0)

        Assert.assertNull(notExtended.decideNext("RETRY after=5 deadline=60", "x", 100))
    }

    @Test
    fun `Attempts are numbered from one`() {
        val budget = LoginRetryBudget(0)

        Assert.assertEquals(0, budget.attempt)
        Assert.assertEquals(1, budget.startAttempt(0))
        Assert.assertEquals(2, budget.startAttempt(1_000))
    }

    @Test
    fun `An expired challenge without a hint is retried once`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        Assert.assertEquals(LoginRetryBudget.Decision(LoginRetryAction.Retry, 900), budget.decideNext(null, "CHALLENGE_EXPIRED", 100))

        budget.startAttempt(1_000)
        Assert.assertNull(budget.decideNext(null, "CHALLENGE_EXPIRED", 1_100))
    }

    @Test
    fun `An expired challenge with a hint follows the hint`() {
        val budget = LoginRetryBudget(0)
        budget.startAttempt(0)

        // A hint the client does not know is not second-guessed.
        Assert.assertNull(budget.decideNext("SOMETHING_NEW", "CHALLENGE_EXPIRED", 100))

        // And a hinted expiry does not use up the legacy retry.
        Assert.assertNotNull(budget.decideNext("RETRY", "CHALLENGE_EXPIRED", 100))
        budget.startAttempt(1_000)
        Assert.assertNotNull(budget.decideNext(null, "CHALLENGE_EXPIRED", 1_100))
    }
}
