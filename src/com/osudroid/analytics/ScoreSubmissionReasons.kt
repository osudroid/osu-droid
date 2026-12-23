package com.osudroid.analytics

import java.net.SocketTimeoutException
import ru.nsu.ccfit.zuev.osu.online.PostBuilder

/**
 * Why a score was not submitted.
 *
 * @property code The value of the event's `reason` parameter.
 * @property isReported Whether skipping for this reason is logged.
 */
enum class ScoreSubmissionSkipReason(val code: String, val isReported: Boolean = true) {
    NoteCountMismatch("note_count_mismatch"),
    OnlineModeOff("online_mode_off", false),
    NotLoggedIn("not_logged_in"),
    MultiplayerSubmitOff("multiplayer_submit_off"),
    UnrankedMod("unranked_mod"),
    SliderLockRemoved("slider_lock_removed")
}

/**
 * Why a score submission failed.
 *
 * @property code The value of the event's `reason` parameter.
 */
enum class ScoreSubmissionFailReason(val code: String) {
    InvalidScore("invalid_score"),
    AttestationNotReady("attestation_not_ready"),
    ReplayMissing("replay_missing"),
    SigningFailed("signing_failed"),
    NotSent("not_sent"),
    TimedOut("timed_out"),
    ConnectionLost("connection_lost"),
    Rejected("rejected"),
    EmptyResponse("empty_response"),
    InvalidResponse("invalid_response")
}

/**
 * Determines why a score must not be submitted.
 *
 * @param wantsOnline Whether online mode is on in the settings.
 * @param isOnline Whether the game is online right now.
 * @return The first reason that applies, or `null` if the score should be submitted.
 */
fun resolveScoreSubmissionSkipReason(
    wantsOnline: Boolean,
    isOnline: Boolean,
    isMultiplayer: Boolean,
    submitsOnMultiplayer: Boolean,
    hasUnrankedMod: Boolean,
    isSliderLockRemoved: Boolean
) = when {
    !isOnline && !wantsOnline -> ScoreSubmissionSkipReason.OnlineModeOff
    !isOnline -> ScoreSubmissionSkipReason.NotLoggedIn
    isMultiplayer && !submitsOnMultiplayer -> ScoreSubmissionSkipReason.MultiplayerSubmitOff
    hasUnrankedMod -> ScoreSubmissionSkipReason.UnrankedMod
    isSliderLockRemoved -> ScoreSubmissionSkipReason.SliderLockRemoved
    else -> null
}

/**
 * Determines why a submission failed from the exception its request threw.
 */
fun resolveScoreSubmissionFailReason(e: PostBuilder.RequestException) = when {
    e.wasNotSent() -> ScoreSubmissionFailReason.NotSent
    e.cause is SocketTimeoutException -> ScoreSubmissionFailReason.TimedOut
    else -> ScoreSubmissionFailReason.ConnectionLost
}
