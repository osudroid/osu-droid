@file:JvmName("BackgroundTransforms")

package com.osudroid.ui

import com.reco1l.verktex.data.Background
import com.reco1l.verktex.data.Color4
import com.reco1l.verktex.math.Easing
import com.reco1l.verktex.ui.AnimatableColor
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.animateColor
import java.util.WeakHashMap

// The old engine's backgrounds were boxes whose color was animated with colorTo. A Verktex background is an
// immutable value, so the color of a Background.Color is animated by replacing it.

private class BackgroundColorProperty(private val component: Component) : AnimatableColor {
    override var value: Color4
        get() = (component.background as? Background.Color)?.color ?: Color4.Transparent
        set(value) {
            component.background = Background.Color(value)
        }
}

// The property identifies what a transform animates, so each component keeps the same one.
private val backgroundColorProperties = WeakHashMap<Component, AnimatableColor>()

/**
 * The color of this component's background, a [Background.Color], as an animatable property.
 */
val Component.backgroundColorProperty: AnimatableColor
    get() = synchronized(backgroundColorProperties) {
        backgroundColorProperties.getOrPut(this) { BackgroundColorProperty(this) }
    }

/**
 * Animates the color of this component's background to [color].
 */
@JvmOverloads
fun Component.backgroundColorTo(color: Color4, duration: Float = 0f, easing: Easing = Easing.None) =
    animateColor(backgroundColorProperty, color, duration, easing)
