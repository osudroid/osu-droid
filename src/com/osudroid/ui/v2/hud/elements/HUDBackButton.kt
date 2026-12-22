package com.osudroid.ui.v2.hud.elements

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
import com.osudroid.ui.v2.hud.GameplayHUD
import com.osudroid.ui.v2.hud.HUDElement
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

        setSize(SIZE * 0.6f, SIZE * 0.6f)
    }

    // Upstream drew a white circle filling with the progress behind a dark one clearing the depth buffer, leaving a
    // ring around it.
    private val backCircle = Arc().apply {
        progress = 0f
        anchor = Anchor.Center
        origin = Anchor.Center
        color = Colors.White
        thickness = SIZE * 0.025f

        setSize(SIZE, SIZE)
    }

    private val frontCircle = Circle().apply {
        anchor = Anchor.Center
        origin = Anchor.Center
        color = Color3(0x002626)

        setSize(SIZE * 0.95f, SIZE * 0.95f)
    }


    private var holdDurationMs = 0f
        set(value) {
            field = value.coerceIn(0f, requiredPressTimeMs)

            // The progress is intentionally kept at 0 for 0 activation time to keep the button in its initial state.
            val progress = if (requiredPressTimeMs > 0) field / requiredPressTimeMs else 0f
            val scale = 1f + progress / 2f

            alpha = Interpolation.floatAt(holdDurationMs, 0.25f, 0.5f, 0f, requiredPressTimeMs, Easing.OutCubic)
            backCircle.progress = progress
            backCircle.scale = scale
            frontCircle.scale = scale
            arrow.scale = scale
        }


    private var isPressed = false

    private var pressPointerId = -1


    init {
        setSize(SIZE, SIZE)
        alpha = 0.25f

        // Components are updated with the engine's clock whatever clock paces their transforms, so the press
        // duration is real time even while the beatmap's clock is paused.

        +(frontCircle)
        +(backCircle)
        +(arrow)
    }


    override fun onUpdate(clock: FrameClock) {


        val deltaTimeSec = clock.elapsedFrameTime

        if (!isInEditMode) {
            val realMsElapsed = deltaTimeSec * 1000

            if (isPressed) {
                holdDurationMs += realMsElapsed

                if (holdDurationMs >= requiredPressTimeMs) {
                    isPressed = false
                    GlobalManager.getInstance().gameScene.pause()
                }
            } else {
                holdDurationMs -= realMsElapsed * 2
            }
        }

        super.onUpdate(clock)
    }

    override fun onInputEvent(event: InputEvent): Boolean {

        // Shown in the element selector, or moved in the editor.
        if (parent !is GameplayHUD || isInEditMode || event !is PointerEvent) {
            return super.onInputEvent(event)
        }

        if (event.action == PointerEvent.Action.Down) {
            isPressed = true
            pressPointerId = event.pointerId
            return true
        }

        if (!isPressed || event.pointerId != pressPointerId) {
            return false
        }

        // Held only while the finger stays on it.
        if (event.action != PointerEvent.Action.Move || !containsScenePoint(event.x, event.y)) {
            isPressed = false
        }
        return true
    }


    companion object {
        private const val SIZE = 72f
    }
}