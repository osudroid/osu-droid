@file:JvmName("Components")

package com.osudroid.ui

import com.reco1l.verktex.data.Dimension
import com.reco1l.verktex.data.px
import com.reco1l.verktex.ui.Component

// The old engine's sizes and positions in pixels, for the Java code that reads and sets them: a Verktex component's
// are dimensions. A size not set in pixels is the one it was laid out with.

/**
 * The position on the X axis in pixels, as the old engine's `getX`.
 */
fun getX(component: Component) = component.position.x

/**
 * The position on the Y axis in pixels, as the old engine's `getY`.
 */
fun getY(component: Component) = component.position.y

/**
 * Sets the position on the X axis in pixels, keeping the one on the Y axis, as the old engine's `setX`.
 */
fun setX(component: Component, x: Float) {
    component.setPosition(x, component.position.y)
}

/**
 * Sets the position on the Y axis in pixels, keeping the one on the X axis, as the old engine's `setY`.
 */
fun setY(component: Component, y: Float) {
    component.setPosition(component.position.x, y)
}

/**
 * The width in pixels, as the old engine's `getWidth`.
 */
fun getWidth(component: Component) =
    (component.width as? Dimension.Fixed)?.toPixels() ?: component.bounds.width

/**
 * The height in pixels, as the old engine's `getHeight`.
 */
fun getHeight(component: Component) =
    (component.height as? Dimension.Fixed)?.toPixels() ?: component.bounds.height

/**
 * The width with the scale applied, as the old engine's `getWidthScaled`.
 */
fun getWidthScaled(component: Component) = getWidth(component) * component.scaleX

/**
 * The height with the scale applied, as the old engine's `getHeightScaled`.
 */
fun getHeightScaled(component: Component) = getHeight(component) * component.scaleY

/**
 * Sets the width in pixels, as the old engine's `setWidth`.
 */
fun setWidth(component: Component, width: Float) {
    component.width = width.px
}

/**
 * Sets the height in pixels, as the old engine's `setHeight`.
 */
fun setHeight(component: Component, height: Float) {
    component.height = height.px
}

/**
 * Sets the color and the alpha from one of the game's colors, as the old engine's `setColor4`.
 */
fun setColor4(component: Component, color: com.reco1l.framework.Color4) {
    component.color = color.toColor3()
    component.alpha = color.alpha
}
