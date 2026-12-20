@file:JvmName("AreaTouch")

package com.osudroid.ui

import com.reco1l.verktex.input.InputEvent
import com.reco1l.verktex.input.PointerEvent
import com.reco1l.verktex.graphics.Texture
import com.reco1l.verktex.ui.AnimatedSprite
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.Sprite
import com.reco1l.verktex.ui.container.Container

val PointerEvent.isActionDown get() = action == PointerEvent.Action.Down
val PointerEvent.isActionMove get() = action == PointerEvent.Action.Move

/**
 * Whether the pointer was released, or its gesture cancelled by the system, which releases it the same way.
 */
val PointerEvent.isActionUp get() = action == PointerEvent.Action.Up || action == PointerEvent.Action.Cancel

/**
 * Handles a component's touches as the old engine's `onAreaTouched` got them: a press on the component, then the
 * moves and the release of that pointer, with positions in the component's space.
 *
 * Verktex gives presses only to the components under the pointer, and every other pointer event to all of them, so
 * the pointer pressed on the component is tracked here.
 */
class AreaTouchHandler(
    private val component: Component,

    /**
     * Whether the pointer is followed after a press the handler didn't consume, as the old engine went on giving an
     * area the events of a pointer it didn't consume: for a component that watches a gesture without taking it from
     * what is under it (e.g. a scrollable list).
     */
    private val followsUnconsumedPress: Boolean = false,

    private val onAreaTouched: (event: PointerEvent, localX: Float, localY: Float) -> Boolean
) {

    private var pointerId = -1

    /**
     * Gives [event] to the handler if it's one of the component's touches. Returns whether it was consumed.
     */
    fun handle(event: InputEvent): Boolean {
        if (event !is PointerEvent) {
            return false
        }

        if (event.isActionDown) {
            val local = component.toLocalSpaceFromScene(event.x, event.y)
            val consumed = onAreaTouched(event, local.x, local.y)

            if (consumed || followsUnconsumedPress) {
                pointerId = event.pointerId
            }
            return consumed
        }

        if (event.pointerId != pointerId) {
            return false
        }

        if (event.isActionUp) {
            pointerId = -1
        }

        val local = component.toLocalSpaceFromScene(event.x, event.y)
        return onAreaTouched(event, local.x, local.y)
    }
}

/**
 * A sprite getting its touches as the old engine's touch areas did, through [onAreaTouched].
 */
open class TouchSprite(texture: Texture.Region? = null) : Sprite(texture) {

    private val areaTouch = AreaTouchHandler(this) { event, x, y -> onAreaTouched(event, x, y) }

    /**
     * Called with a press on the sprite, then the moves and the release of that pointer. Returns whether the event
     * was consumed: a press that isn't leaves the pointer to what is under the sprite.
     */
    open fun onAreaTouched(event: PointerEvent, localX: Float, localY: Float): Boolean = false

    /**
     * Whether the sprite takes touches, as being a registered touch area of its scene did in the old engine.
     */
    var isTouchEnabled = true

    override fun onInputEvent(event: InputEvent): Boolean {
        return (isTouchEnabled && areaTouch.handle(event)) || super.onInputEvent(event)
    }
}

/**
 * A container getting its touches as the old engine's touch areas did, through [onAreaTouched], after its children.
 */
open class TouchContainer : Container() {

    private val areaTouch = AreaTouchHandler(this) { event, x, y -> onAreaTouched(event, x, y) }

    /**
     * Called with a press on the container no child consumed, then the moves and the release of that pointer.
     * Returns whether the event was consumed.
     */
    open fun onAreaTouched(event: PointerEvent, localX: Float, localY: Float): Boolean = false

    /**
     * Whether the container takes touches, as being a registered touch area of its scene did in the old engine. Its
     * children take theirs either way.
     */
    var isTouchEnabled = true

    override fun onInputEvent(event: InputEvent): Boolean {
        return super.onInputEvent(event) || (isTouchEnabled && areaTouch.handle(event))
    }
}

/**
 * An animated sprite getting its touches as the old engine's touch areas did, through [onAreaTouched].
 */
open class TouchAnimatedSprite(frames: List<Texture.Region>, framesPerSecond: Float) : AnimatedSprite(frames, framesPerSecond) {

    private val areaTouch = AreaTouchHandler(this) { event, x, y -> onAreaTouched(event, x, y) }

    /**
     * Called with a press on the sprite, then the moves and the release of that pointer. Returns whether the event
     * was consumed.
     */
    open fun onAreaTouched(event: PointerEvent, localX: Float, localY: Float): Boolean = false

    override fun onInputEvent(event: InputEvent): Boolean {
        return areaTouch.handle(event) || super.onInputEvent(event)
    }
}
