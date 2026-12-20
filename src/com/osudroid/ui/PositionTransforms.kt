@file:JvmName("PositionTransforms")

package com.osudroid.ui

import com.reco1l.verktex.data.Dimension
import com.reco1l.verktex.data.px
import com.reco1l.verktex.math.Easing
import com.reco1l.verktex.ui.AnimatableFloat
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.Transform
import com.reco1l.verktex.ui.animate
import java.util.WeakHashMap

// Verktex's moveTo animates a component's translation. The old engine's move modifiers moved its position instead,
// which code reads back: these animate the position, in pixels, through Component.animate.

private class PositionProperty(private val component: Component, private val horizontal: Boolean) : AnimatableFloat {
    override var value: Float
        get() = if (horizontal) component.position.x else component.position.y
        set(value) {
            if (horizontal) component.x = value.px else component.y = value.px
        }
}

// The properties identify what a transform animates, so each component keeps the same two.
private val positionProperties = WeakHashMap<Component, Pair<AnimatableFloat, AnimatableFloat>>()

private fun Component.positionProperties() = synchronized(positionProperties) {
    positionProperties.getOrPut(this) { PositionProperty(this, true) to PositionProperty(this, false) }
}

/**
 * The position on the X axis as an animatable property.
 */
val Component.positionXProperty: AnimatableFloat
    get() = positionProperties().first

/**
 * The position on the Y axis as an animatable property.
 */
val Component.positionYProperty: AnimatableFloat
    get() = positionProperties().second

/**
 * Animates the position on the X axis to [value] pixels, as the old engine's `MoveXModifier`.
 */
@JvmOverloads
fun Component.positionXTo(value: Float, duration: Float = 0f, easing: Easing = Easing.None): Transform =
    animate(positionXProperty, value, duration, easing)

/**
 * Animates the position on the Y axis to [value] pixels, as the old engine's `MoveYModifier`.
 */
@JvmOverloads
fun Component.positionYTo(value: Float, duration: Float = 0f, easing: Easing = Easing.None): Transform =
    animate(positionYProperty, value, duration, easing)

/**
 * Animates the position to [x], [y] pixels, as the old engine's `MoveModifier`. Returns the transform on the Y axis,
 * which ends with the one on the X axis.
 */
@JvmOverloads
fun Component.positionTo(x: Float, y: Float, duration: Float = 0f, easing: Easing = Easing.None): Transform {
    positionXTo(x, duration, easing)
    return positionYTo(y, duration, easing)
}

// The old engine's width and height modifiers animated a size in pixels; the size of a Verktex component is a
// dimension, animated here as a fixed one.

private class SizeProperty(private val component: Component, private val horizontal: Boolean) : AnimatableFloat {
    override var value: Float
        get() {
            val dimension = if (horizontal) component.width else component.height
            return (dimension as? Dimension.Fixed)?.toPixels()
                ?: if (horizontal) component.bounds.width else component.bounds.height
        }
        set(value) {
            if (horizontal) component.width = value.px else component.height = value.px
        }
}

private val sizeProperties = WeakHashMap<Component, Pair<AnimatableFloat, AnimatableFloat>>()

private fun Component.sizeProperties() = synchronized(sizeProperties) {
    sizeProperties.getOrPut(this) { SizeProperty(this, true) to SizeProperty(this, false) }
}

/**
 * Animates the width of this component to [value] pixels.
 */
@JvmOverloads
fun Component.widthTo(value: Float, duration: Float = 0f, easing: Easing = Easing.None) =
    animate(sizeProperties().first, value, duration, easing)

/**
 * Animates the height of this component to [value] pixels.
 */
@JvmOverloads
fun Component.heightTo(value: Float, duration: Float = 0f, easing: Easing = Easing.None) =
    animate(sizeProperties().second, value, duration, easing)
