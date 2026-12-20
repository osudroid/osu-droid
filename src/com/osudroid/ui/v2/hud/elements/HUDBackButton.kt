package com.osudroid.ui.v2.hud.elements

import com.edlplan.framework.easing.Easing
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
import com.reco1l.framework.Color4
import com.reco1l.framework.Interpolation
import com.osudroid.ui.v2.hud.HUDElement
import org.anddev.andengine.input.touch.TouchEvent
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager

class HUDBackButton : HUDElement() {

    override val shouldBeShown = true

    private val requiredPressTimeMs = Config.getBackButtonPressTime().toFloat()

    private val arrow = Sprite().apply {
        textureRegion = ResourceManager.getInstance().getTexture("back-arrow")
        anchor = Anchor.Center
        origin = Anchor.Center

        relativeSizeAxes = Axes.Both
        setSize(0.6f, 0.6f)
    }

    private val backCircle = Circle().apply {
        setPortion(0f)
        anchor = Anchor.Center
        origin = Anchor.Center
        color = Color4.White
        depthInfo = DepthInfo.Default

        relativeSizeAxes = Axes.Both
        setSize(1f, 1f)
    }

    private val frontCircle = Circle().apply {
        anchor = Anchor.Center
        origin = Anchor.Center
        color = Color4(0xFF002626)
        clearInfo = ClearInfo.ClearDepthBuffer
        depthInfo = DepthInfo.Less

        relativeSizeAxes = Axes.Both
        setSize(0.95f, 0.95f)
    }


    private var holdDurationMs = 0f
        set(value) {
            field = value.coerceIn(0f, requiredPressTimeMs)

            // The progress is intentionally kept at 0 for 0 activation time to keep the button in its initial state.
            val progress = if (requiredPressTimeMs > 0) field / requiredPressTimeMs else 0f
            val scale = 1f + progress / 2f

            alpha = Interpolation.floatAt(holdDurationMs, 0.25f, 0.5f, 0f, requiredPressTimeMs, Easing.OutCubic)
            backCircle.setPortion(progress)
            backCircle.setScale(scale)
            frontCircle.setScale(scale)
            arrow.setScale(scale)
        }


    private var isPressed = false


    init {
        setSize(SIZE, SIZE)
        alpha = 0.25f

        // The HUD layer may be attached to the beatmap's clock, which can be paused at any time. When that happens,
        // this back button will never be pressable. For this reason, we use the engine's update clock.
        // We will not inherit the beatmap clock's rate, but this is fine since the press duration is based on real
        // time, not game time.
        clock = UIEngine.current.clock
        processCustomClock = false

        +(frontCircle)
        +(backCircle)
        +(arrow)
    }


    override fun onManagedUpdate(deltaTimeSec: Float) {

        if (!isInEditMode) {
            val realMsElapsed = deltaTimeSec * 1000

            if (isPressed) {
                holdDurationMs += realMsElapsed

                if (holdDurationMs >= requiredPressTimeMs) {
                    isPressed = false
                    GlobalManager.getInstance().gameScene.pause()
                    (parent as Component).invalidate(InvalidationFlag.InputBindings)
                }
            } else {
                holdDurationMs -= realMsElapsed * 2
            }
        }

        super.onManagedUpdate(deltaTimeSec)
    }

    override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float): Boolean {

        if (isInEditMode) {
            return super.onAreaTouched(event, localX, localY)
        }

        if (event.isActionDown) {
            isPressed = true
            return true
        }

        if (event.isActionMove) {
            if (isPressed) {
                if (localX <= 0f || localY <= 0f || localX >= width || localY >= height) {
                    isPressed = false
                }
                return true
            }
        }

        if (event.isActionUp) {
            if (isPressed) {
                isPressed = false
                return true
            }
        }

        return false
    }


    companion object {
        private const val SIZE = 72f
    }
}