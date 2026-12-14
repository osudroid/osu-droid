package com.osudroid.multiplayer.session

/**
 * The amount of failed attempts after which a reconnection is given up on, unless a map or a score is at stake.
 */
private const val MAX_FAILED_ATTEMPTS = 5

/**
 * The amount of time, in milliseconds, after which a reconnection is given up on, unless a map or a score is at stake.
 */
private const val RECONNECTION_LIMIT_MS = 30_000L

/**
 * The amount of time, in milliseconds, to keep reconnecting to deliver a score.
 */
private const val SCORE_DELIVERY_LIMIT_MS = 60_000L

/**
 * Whether to stop trying to reconnect.
 *
 * @param failedAttempts The amount of attempts that have failed.
 * @param elapsedMs The time since the disconnect, or since the map ended if it ended later.
 * @param isMapInProgress Whether a map is being loaded or played, during which there is no limit.
 * @param isScoreWaiting Whether a score is waiting to be delivered to the server.
 */
internal fun shouldAbandonReconnection(
    failedAttempts: Int,
    elapsedMs: Long,
    isMapInProgress: Boolean,
    isScoreWaiting: Boolean,
): Boolean = when {
    isMapInProgress -> false
    isScoreWaiting -> elapsedMs >= SCORE_DELIVERY_LIMIT_MS
    else -> failedAttempts >= MAX_FAILED_ATTEMPTS || elapsedMs >= RECONNECTION_LIMIT_MS
}

/**
 * What to do when the socket disconnects.
 */
internal enum class MultiplayerDisconnectAction {
    /**
     * Leave the room, as the disconnection was intended.
     */
    LeaveRoom,

    /**
     * Start reconnecting.
     */
    Reconnect,

    /**
     * Count the pending reconnection attempt as failed.
     */
    FailAttempt,

    /**
     * Give up on reconnecting, as the server turned the attempt away.
     */
    Abandon
}

/**
 * Decides what to do when the socket disconnects.
 *
 * A disconnection during a reconnection never leaves the room right away, as that would pull the player out of a map in
 * progress.
 *
 * @param reason The reason of the disconnection, as reported by the socket.
 * @param byUser Whether the socket was disconnected on purpose, by either the server or the client.
 * @param isReconnecting Whether a reconnection is in progress.
 */
internal fun decideDisconnectAction(reason: String?, byUser: Boolean, isReconnecting: Boolean) = when {
    isReconnecting && reason == "io server disconnect" -> MultiplayerDisconnectAction.Abandon
    isReconnecting -> MultiplayerDisconnectAction.FailAttempt
    byUser -> MultiplayerDisconnectAction.LeaveRoom
    else -> MultiplayerDisconnectAction.Reconnect
}

/**
 * Keeps track of the attempts of a reconnection. An attempt can fail in more than one way, for example when it times out
 * and its socket reports an error afterwards, so only the first failure of each attempt counts.
 *
 * This class is thread-safe.
 */
internal class MultiplayerReconnectAttempts {
    /**
     * Whether an attempt is waiting for its outcome.
     */
    @Volatile
    var isPending = false
        private set

    /**
     * The amount of attempts that have failed.
     */
    @Volatile
    var failedCount = 0
        private set

    private var hasReportedDuringMap = false

    /**
     * Marks that an attempt is being made.
     */
    @Synchronized
    fun start() {
        isPending = true
    }

    /**
     * Marks that the pending attempt succeeded.
     */
    @Synchronized
    fun succeed() {
        isPending = false
    }

    /**
     * Counts the pending attempt as failed.
     *
     * @return `false` if no attempt was pending, in which case nothing was counted.
     */
    @Synchronized
    fun fail(): Boolean {
        if (!isPending) {
            return false
        }

        isPending = false
        failedCount++
        return true
    }

    /**
     * Whether to tell the player that an attempt failed. A map can outlast many attempts, so only the first failure of a
     * reconnection is reported during one.
     *
     * @param isMapInProgress Whether a map is being loaded or played.
     */
    @Synchronized
    fun shouldReportFailure(isMapInProgress: Boolean): Boolean {
        if (!isMapInProgress) {
            return true
        }

        val isFirst = !hasReportedDuringMap
        hasReportedDuringMap = true

        return isFirst
    }

    /**
     * Forgets the failed attempts, leaving the pending one, if any.
     */
    @Synchronized
    fun resetCount() {
        failedCount = 0
    }

    /**
     * Forgets every attempt, for a new reconnection.
     */
    @Synchronized
    fun reset() {
        isPending = false
        failedCount = 0
        hasReportedDuringMap = false
    }
}
