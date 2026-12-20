package com.osudroid.multiplayer

import android.net.*
import android.util.Log
import com.osudroid.multiplayer.api.MultiplayerClientEvent
import com.osudroid.multiplayer.api.RoomAPI
import com.osudroid.multiplayer.api.data.Room
import com.osudroid.multiplayer.api.data.RoomPlayer
import com.osudroid.multiplayer.session.MultiplayerMatchPhase
import com.osudroid.multiplayer.session.MultiplayerMatchSession
import com.osudroid.multiplayer.session.MultiplayerOutbox
import com.osudroid.multiplayer.session.MultiplayerReconnectAttempts
import com.osudroid.multiplayer.session.shouldAbandonReconnection
import com.osudroid.ui.v2.hud.elements.HUDLeaderboard
import com.osudroid.ui.v2.multi.*
import com.osudroid.utils.async
import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.ui.control.*
import com.reco1l.verktex.ui.form.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import com.osudroid.utils.updateThread
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ToastLogger
import ru.nsu.ccfit.zuev.osu.menu.*
import ru.nsu.ccfit.zuev.osu.online.OnlineManager
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2

object Multiplayer {

    /**
     * The current room scene.
     */
    @JvmField
    var roomScene: RoomScene? = null

    /**
     * The current room, it can become `null` if socket disconnects.
     */
    @JvmField
    var room: Room? = null

    /**
     * The player that correspond us according to client UID, it can become `null` if socket disconnects.
     */
    @JvmField
    var player: RoomPlayer? = null

    /**
     * Indicates if player is in multiplayer mode
     */
    @JvmField
    @Volatile
    var isMultiplayer = false

    /**
     * Indicates if the client is waiting for a reconnection.
     */
    @JvmField
    @Volatile
    var isReconnecting = false

    /**
     * The state of the multiplayer match the client is in and the events waiting to be delivered to the server.
     */
    @JvmField
    val session = MultiplayerMatchSession(MultiplayerOutbox(RoomAPI.transport))

    /**
     * Array containing final leaderboard
     */
    @JvmField
    var finalData: Array<StatisticV2>? = null


    /**
     * Indicates if player is room host
     */
    @JvmStatic
    val isRoomHost
        get() = player?.let { it.id == room?.host } ?: false

    /**
     * Determines if the player is connected to a room. This doesn't ensure that the connection to socket is currently
     * active; it can be under reconnection state.
     *
     * Note: Any event emitted during reconnection is ignored.
     */
    @JvmStatic
    val isConnected
        get() = room != null

    private val logger = MultiplayerLogger()

    /**
     * [CoroutineScope] used for reconnection.
     */
    private var reconnectionScope: CoroutineScope? = null

    /**
     * Active reconnection coroutine [Job].
     */
    private var reconnectionJob: Job? = null

    private val reconnectAttempts = MultiplayerReconnectAttempts()

    @Volatile
    private var reconnectionStartTimeMS = 0L

    @Volatile
    private var lastAttemptResponseTimeMS = 0L

    @Volatile
    private var attemptStartTimeMS = 0L

    /**
     * Guards every change of [isReconnecting] and [hasGivenUp], and the starting and stopping of the reconnection loop.
     *
     * The update thread takes this lock while it holds the monitor that posting to it needs, so nothing that can block,
     * on that thread or on another monitor, may be called while holding it.
     */
    private val reconnectionLock = Any()

    /**
     * Whether the last reconnection was given up on. No other one starts until the room is left.
     */
    @Volatile
    private var hasGivenUp = false

    //region Connection

