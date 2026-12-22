package com.osudroid.ui.v2.hud.editor

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import android.graphics.PointF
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
import com.reco1l.framework.math.Vec4
import com.osudroid.ui.v2.hud.GameplayHUD
import com.osudroid.ui.v2.hud.HUDElements
import com.osudroid.ui.v2.hud.IGameplayEvents
import com.osudroid.beatmaps.constants.HitObjectType
import com.osudroid.beatmaps.hitobjects.HitObject
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2
import kotlin.reflect.full.primaryConstructor

class HUDElementSelector(private val hud: GameplayHUD) : Container(), IGameplayEvents {


    /**
     * Whether the element selector is expanded.
     */
    val isExpanded
        get() = translationX.resolve(0f) >= 0f


    private val elements = HUDElements.entries.map { it.type.primaryConstructor!!.call() }

    private val elementList = ScrollableContainer().apply {

        scrollAxes = Axis.Y
        height = fill()
        width = SELECTOR_WIDTH.px

        background = Background.Color(Color3(0x1E1E2E).alpha(1f))

        +(LinearContainer().apply {
            width = fill()
            padding = Padding(16f.px)
            spacing = 12f.px
            orientation = Orientation.Vertical

            elements.forEach { element ->
                +(HUDElementPreview(element, hud))
            }
        })

    }


    init {
        height = fill()
        padding = coverParentPadding()

        // Moved by its translation, which Verktex's moveToX animates.
        translationX = (-SELECTOR_WIDTH).px

        // The button to show/hide the element selector
        +(object : Container() {

            init {
                background = Background.Color(Color3(0x181825).alpha(1f))
                radius = CornerRadius((BUTTON_RADIUS).px)

                setSize(BUTTON_WIDTH, 150f)
                x = (SELECTOR_WIDTH - BUTTON_RADIUS).px

                anchor = Anchor.CenterLeft
                origin = Anchor.CenterLeft

                +(Text().apply {
                    rotationZ = -90f
                    anchor = Anchor.Center
                    origin = Anchor.Center
                    font = ResourceManager.getInstance().getFont("smallFont")
                    text = "Elements"

                    x = (BUTTON_RADIUS / 2).px
                })
            }

            private val areaTouch = AreaTouchHandler(this) { event, _, _ -> onAreaTouched(event) }

            override fun onInputEvent(event: InputEvent): Boolean {
                return super.onInputEvent(event) || areaTouch.handle(event)
            }

            fun onAreaTouched(event: PointerEvent): Boolean {

                if (event.isActionDown) {
                    return true
                }

                if (event.isActionUp) {
                    if (isExpanded) {
                        collapse()
                    } else {
                        expand()
                    }
                    return false
                }
                return false
            }

        })

        +(elementList)
    }


    fun expand() {
        if (isExpanded) {
            return
        }

        hud.selected = null

        clearTransforms()
        elementList.isVisible = true
        moveToX(0f, 0.2f)
    }

    fun collapse() {
        if (!isExpanded) {
            return
        }
        clearTransforms()
        moveToX(-SELECTOR_WIDTH, 0.2f).after { elementList.isVisible = false }
    }


    //region Gameplay Events

    override fun onNoteHit(statistics: StatisticV2) {
        elements.forEach { it.onNoteHit(statistics) }
    }

    override fun onBreakStateChange(isBreak: Boolean) {
        elements.forEach { it.onBreakStateChange(isBreak) }
    }

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        elements.forEach { it.onGameplayUpdate(gameScene, secondsElapsed) }
    }

    override fun onGameplayTouchDown(time: Float) {
        elements.forEach { it.onGameplayTouchDown(time) }
    }

    override fun onHitObjectLifetimeStart(obj: HitObject) {
        elements.forEach { it.onHitObjectLifetimeStart(obj) }
    }

    override fun onAccuracyRegister(type: HitObjectType, accuracy: Float) {
        elements.forEach { it.onAccuracyRegister(type, accuracy) }
    }

    override fun onAimJudgement(objectPosition: PointF, cursorPosition: PointF, objectRadius: Float) {
        elements.forEach { it.onAimJudgement(objectPosition, cursorPosition, objectRadius) }
    }

    override fun onSeek() {
        elements.forEach { it.onSeek() }
    }

    //endregion


    companion object {

        const val SELECTOR_WIDTH = 340f
        const val BUTTON_WIDTH = 48f
        const val BUTTON_RADIUS = 12f

    }

}

