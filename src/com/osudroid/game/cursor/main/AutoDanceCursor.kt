package com.osudroid.game.cursor.main

import com.osudroid.math.Interpolation
import ru.nsu.ccfit.zuev.osu.game.GameObject
import ru.nsu.ccfit.zuev.osu.game.GameObjectListener
import ru.nsu.ccfit.zuev.osu.game.GameplaySpinner
import ru.nsu.ccfit.zuev.osu.game.cursor.main.AutoCursor
import kotlin.math.*

/** An [AutoCursor] that moves between hit objects on half-circle arcs, alternating left and right. */
class AutoDanceCursor : AutoCursor() {

    // move state
    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f

    /** Accumulated elapsed time (seconds) since the current move started. */
    private var moveElapsed = 0f

    /** Total duration (seconds) allowed for the current move. */
    private var moveDuration = 0f

    /**
     * Incremented each time a new move target is issued.
     * Parity (even / odd) determines the arc direction.
     */
    private var danceFrameIndex = 0

    /** Whether we are currently interpolating a dance move. */
    private var isDancing = false

    /** Stores the move for [update], which positions the cursor each frame instead of the parent's animation. */
    override fun moveToObject(obj: GameObject?, secPassed: Float, listener: GameObjectListener) {
        if (obj == null || currentObjectId == obj.id) {
            return
        }

        val targetX = obj.position.x
        var targetY = obj.position.y

        var deltaT = obj.hitTime - secPassed

        if (obj is GameplaySpinner) {
            targetY += 50f
        }

        currentObjectId = obj.id

        if (deltaT < 0.085f && obj !is GameplaySpinner) {
            deltaT = 0.085f
        }

        // Record from/to for arc interpolation.
        fromX = x
        fromY = y
        toX = targetX
        toY = targetY

        moveDuration = deltaT
        moveElapsed = 0f
        isDancing = true
        danceFrameIndex++

        // Stop the inherited easing modifier so it cannot interfere.
        clearEntityModifiers()

        // Immediately notify so that flashlight / other listeners know the destination.
        listener.onUpdatedAutoCursor(targetX, targetY)
    }

    /**
     * Advances the dance arc interpolation every frame and positions the cursor accordingly.
     */
    override fun update(pSecondsElapsed: Float) {
        if (isDancing && moveDuration > 0f) {
            moveElapsed += pSecondsElapsed

            val blend = (moveElapsed / moveDuration).coerceAtMost(1.0f)

            var x = Interpolation.linear(fromX, toX, blend)
            var y = Interpolation.linear(fromY, toY, blend)

            val dx = toX - fromX
            val dy = toY - fromY
            val dist = sqrt(dx * dx + dy * dy)
            val length = dist / 2f

            // Only apply the arc when the distance is large enough to look deliberate.
            if (length >= MIN_DANCE_DISTANCE) {
                // Map blend [0,1] to the sine/cosine phase angles.
                val phaseX = Interpolation.linear(Math.PI, 0.0, blend.toDouble())        // π → 0
                val phaseY = Interpolation.linear(Math.PI / 2.0, -Math.PI / 2.0, blend.toDouble()) // π/2 → -π/2

                val danceX = (sin(phaseX) * length).toFloat()
                val danceY = (cos(phaseY) * length).toFloat()

                if (danceFrameIndex % 2 == 0) {
                    x += danceX
                    y += danceY
                } else {
                    x -= danceX
                    y -= danceY
                }
            }

            setPosition(x, y)

            if (blend >= 1.0f) {
                isDancing = false
            }
        }

        // Delegate cursor sprite + trail updates and entity modifier processing.
        super.update(pSecondsElapsed)
    }

    companion object {
        /** The half distance between two objects below which the cursor moves straight, to avoid tiny loops. */
        private const val MIN_DANCE_DISTANCE = 20f
    }
}

