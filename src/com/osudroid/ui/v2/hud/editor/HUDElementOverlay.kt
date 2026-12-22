package com.osudroid.ui.v2.hud.editor

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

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
import com.osudroid.ui.v2.hud.HUDElement
import com.osudroid.utils.updateThread
import ru.nsu.ccfit.zuev.osu.ResourceManager

class HUDElementOverlay(private val element: HUDElement) : ConstraintContainer() {


    /**
     * The position of the outline box that represents the element.
     */
    val outlinePosition
        get() = outline.position


    // Upstream an outlined box: a container with only a border here.
    private val outline = Container().apply {
        border = Border(8f.px, OUTLINE_COLOR)
    }

    private val toolbar = LinearContainer().apply {
        anchor = Anchor.TopCenter
        origin = Anchor.BottomCenter
        orientation = Orientation.Horizontal
        spacing = 4f.px
        y = (-10f).px
        // Toolbar buttons:

        +(Button("delete", Color3(0x260000)) {
            updateThread {
                element.remove()
            }
        })

        +(Button("restore") {
            element.restore()
        })

    }

    private val nameText = Text().apply {
        anchor = Anchor.BottomCenter
        origin = Anchor.TopCenter
        font = ResourceManager.getInstance().getFont("smallFont")
        color = OUTLINE_COLOR
        text = element.name
    }


    init {
        alpha = 0f
        width = fill()
        height = fill()

        +(outline)
        +(toolbar)
        +(nameText)

        addConstraint(toolbar, outline)
        addConstraint(nameText, outline)

        val topLeftTip = Tip().apply { anchor = Anchor.BottomLeft }
        val topRightTip = Tip().apply { anchor = Anchor.BottomRight }
        val bottomLeftTip = Tip().apply { anchor = Anchor.TopLeft }
        val bottomRightTip = Tip().apply { anchor = Anchor.TopRight }

        +(topLeftTip)
        +(topRightTip)
        +(bottomLeftTip)
        +(bottomRightTip)

        addConstraint(topLeftTip, outline)
        addConstraint(topRightTip, outline)
        addConstraint(bottomLeftTip, outline)
        addConstraint(bottomRightTip, outline)
    }


    /**
     * Updates the outline box to match the element's position and size.
     */
    fun updateOutline() {
        val scaledSize = element.scaledSize

        // We need to cancel scale center
        outline.position = element.anchorPosition + element.position - scaledSize * element.origin
        outline.setSize(scaledSize.x, scaledSize.y)
    }


    override fun onInputEvent(event: InputEvent): Boolean {
        if (alpha == 1f) {
            return super.onInputEvent(event)
        }
        return false
    }

    override fun onUpdate(clock: FrameClock) {
        updateOutline()

        // Ensure that the toolbar does not go out of the screen.
        if (outline.position.y - toolbar.bounds.height < 0f) {
            toolbar.anchor = Anchor.BottomCenter
            toolbar.origin = Anchor.TopCenter
        } else {
            toolbar.anchor = Anchor.TopCenter
            toolbar.origin = Anchor.BottomCenter
        }

        // Show only the tips that are not at the origin.
        forEach {
            if (it is Tip) {
                it.isVisible = it.anchor.x != element.origin.x && it.anchor.y != element.origin.y
            }
        }

        super.onUpdate(clock)
    }


    /**
     * Represents a tip in the overlay toolbar.
     */
    private inner class Tip : Container() {

        init {
            origin = Anchor.Center
            setSize(TIP_SIZE, TIP_SIZE)

            // The tip container is bigger than the actual tip in order to make it easier to touch.
            +(Box().apply {
                anchor = Anchor.Center
                origin = Anchor.Center
                color = OUTLINE_COLOR
                radius = CornerRadius((TIP_SIZE).px)
                width = fill(0.5f)
                height = fill(0.5f)
            })
        }


        // The finger dragging the tip, and where it pressed it.
        private var dragPointerId = -1
        private var dragStart = Vec2.Zero

        override fun onInputEvent(event: InputEvent): Boolean {
            if (super.onInputEvent(event)) return true
            if (event !is PointerEvent) return false

            if (event.action == PointerEvent.Action.Down) {
                dragPointerId = event.pointerId
                dragStart = toLocalSpaceFromScene(event.x, event.y)
                return true
            }

            if (event.pointerId != dragPointerId) {
                return false
            }

            if (event.action != PointerEvent.Action.Move) {
                dragPointerId = -1
                return false
            }

            val delta = toLocalSpaceFromScene(event.x, event.y) - dragStart
            val scaledSize = element.scaledSize

            // Outwards from the element's center.
            val deltaScaleX = (if (anchor.x == 0f) -delta.x else delta.x) / scaledSize.x
            val deltaScaleY = (if (anchor.y == 0f) -delta.y else delta.y) / scaledSize.y

            val scaleX = (element.scaleX + deltaScaleX).coerceIn(0.5f, 5f)
            val scaleY = (element.scaleY + deltaScaleY).coerceIn(0.5f, 5f)

            element.scale = (scaleX + scaleY) / 2f
            return true
        }
    }


    /**
     * Represents a button in the overlay toolbar.
     */
    private inner class Button(texture: String, back: Color3 = Color3(0x002626), val action: () -> Unit) : ClickableContainer() {

        init {
            setSize(BUTTON_SIZE, BUTTON_SIZE)
            scaleOrigin = Anchor.Center

            +(Box().apply {
                radius = CornerRadius((12f).px)
                color = back
                width = fill()
                height = fill()
            })

            +(Sprite().apply {
                textureRegion = ResourceManager.getInstance().getTexture(texture)
                anchor = Anchor.Center
                origin = Anchor.Center
                width = fill(0.8f)
                height = fill(0.8f)
            })

            onActionUp = {
                action()
                clearTransforms()
                transformSequence {
                    scaleTo(0.9f, 0.1f)
                    then()
                    scaleTo(1f, 0.1f)
                }
            }
        }
    }


    companion object {
        private const val TIP_SIZE = 36f
        private const val BUTTON_SIZE = 46f
        private val OUTLINE_COLOR = Color3(0xF27272)
    }

}