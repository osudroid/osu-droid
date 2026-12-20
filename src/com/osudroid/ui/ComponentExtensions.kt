@file:JvmName("ComponentExtensions")

package com.osudroid.ui

import androidx.annotation.StringRes
import com.reco1l.verktex.data.LayoutConstraints
import com.reco1l.verktex.data.Vec2
import com.reco1l.verktex.data.px
import com.reco1l.verktex.ui.Badge
import com.reco1l.verktex.ui.Button
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.container.Container
import com.reco1l.verktex.ui.LabeledBadge
import com.reco1l.verktex.ui.TextButton
import com.reco1l.verktex.ui.text.Text
import ru.nsu.ccfit.zuev.osu.helper.StringTable

// What the old pseudo-engine's components had, over Verktex's, for code that placed components by pixels.

/**
 * The component's position in pixels, relative to its anchor, as the old engine's `position`.
 */
var Component.position: Vec2
    get() {
        val parent = parent
        return Vec2(x.resolve(parent?.bounds?.width ?: 0f), y.resolve(parent?.bounds?.height ?: 0f))
    }
    set(value) = setPosition(value.x, value.y)

/**
 * The size the component was laid out with, as the old engine's `size`.
 */
val Component.size: Vec2
    get() = Vec2(bounds.width, bounds.height)

/**
 * Where the component's anchor is in its parent, as the old engine's `anchorPosition`.
 */
val Component.anchorPosition: Vec2
    get() {
        val parent = parent ?: return Vec2.Zero
        return Vec2(parent.bounds.width, parent.bounds.height) * anchor
    }

/**
 * The position of the component's top-left corner in its parent, as the old engine's `drawX`/`drawY`.
 */
val Component.drawPosition: Vec2
    get() = Vec2(bounds.x, bounds.y)

/**
 * Sets the position from pixels, as the old engine's `setX`.
 */
fun Component.setX(value: Float) {
    x = value.px
}

/**
 * Sets the position from pixels, as the old engine's `setY`.
 */
fun Component.setY(value: Float) {
    y = value.px
}

/**
 * The size with the scale applied, as the old engine's `transformedSize`.
 */
val Component.transformedWidth: Float
    get() = bounds.width * scaleX

val Component.transformedHeight: Float
    get() = bounds.height * scaleY

/**
 * The size minus the padding, as the old engine's `innerWidth`/`innerHeight`.
 */
val Component.innerWidth: Float
    get() = bounds.width - layoutPadding.x - layoutPadding.z

val Component.innerHeight: Float
    get() = bounds.height - layoutPadding.y - layoutPadding.w

/**
 * The position of the component's top-left corner in its parent, anchor and origin applied, as the old engine's
 * `absoluteX`/`absoluteY`.
 */
val Component.absoluteX: Float
    get() = bounds.x

val Component.absoluteY: Float
    get() = bounds.y

/**
 * Sets the text from a string resource.
 */
fun Text.setText(@StringRes resourceId: Int) {
    text = StringTable.get(resourceId)
}

fun TextButton.setText(@StringRes resourceId: Int) {
    text = StringTable.get(resourceId)
}

/**
 * The size variants of the old engine's buttons and badges, their density in Verktex.
 */
enum class SizeVariant {
    Small,
    Medium,
    Large
}

/**
 * Sets the density of a button or a badge, as the old engine's `sizeVariant`.
 */
var Component.sizeVariant: SizeVariant
    get() = when (this) {
        is Button -> SizeVariant.valueOf(density.name)
        is Badge -> SizeVariant.valueOf(density.name)
        is LabeledBadge -> SizeVariant.valueOf(density.name)
        else -> SizeVariant.Medium
    }
    set(value) {
        when (this) {
            is Button -> density = Button.Density.valueOf(value.name)
            is Badge -> density = Badge.Density.valueOf(value.name)
            is LabeledBadge -> density = Badge.Density.valueOf(value.name)
        }
    }

/**
 * Sets the color and the alpha, as the old engine's `setColor(red, green, blue, alpha)`.
 */
fun Component.setColor(red: Float, green: Float, blue: Float, alpha: Float) {
    setColor(red, green, blue)
    this.alpha = alpha
}

/**
 * The index of [child] among the children, -1 if it isn't one, as the old engine's `getChildIndex`.
 */
fun Container.getChildIndex(child: Component) = indexOf(child)

/**
 * Moves [child] to [index] among the children, as the old engine's `setChildIndex`.
 */
fun Container.setChildIndex(child: Component, index: Int) {
    if (indexOf(child) == index) {
        return
    }
    this -= child
    add(index.coerceAtMost(childCount), child)
}

/**
 * Measures the component now, without constraints, for code that needs its size before it's laid out: the old engine
 * sized its components as soon as their content changed.
 */
fun Component.measureNow(): Vec2 {
    return measure(LayoutConstraints(0f, Float.POSITIVE_INFINITY, 0f, Float.POSITIVE_INFINITY))
}
