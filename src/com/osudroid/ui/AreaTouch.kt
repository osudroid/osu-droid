@file:JvmName("AreaTouch")

package com.osudroid.ui

import com.reco1l.verktex.input.InputEvent
import com.reco1l.verktex.input.PointerEvent
import com.reco1l.verktex.ui.Component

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

            if (consumed) {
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
