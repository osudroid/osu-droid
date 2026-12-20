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
import com.reco1l.framework.Color4
import com.reco1l.framework.math.Vec4
import com.osudroid.ui.v2.hud.GameplayHUD
import com.osudroid.ui.v2.hud.HUDElement
import com.osudroid.ui.v2.hud.HUDElementSkinData
import org.anddev.andengine.engine.camera.Camera
import org.anddev.andengine.input.touch.TouchEvent
import ru.nsu.ccfit.zuev.osu.ResourceManager
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.min

class HUDElementPreview(private val element: HUDElement, val hud: GameplayHUD): Container() {


    private val label = Text().apply {
        font = ResourceManager.getInstance().getFont("smallFont")
        anchor = Anchor.BottomLeft
        origin = Anchor.BottomLeft
        text = element.name
        color = Color4.White
    }

    init {
        width = fill()
        height = 120f.px
        padding = Padding(12f.px)
        scaleCenterX = 0.5f
        scaleCenterY = 0.5f

        background = Box().apply {
            color = Color4(0xFF363653)
            radius = CornerRadius((12f).px)
        }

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

    override fun onManagedDraw(gl: GL10, camera: Camera) {

        // Scaling the element inside the box
        element.setScaleCenter(0f, 0f)

        if (element.width > element.height) {
            element.scale = min(1f, innerWidth / element.width)
        } else {
            element.setScale(min(1f, (innerHeight - label.height) / element.height))
        }


        super.onManagedDraw(gl, camera)
    }

    //region Input handling
    private var initialX = 0f
    private var initialY = 0f

    override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float): Boolean {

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