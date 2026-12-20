package com.osudroid.game

import android.os.SystemClock
import java.util.BitSet

import com.reco1l.verktex.input.PointerEvent

/**
 * Represents a cursor in gameplay.
 */
class Cursor {
    /**
     * Whether this [Cursor] is blocked from a [PointerEvent.Action.Down].
     */
    @JvmField
    var mouseBlocked = false

    /**
     * Whether this [Cursor] is currently pressed down.
     */
    @get:JvmName("isMouseDown")
    val mouseDown
        get() = latestEvent?.isActionDown == true || latestEvent?.isActionMove == true

    /**
     * [PointerEvent.Action.Down] [CursorEvent]s of this [Cursor] that have not been processed yet.
     */
    @JvmField
    val downEvents = ArrayList<CursorEvent>(25)

    /**
     * The index of the latest processed [CursorEvent] in [downEvents].
     */
    @JvmField
    var latestProcessedDownEventIndex = 0

    /**
     * The indices of [downEvents] that were claimed by a gameplay object.
     *
     * Without a claim, every object locked behind the claiming object would also react to the same press.
     */
    private val claimedDownEvents = BitSet()

    /**
     * [CursorEvent]s of this [Cursor] that have not been processed yet.
     */
    @JvmField
    val events = ArrayList<CursorEvent>(25)

    /**
     * The index of the latest processed [CursorEvent] in [events].
     */
    @JvmField
    var latestProcessedEventIndex = 0

    /**
     * The latest [CursorEvent] of this [Cursor], or `null` if there are no [CursorEvent]s.
     */
    var latestEvent: CursorEvent? = null
        private set

    /**
     * Whether the [CursorEvent] at the given index of [downEvents] was claimed by a gameplay object.
     *
     * @param index The index of the [CursorEvent] in [downEvents].
     */
    fun isDownEventClaimed(index: Int) = claimedDownEvents[index]

    /**
     * Claims the [CursorEvent] at the given index of [downEvents] for a gameplay object, so that other gameplay
     * objects do not react to it.
     *
     * @param index The index of the [CursorEvent] in [downEvents].
     */
    fun claimDownEvent(index: Int) = claimedDownEvents.set(index)

    /**
     * Adds a [CursorEvent] to this [Cursor].
     *
     * @param event The [CursorEvent] to add.
     */
    fun addEvent(event: CursorEvent) {
        if (events.isEmpty()) {
            // First time adding an event in this update tick.
            // Free the latest event if it exists.
            latestEvent?.release()
        }

        events.add(event)

        if (event.action == PointerEvent.Action.Down) {
            downEvents.add(event)
        }

        latestEvent = event
    }

    /**
     * Obtains the latest [PointerEvent.Action.Down] [CursorEvent].
     */
    fun getLatestDownEvent(): CursorEvent? {
        if (!events.isEmpty()) {
            for (i in events.size - 1 downTo 0) {
                val event = events[i]

                if (event.action == PointerEvent.Action.Down) {
                    return event
                }
            }
        }

        return latestEvent?.takeIf { it.action == PointerEvent.Action.Down }
    }

    /**
     * Obtains the latest non-[PointerEvent.Action.Up] [CursorEvent].
     */
    fun getLatestNonUpEvent(): CursorEvent? {
        if (!events.isEmpty()) {
            for (i in events.size - 1 downTo 0) {
                val event = events[i]

                if (event.action != PointerEvent.Action.Up) {
                    return event
                }
            }
        }

        return latestEvent?.takeIf { it.action != PointerEvent.Action.Up }
    }

    /**
     * Obtains the closest [CursorEvent] before the specified system time.
     *
     * @param systemTime The system time to search for, in the [SystemClock.uptimeMillis] time base.
     * @return The closest [CursorEvent] before [systemTime], or [latestEvent] if there are no events.
     */
    fun getClosestEventBefore(systemTime: Long): CursorEvent? {
        val size = events.size

        if (size == 0) {
            return latestEvent
        }

        var l = 0
        var r = size - 1

        while (l <= r) {
            val mid = (l + r) / 2
            val event = events[mid]

            if (event.systemTime < systemTime) {
                l = mid + 1
            } else if (event.systemTime > systemTime) {
                r = mid - 1
            } else {
                return event
            }
        }

        return if (r >= 0) events[r] else latestEvent
    }

    /**
     * Resets this [Cursor] for the next update tick.
     *
     * @param frameTime The time of the current frame, in the [SystemClock.uptimeMillis] time base.
     * @param trackElapsedTimeMs The elapsed time of the track in milliseconds.
     */
    fun reset(frameTime: Long, trackElapsedTimeMs: Float) {
        val size = events.size

        if (size == 0 && latestEvent != null) {
            // When there are no new events, update the state of the latest event to the current update tick.
            // This allows any input in the next update tick that rely on this event to function properly.
            latestEvent!!.systemTime = frameTime
            latestEvent!!.trackTime = trackElapsedTimeMs
            latestEvent!!.offset = 0.0
        }

        // The last event in the list is used as the latest event, so we don't release it.
        for (i in 0..<size - 1) {
            events[i].release()
        }

        downEvents.clear()
        claimedDownEvents.clear()
        events.clear()
        latestProcessedDownEventIndex = 0
        latestProcessedEventIndex = 0
    }
}
