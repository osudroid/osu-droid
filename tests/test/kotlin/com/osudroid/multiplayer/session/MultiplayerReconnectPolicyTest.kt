package com.osudroid.multiplayer.session

import com.osudroid.multiplayer.session.MultiplayerDisconnectAction.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiplayerReconnectPolicyTest {
    @Test
    fun `never gives up during a map`() =
        assertFalse(shouldAbandonReconnection(100, 3_600_000, true, false))

    @Test
    fun `keeps trying for a minute to deliver a score`() {
        assertFalse(shouldAbandonReconnection(100, 59_999, false, true))
        assertTrue(shouldAbandonReconnection(100, 60_000, false, true))
    }

    @Test
    fun `gives up in the room after five attempts or thirty seconds`() {
        assertFalse(shouldAbandonReconnection(4, 29_999, false, false))
        assertTrue(shouldAbandonReconnection(5, 0, false, false))
        assertTrue(shouldAbandonReconnection(0, 30_000, false, false))
    }

    @Test
    fun `gives up when the server disconnects a reconnection attempt`() {
        assertEquals(Abandon, decideDisconnectAction("io server disconnect", true, true))
    }

    @Test
    fun `fails only the attempt when a reconnection attempt disconnects otherwise`() {
        assertEquals(FailAttempt, decideDisconnectAction("io client disconnect", true, true))
        assertEquals(FailAttempt, decideDisconnectAction("transport close", false, true))
        assertEquals(FailAttempt, decideDisconnectAction(null, false, true))
    }

    @Test
    fun `leaves the room or reconnects outside a reconnection`() {
        assertEquals(LeaveRoom, decideDisconnectAction("io server disconnect", true, false))
        assertEquals(LeaveRoom, decideDisconnectAction("io client disconnect", true, false))
        assertEquals(Reconnect, decideDisconnectAction("transport close", false, false))
    }

    @Test
    fun `counts an attempt once however many times it fails`() {
        val attempts = MultiplayerReconnectAttempts()
        attempts.start()

        assertTrue(attempts.fail())
        assertFalse(attempts.fail())
        assertEquals(1, attempts.failedCount)
        assertFalse(attempts.isPending)
    }

    @Test
    fun `does not count a failure of an attempt that succeeded`() {
        val attempts = MultiplayerReconnectAttempts()
        attempts.start()
        attempts.succeed()

        assertFalse(attempts.fail())
        assertEquals(0, attempts.failedCount)
    }

    @Test
    fun `a new reconnection forgets the pending attempt and the count`() {
        val attempts = MultiplayerReconnectAttempts()
        attempts.start()
        attempts.fail()
        attempts.start()

        attempts.reset()

        assertFalse(attempts.isPending)
        assertEquals(0, attempts.failedCount)
    }

    @Test
    fun `reports a failure during a map only once per reconnection`() {
        val attempts = MultiplayerReconnectAttempts()

        assertTrue(attempts.shouldReportFailure(true))

        // The count is reset on every pass of the loop during a map.
        attempts.resetCount()
        assertFalse(attempts.shouldReportFailure(true))

        attempts.reset()
        assertTrue(attempts.shouldReportFailure(true))
    }

    @Test
    fun `reports every failure outside a map`() {
        val attempts = MultiplayerReconnectAttempts()
        attempts.shouldReportFailure(true)

        assertTrue(attempts.shouldReportFailure(false))
        assertTrue(attempts.shouldReportFailure(false))
    }

    @Test
    fun `resetting the count keeps the pending attempt`() {
        val attempts = MultiplayerReconnectAttempts()
        attempts.start()
        attempts.fail()
        attempts.start()

        attempts.resetCount()

        assertEquals(0, attempts.failedCount)
        assertTrue(attempts.isPending)
        assertTrue(attempts.fail())
        assertEquals(1, attempts.failedCount)
    }
}
