package com.osudroid.ui.v2.hud.editor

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
import com.osudroid.ui.v2.hud.HUDElement
import com.osudroid.ui.v2.hud.HUDElementSkinData
import ru.nsu.ccfit.zuev.osu.ResourceManager
import kotlin.math.abs
import kotlin.math.min

class HUDElementPreview(private val element: HUDElement, val hud: GameplayHUD): Container() {


    private val label = Text().apply {
        font = ResourceManager.getInstance().getFont("smallFont")
        anchor = Anchor.BottomLeft
        origin = Anchor.BottomLeft
        text = element.name
        color = Colors.White
    }

    init {
        width = fill()
        height = 120f.px
        padding = Padding(12f.px)
        scaleOrigin = Anchor.Center

        background = Background.Color(Color3(0x363653).alpha(1f))
        radius = CornerRadius((12f).px)

        +(element)
        +(label)
        element.setSkinData(
            HUDElementSkinData(
                type = element::class,
                anchor = Anchor.TopLeft,
                origin = Anchor.TopLeft,
            )
        )
    }

    override fun onMeasure(parentConstraints: LayoutConstraints, contentConstraints: LayoutConstraints): Vec2 {
        val size = super.onMeasure(parentConstraints, contentConstraints)

        // The element has its own size even when it's larger than the box, it's scaled to fit below. Only what fills the
        // box is limited to it.
        val constraints = contentConstraints.loosen()

        element.measure(constraints.copy(
            maxWidth = if (element.width is Dimension.AvailableSizeFraction) constraints.maxWidth else Float.POSITIVE_INFINITY,
            maxHeight = if (element.height is Dimension.AvailableSizeFraction) constraints.maxHeight else Float.POSITIVE_INFINITY
        ))
        return size
    }

    override fun onUpdate(clock: FrameClock) {

        // Scaling the element inside the box
        element.scaleOrigin = Anchor.TopLeft

        val elementWidth = element.bounds.width
        val elementHeight = element.bounds.height

        if (elementWidth > 0f && elementHeight > 0f) {
            if (elementWidth > elementHeight) {
                element.scale = min(1f, innerWidth / elementWidth)
            } else {
                element.scale = min(1f, (innerHeight - label.bounds.height) / elementHeight)
            }
        }

        super.onUpdate(clock)
    }

    //region Input handling
    private var initialX = 0f
    private var initialY = 0f

    private val areaTouch = AreaTouchHandler(this, followsUnconsumedPress = true, ::onAreaTouched)

    override fun onInputEvent(event: InputEvent): Boolean {
        return areaTouch.handle(event)
    }

    private fun onAreaTouched(event: PointerEvent, localX: Float, localY: Float): Boolean {

        if (event.isActionDown) {
            initialX = localX
            initialY = localY
        }

        if (event.isActionUp) {

            if (abs(localX - initialX) < 1f && abs(localY - initialY) < 1f) {
                clearTransforms()
                transformSequence {
                    scaleTo(0.9f, 0.1f)
                    then()
                    scaleTo(1f, 0.1f)
                }
                hud.addElement(HUDElementSkinData(element::class))
                hud.elementSelector?.collapse()
            }
        }

        return false
    }
    //endregion

}