    @JvmStatic
    fun connectFromLink(link: Uri) {

        if (isConnected) {
            return
        }

        GlobalManager.getInstance().songService.isGaming = true
        isMultiplayer = true

        async {

            try {
                LoadingScreen().show()

                GlobalManager.getInstance().mainActivity.checkNewSkins()
                GlobalManager.getInstance().mainActivity.loadBeatmapLibrary()

                val roomID = link.pathSegments[0].toLong()
                val password = if (link.pathSegments.size > 1) link.pathSegments[1] else null

                RoomAPI.connectToRoom(
                    roomId = roomID,
                    userId = OnlineManager.getInstance().userId,
                    gameSessionId = OnlineManager.getInstance().sessionId,
                    roomPassword = password
                )

            } catch (e: Exception) {
                ToastLogger.showText("Failed to connect to the room: ${e.javaClass} - ${e.message}", true)
                Log.e("LobbyScene", "Failed to connect to room.", e)

                UIEngine.current.scene = LobbyScene()
            }

        }
    }

    //endregion


    // Leaderboard

    fun onLiveLeaderboard(array: JSONArray) {

        if (GlobalManager.getInstance().engine.scene != GlobalManager.getInstance().gameScene.scene) {
            return
        }

        val hud = GlobalManager.getInstance().gameScene.hud ?: return

        if (hud.hasElement(HUDLeaderboard::class)) {

            val itemsList = MutableList(array.length()) { i ->
                jsonToScoreboardItem(array.getJSONObject(i)).apply { rank = i + 1 }
            }

            hud.forEachElement { element ->
                if (element is HUDLeaderboard) {
                    element.nextItems = itemsList
                }
            }
        }
    }

    /**
     * Shows the final leaderboard of a round on the results screen, if the player is still on the results of that round
     * and it is not shown yet.
     *
     * The leaderboard is parsed on the calling thread and attached on the update thread, which is also where the results
     * screen is loaded and left, so the two can never interleave.
     *
     * @param array The final leaderboard sent by the server.
     * @param roundId The ID of the round the leaderboard belongs to.
     */
    fun onFinalLeaderboard(array: JSONArray, roundId: Int) {

        // Avoiding data parsing if the player is not on the results of this round, or already has its leaderboard.
        if (!session.acceptsFinalLeaderboard(roundId)) {
            log("Final leaderboard for round $roundId ignored, not on its results.")
            return
        }

        if (array.length() == 0) {
            log("WARNING: Server provided empty final leaderboard.")
            return
        }

        val list = mutableListOf<StatisticV2>()

        for (i in 0 until array.length()) {
            val json = array.optJSONObject(i) ?: continue
            list.add(jsonToStatistic(json))
        }

        if (list.isEmpty()) {
            return
        }

        // Replace server statistics with local in Head-to-Head mode.
        if (room?.isTeamVersus == false) {
            val ownScore = GlobalManager.getInstance().gameScene.stat
            val ownScoreIndex = list.indexOfFirst { it.uid == OnlineManager.getInstance().userId }.takeUnless { it == -1 }

            if (ownScore != null) {
                if (ownScoreIndex == null) {
                    // This should never happen, but if the server leaderboard doesn't include the
                    // local player (e.g. username casing mismatch or API mismatch), append the local
                    // score so it remains visible rather than being silently omitted.
                    list.add(ownScore)
                    list.sortByDescending { it.totalScoreWithMultiplier }
                    log("WARNING: Player score wasn't found in final leaderboard.")
                } else {
                    list[ownScoreIndex] = ownScore
                }
            }
        }

        val leaderboard = list.toTypedArray()

        updateThread {
            // The player may have left the results while the leaderboard was being parsed.
            if (!session.acceptsFinalLeaderboard(roundId)) {
                log("Final leaderboard for round $roundId ignored, results were left.")
                return@updateThread
            }

            finalData = leaderboard
            GlobalManager.getInstance().scoring.updateLeaderboard()

            // Mark only after the leaderboard is attached, so that a leaderboard that
            // failed to show can still be shown later.
            session.markLeaderboardShown()
        }
    }


    // Reconnection

