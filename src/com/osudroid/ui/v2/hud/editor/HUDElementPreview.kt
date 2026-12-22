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
import kotlin.math.min

class HUDElementPreview(private val element: HUDElement, val hud: GameplayHUD): ClickableContainer() {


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
        // The element has its own size even when it's larger than the box, it's scaled to fit below.
        limitsChildren = false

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

        // The list scrolls when it's dragged, cancelling the press.
        onActionUp = {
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

    override fun onUpdate(clock: FrameClock) {

        // Scaling the element inside the box
        element.scaleOrigin = Anchor.TopLeft

        val elementWidth = element.bounds.width
        val elementHeight = element.bounds.height

        if (elementWidth > 0f && elementHeight > 0f) {
            val innerWidth = bounds.width - layoutPadding.x - layoutPadding.z
            val innerHeight = bounds.height - layoutPadding.y - layoutPadding.w

            if (elementWidth > elementHeight) {
                element.scale = min(1f, innerWidth / elementWidth)
            } else {
                element.scale = min(1f, (innerHeight - label.bounds.height) / elementHeight)
            }
        }

        super.onUpdate(clock)
    }

}
