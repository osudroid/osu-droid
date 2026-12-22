package com.osudroid.ui.v2.hud.elements

import android.graphics.PointF
import com.osudroid.math.toRadians
import com.osudroid.ui.v2.hud.HUDElement
import com.osudroid.utils.*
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Shows where circle and slider head judgements land relative to the object's center.
 *
 * Positions are normalized against the direction from the previous object to the current one, so a consistent aim bias
 * shows up as a consistent offset regardless of approach angle.
 */
class HUDAimErrorMeter : HUDElement() {
    private val greatColor = Color3(70, 180, 220)
    private val okColor = Color3(100, 220, 40)
    private val mehColor = Color3(200, 180, 110)
    private val missColor = Color3(255, 9, 9)

    private val expiredIndicators = SynchronizedPool<Indicator>(30)
    private val activeIndicators = mutableListOf<Indicator>()

    // The hit markers, drawn under the average marker. Upstream drew a shared shape for every marker.
    private val indicatorLayer = Container().apply {
        anchor = Anchor.Center
        origin = Anchor.Center
    }

    // Added after the hit markers, so it's drawn over them.
    private val averageMarker = Container().apply {
        anchor = Anchor.Center
        origin = Anchor.Center
        setSize(AVERAGE_MARKER_SIZE, AVERAGE_MARKER_SIZE)

        box {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(AVERAGE_MARKER_SIZE, AVERAGE_MARKER_THICKNESS)
            color = Colors.White
        }

        box {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(AVERAGE_MARKER_SIZE, AVERAGE_MARKER_THICKNESS)
            rotationZ = 90f
            color = Colors.White
        }
    }

    // Scratch fields reused every judgement to avoid Vec2/PointF allocations in this hot path.
    private var hitPositionX = 0f
    private var hitPositionY = 0f

    private var hasAveragePosition = false
    private var averagePositionX = 0f
    private var averagePositionY = 0f

    private var hasLastObjectPosition = false
    private var lastObjectPositionX = 0f
    private var lastObjectPositionY = 0f


    init {
        setSize(SIZE, SIZE)

        circle {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(SIZE * INNER_PORTION, SIZE * INNER_PORTION)
            color = Color3(128, 128, 128)
            alpha = 0.3f
        }

        arc {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(SIZE * INNER_PORTION, SIZE * INNER_PORTION)
            thickness = LINE_THICKNESS
            color = Colors.White
        }

        // Cross background
        // Cardinal guides at higher opacity
        +createCrossGuide(0f, LINE_THICKNESS, 0.5f)
        +createCrossGuide(90f, LINE_THICKNESS, 0.5f)
        // Diagonal guides at lower opacity
        +createCrossGuide(45f, LINE_THICKNESS / 2f, 0.2f)
        +createCrossGuide(135f, LINE_THICKNESS / 2f, 0.2f)

        // Arrow background
        // A fixed 45-degree reference axis for the normalized flow direction, with a chevron tip at one end.
        val shaftLength = SIZE * (INNER_PORTION + 0.2f)

        container {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(SIZE, SIZE)
            rotationZ = 45f

            box {
                anchor = Anchor.Center
                origin = Anchor.Center
                setSize(LINE_THICKNESS, shaftLength)
                color = Colors.White
                alpha = 0.7f
            }

            // Chevron tip
            // Each wing hangs down from the shaft's tip point (its own top-center, used as the rotation
            // pivot) and is splayed outwards by rotating around that point.
            box {
                anchor = Anchor.Center
                origin = Anchor.TopCenter
                setSize(LINE_THICKNESS, ARROW_TIP_LENGTH)
                y = (-shaftLength / 2f).px
                rotationZ = -45f
                color = Colors.White
                alpha = 0.7f
            }

            box {
                anchor = Anchor.Center
                origin = Anchor.TopCenter
                setSize(LINE_THICKNESS, ARROW_TIP_LENGTH)
                y = (-shaftLength / 2f).px
                rotationZ = 45f
                color = Colors.White
                alpha = 0.7f
            }
        }

        +indicatorLayer
        +averageMarker
    }

    private fun createCrossGuide(rotationDegrees: Float, thickness: Float, guideAlpha: Float) = Box().apply {
        anchor = Anchor.Center
        origin = Anchor.Center
        setSize(thickness, SIZE * INNER_PORTION * 0.9f)
        rotationZ = rotationDegrees
        color = Colors.White
        alpha = guideAlpha
    }