    /**
     * Cancels any active reconnection coroutine state. Should be called when leaving the room.
     */
    fun cancelReconnection() {
        synchronized(reconnectionLock) {
            isReconnecting = false
            hasGivenUp = false

            reconnectionScope?.cancel()
            reconnectionScope = null
            reconnectionJob = null
        }
    }

    /**
     * Whether a map is being loaded or played.
     */
    private val isMapInProgress
        get() = session.phase.let { it is MultiplayerMatchPhase.Loading || it is MultiplayerMatchPhase.Playing }

    /**
     * Whether the current reconnection ran out of attempts or time.
     */
    private fun isReconnectionExhausted() = shouldAbandonReconnection(
        failedAttempts = reconnectAttempts.failedCount,
        elapsedMs = System.currentTimeMillis() - reconnectionStartTimeMS,
        isMapInProgress = isMapInProgress,
        isScoreWaiting = MultiplayerClientEvent.ScoreSubmission in session.outbox.unacknowledged
    )

    /**
     * Permanently gives up on reconnecting: cancels the reconnection loop, shows the error toast, and navigates back to
     * the lobby (unless gameplay is currently active, in which case the navigation is deferred to the game-end flow).
     *
     * Only the first caller gives up, so that the independent exit paths (the limits checked in the coroutine loop and in
     * [onReconnectAttempt], and the server turning an attempt away) cannot both execute the toast + `back()` sequence.
     */
    internal fun abandonReconnection() {
        synchronized(reconnectionLock) {
            if (!isReconnecting || hasGivenUp) {
                return
            }

            hasGivenUp = true

            reconnectionJob?.cancel()
            reconnectionJob = null
        }

        // Drop the last attempt's socket, so that a connection it completes after giving
        // up is not taken for a new join of the room, which would discard the events still
        // waiting to be delivered. isReconnecting stays true until then for the same reason.
        RoomAPI.disconnect()

        synchronized(reconnectionLock) {
            // The room was left in the meantime.
            if (!hasGivenUp) {
                return
            }

            isReconnecting = false
        }

        // Release UI await-locks so the room scene is interactive after the error toast,
        // even when navigation is deferred because a game session is still active.
        roomScene?.apply {
            isWaitingForBeatmapChange.set(false)
            isWaitingForStatusChange.set(false)
            isWaitingForModsChange.set(false)
        }

        ToastLogger.showText(
            "The connection to server has been lost, please check your internet connection.",
            true
        )

        // Do not interrupt an active game session; the teardown will happen naturally
        // when the player finishes (or abandons) the game.
        val gameScene = GlobalManager.getInstance().gameScene
        if (gameScene == null || GlobalManager.getInstance().engine.scene != gameScene.scene) {
            updateThread { roomScene?.back() }
        }
    }

    /**
     * Records the outcome of a reconnection attempt.
     *
     * @param success Whether the attempt restored the session.
     * @return `true` if the session is restored. A success is refused if the reconnection was given up on, as the
     * connection it restored is being closed.
     */
    fun onReconnectAttempt(success: Boolean): Boolean {

        if (success) {
            synchronized(reconnectionLock) {
                if (hasGivenUp) {
                    return false
                }

                lastAttemptResponseTimeMS = System.currentTimeMillis()
                isReconnecting = false
                reconnectAttempts.succeed()
            }

            roomScene?.chat?.onSystemChatMessage("Connection was successfully restored.", "#459FFF")
            return true
        }

        if (!isReconnecting || hasGivenUp || !reconnectAttempts.isPending) {
            return false
        }

        // Set before the attempt stops being pending, so that the loop waits out the cooldown before the next one.
        lastAttemptResponseTimeMS = System.currentTimeMillis()

        // An attempt can fail more than once, e.g. it times out and its socket reports an error afterwards.
        if (!reconnectAttempts.fail()) {
            return false
        }

        if (isReconnectionExhausted()) {
            abandonReconnection()
        } else if (reconnectAttempts.shouldReportFailure(isMapInProgress)) {
            roomScene?.chat?.onSystemChatMessage("Failed to reconnect, trying again in 5 seconds...", "#FFBFBF")
        }

        return false
    }

