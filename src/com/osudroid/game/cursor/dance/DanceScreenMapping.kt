package com.osudroid.game.cursor.dance

/** Converts between osu!pixels and the screen, like HitObject.convertPositionToRealCoordinates. */
class DanceScreenMapping(
    private val resWidth: Float,
    private val resHeight: Float,
    mapActualWidth: Float,
    mapActualHeight: Float
) {
    private val scaleX = mapActualWidth / PLAYFIELD_WIDTH
    private val scaleY = mapActualHeight / PLAYFIELD_HEIGHT
    private val offsetX = (resWidth - mapActualWidth) / 2f
    private val offsetY = (resHeight - mapActualHeight) / 2f

    fun toScreenX(x: Float) = x * scaleX + offsetX

    fun toScreenY(y: Float) = y * scaleY + offsetY

    /** The screen in osu!pixels, shrunk by [inset] on every side. */
    fun bounds(inset: Float) = DanceBounds(
        (0f - offsetX) / scaleX + inset,
        (0f - offsetY) / scaleY + inset,
        (resWidth - offsetX) / scaleX - inset,
        (resHeight - offsetY) / scaleY - inset
    )

    private companion object {
        const val PLAYFIELD_WIDTH = 512f
        const val PLAYFIELD_HEIGHT = 384f
    }
}