    override fun onAimJudgement(objectPosition: PointF, cursorPosition: PointF, objectRadius: Float) {
        if (objectRadius <= 0f) {
            return
        }

        computeHitPosition(objectPosition, cursorPosition, objectRadius)

        val distance = hypot(hitPositionX, hitPositionY)

        val color = when {
            distance >= 0.5f * INNER_PORTION -> missColor
            distance >= 0.35f * INNER_PORTION -> mehColor
            distance >= 0.2f * INNER_PORTION -> okColor
            else -> greatColor
        }

        val indicator = expiredIndicators.acquire() ?: Indicator()

        indicator.setPosition(hitPositionX * SIZE, hitPositionY * SIZE)
        indicator.color = color
        indicator.alpha = 1f

        if (indicator.parent == null) {
            indicatorLayer += indicator
        }

        activeIndicators.add(indicator)

        if (hasAveragePosition) {
            averagePositionX = hitPositionX * 0.1f + averagePositionX * 0.9f
            averagePositionY = hitPositionY * 0.1f + averagePositionY * 0.9f
        } else {
            averagePositionX = hitPositionX
            averagePositionY = hitPositionY
            hasAveragePosition = true
        }

        // Verktex moves the translation, the marker's position stays at the center.
        averageMarker.translateTo(
            averagePositionX * SIZE,
            averagePositionY * SIZE,
            AVERAGE_MARKER_MOVE_DURATION,
            Easing.OutQuint
        )

        lastObjectPositionX = objectPosition.x
        lastObjectPositionY = objectPosition.y
        hasLastObjectPosition = true
    }

    /**
     * Rotates the hit offset so that the previous-to-current object flow direction always points along a fixed
     * 45-degree axis, falling back to a raw (unrotated) offset for the very first judgement of a play.
     */
    private fun computeHitPosition(objectPosition: PointF, cursorPosition: PointF, objectRadius: Float) {
        if (hasLastObjectPosition) {
            val angle1 = atan2(objectPosition.y - cursorPosition.y, cursorPosition.x - objectPosition.x)
            val angle2 = atan2(objectPosition.y - lastObjectPositionY, lastObjectPositionX - objectPosition.x)
            val finalAngle = angle2 - angle1

            val normalizedDistance =
                hypot(cursorPosition.x - objectPosition.x, cursorPosition.y - objectPosition.y) / objectRadius

            val rotatedAngle = finalAngle - 45f.toRadians()

            hitPositionX = -normalizedDistance * cos(rotatedAngle) * (INNER_PORTION / 2f)
            hitPositionY = -normalizedDistance * sin(rotatedAngle) * (INNER_PORTION / 2f)
        } else {
            hitPositionX = (cursorPosition.x - objectPosition.x) / objectRadius * (INNER_PORTION / 2f)
            hitPositionY = (cursorPosition.y - objectPosition.y) / objectRadius * (INNER_PORTION / 2f)
        }

        hitPositionX = hitPositionX.coerceIn(-0.5f, 0.5f)
        hitPositionY = hitPositionY.coerceIn(-0.5f, 0.5f)
    }

    override fun onSeek() {
        // Note that this only clears current active indicators. While reconstructing indicators that should still be
        // active is possible, it is not worth the complexity.
        activeIndicators.forEach {
            if (!it.isRecycled) {
                it.removeSelf()
                expiredIndicators.release(it)
            }
        }

        activeIndicators.clear()

        hasAveragePosition = false
        hasLastObjectPosition = false

        // Snap back to center immediately rather than animating from the pre-seek position (which is now stale).
        averageMarker.clearTransforms()
        averageMarker.translationX = 0f.px
        averageMarker.translationY = 0f.px
    }

    //region Indicator update

    override fun onUpdate(clock: FrameClock) {
        // Expired indicators remove themselves.
        for (i in activeIndicators.indices.reversed()) {
            activeIndicators.getOrNull(i)?.updateIndicator()
        }

        super.onUpdate(clock)
    }

    //endregion

    // An "X" hit marker.
    private inner class Indicator : Container(), IPoolable {
        override var isRecycled = false

        init {
            anchor = Anchor.Center
            origin = Anchor.Center

            for (angle in arrayOf(-45f, 45f)) {
                box {
                    anchor = Anchor.Center
                    origin = Anchor.Center
                    setSize(HIT_MARKER_SIZE, HIT_MARKER_THICKNESS)
                    rotationZ = angle
                }
            }
        }

        fun updateIndicator() {
            if (alpha > 0f) {
                alpha -= ALPHA_DECAY
            }

            if (alpha <= 0f) {
                alpha = 0f
                removeSelf()
                expiredIndicators.release(this)
                activeIndicators.remove(this)
            }
        }
    }

    companion object {
        private const val SIZE = 125f
        private const val INNER_PORTION = 0.85f
        private const val LINE_THICKNESS = 2.5f
        private const val ARROW_TIP_LENGTH = 12f

        private const val HIT_MARKER_SIZE = 9f
        private const val HIT_MARKER_THICKNESS = 2f

        private const val AVERAGE_MARKER_SIZE = 15f
        private const val AVERAGE_MARKER_THICKNESS = 3f
        private const val AVERAGE_MARKER_MOVE_DURATION = 0.8f

        // Fades a marker out over ~5 seconds, assuming a 60 FPS update rate.
        private const val ALPHA_DECAY = 1f / 300f
    }
}