    fun onReconnect() {
        // Called from both the socket and the update thread, and only one of them may start a loop.
        val isStarted = synchronized(reconnectionLock) {
            val canStart = !isReconnecting && !hasGivenUp

            if (canStart) {
                isReconnecting = true
                startReconnectionLoop()
            }

            canStart
        }

        if (!isStarted) {
            log("WARNING: onReconnect() ignored, already trying to reconnect or given up.")
        }
    }

    /**
     * Starts the loop that reconnects to the room. Must be called with [reconnectionLock] held.
     */
    private fun startReconnectionLoop() {
        // Cancel any leftover job from a previous session and create a fresh scope with an
        // explicit SupervisorJob so the scope itself can be canceled if needed.
        reconnectionJob?.cancel()
        reconnectionJob = null

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        reconnectionScope = scope

        reconnectAttempts.reset()
        reconnectionStartTimeMS = System.currentTimeMillis()
        lastAttemptResponseTimeMS = 0L

        reconnectionJob = scope.launch {

            while (isReconnecting) {
                val currentTime = System.currentTimeMillis()

                // There is no limit during a map, so the limits count from the end of it.
                if (isMapInProgress) {
                    reconnectionStartTimeMS = currentTime
                    reconnectAttempts.resetCount()
                }

                // Out of attempts or time — delegate to the shared exit path.
                if (isReconnectionExhausted()) {
                    abandonReconnection()
                    return@launch
                }

                // Still waiting for the server to respond to the last attempt.
                // If 8 seconds pass with no response (connect_error, disconnect, or initialConnection), treat it as a
                // failure so the loop can retry rather than burning the entire window on one unresponsive socket.
                if (reconnectAttempts.isPending) {
                    if (currentTime - attemptStartTimeMS >= 8000) {
                        onReconnectAttempt(false)
                    } else {
                        delay(250.milliseconds)
                    }

                    continue
                }

                // Inter-attempt cooldown: sleep for the exact remaining time rather than
                // busy-spinning until the 5-second window has elapsed.
                val msSinceLastResponse = currentTime - lastAttemptResponseTimeMS
                if (msSinceLastResponse < 5000) {
                    delay((5000 - msSinceLastResponse).milliseconds)
                    continue
                }

                // Snapshot room once — it can be nulled on another thread by teardownSession()
                // between the isReconnecting guard above and the connectToRoom call below.
                val room = room ?: run {
                    abandonReconnection()
                    return@launch
                }

                // Pending before connecting, as the socket can report its outcome before connectToRoom returns.
                reconnectAttempts.start()

                try {
                    RoomAPI.connectToRoom(
                        roomId = room.id,
                        userId = OnlineManager.getInstance().userId,
                        gameSessionId = OnlineManager.getInstance().sessionId,
                        roomPassword = RoomAPI.lastRoomPassword,
                        multiplayerSessionID = room.sessionID,
                        lastChatId = session.lastChatId,
                    )

                    attemptStartTimeMS = System.currentTimeMillis()
                } catch (e: Exception) {
                    log(e)

                    // In this case the client didn't even succeed while creating the socket.
                    onReconnectAttempt(false)
                }

                // Given up on or left while connecting, possibly before there was a new socket to close.
                if (!isActive) {
                    RoomAPI.disconnect()
                    return@launch
                }

                // Always yield after each iteration to avoid busy-spinning.
                delay(250.milliseconds)
            }
        }
    }


    // Logging

    @JvmStatic
    fun initLog() {
        logger.init()
    }

    @JvmStatic
    fun log(text: String) {
        logger.log(text)
    }

    @JvmStatic
    fun log(e: Throwable) {
        logger.log(e)
    }

    @JvmStatic
    fun flushLog() {
        logger.flush()
    }
}