@file:JvmName("SkinTextures")

package com.osudroid.ui

import com.reco1l.verktex.graphics.Texture
import ru.nsu.ccfit.zuev.osu.ResourceManager

/**
 * The frames of a skin animation, as the old engine's animated sprite looked them up: `textureName` followed by the
 * frame number (after a hyphen when [withHyphen]), or the texture itself when it has no frames.
 */
fun skinFrames(textureName: String, withHyphen: Boolean): List<Texture.Region> {
    val resources = ResourceManager.getInstance()
    val frames = mutableListOf<Texture.Region>()

    for (i in 0 until resources.getFrameCount(textureName)) {
        val frameName = textureName + (if (withHyphen) "-" else "") + i

        if (resources.isTextureLoaded(frameName)) {
            resources.getTexture(frameName)?.let(frames::add)
        }
    }

    if (frames.isEmpty()) {
        resources.getTexture(textureName)?.let(frames::add)
    }
    return frames
}

/**
 * This region cropped from its center to at most [maxWidth] x [maxHeight] (display size), or itself when it fits.
 * Regions are immutable, so the crop is a new region over the same texture.
 */
fun Texture.Region.cropCentered(maxWidth: Float, maxHeight: Float): Texture.Region {
    if (displayWidth <= maxWidth && displayHeight <= maxHeight) {
        return this
    }

    val newWidth = minOf(width, maxWidth * density)
    val newHeight = minOf(height, maxHeight * density)

    return Texture.Region(
        texture = texture,
        source = source,
        x = x + (width - newWidth) / 2f,
        y = y + (height - newHeight) / 2f,
        width = newWidth,
        height = newHeight,
        density = density
    )
}

/**
 * This region cropped to its bottom [fraction] of its height, as the spinner's metre shows it filling up. Regions are
 * immutable, so the crop is a new region over the same texture.
 */
fun Texture.Region.cropBottom(fraction: Float): Texture.Region {
    val f = fraction.coerceIn(0f, 1f)
    if (f >= 1f) {
        return this
    }

    val newHeight = height * f

    return Texture.Region(
        texture = texture,
        source = source,
        x = x,
        y = y + (height - newHeight),
        width = width,
        height = newHeight,
        density = density
    )
}
