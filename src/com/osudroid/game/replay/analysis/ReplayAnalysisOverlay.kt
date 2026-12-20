package com.osudroid.game.replay.analysis

import com.edlplan.framework.utils.FloatArraySlice
import com.osudroid.ui.OsuColors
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
import kotlin.properties.Delegates

/**
 * Draws the replay analysis overlay during replay playback, using the layers built by [ReplayAnalysisGeometry].
 *
 * Setters only mark the overlay as dirty. The geometry is rebuilt lazily in [onDraw], not in [setTime],
 * because the game's catch-up loop may run several update ticks before a single draw. Rebuilding on every tick
 * would repeat the same work, while rebuilding once per draw produces the same result for the frame shown.
 *
 * @param data The [ReplayAnalysisData] to visualize.
 * @param scale The scale applied to sizes, used to convert osu! pixels to screen pixels.
 */
class ReplayAnalysisOverlay(data: ReplayAnalysisData, scale: Float) : Canvas() {
    private val geometry = ReplayAnalysisGeometry(data, scale)

    private val pathColor = Color4(OsuColors.pink2.red, OsuColors.pink2.green, OsuColors.pink2.blue, 1f)

    private val inducedTapColor = Color4(OsuColors.yellow.red, OsuColors.yellow.green, OsuColors.yellow.blue, 0.5f)

    private val directTapColor = Color4(OsuColors.yellow.red, OsuColors.yellow.green, OsuColors.yellow.blue, 1f)

    private var isDirty = true

    private var timeMs = 0f

    /**
     * Whether the tap markers (induced and direct taps) are shown.
     */
    var showTapMarkers by dirtyOnChange(false)

    /**
     * Whether the input frame dots are shown.
     */
    var showFrameMarkers by dirtyOnChange(false)

    /**
     * Whether the recent cursor path is shown.
     */
    var showCursorPath by dirtyOnChange(false)

    /**
     * The length of the displayed window, in milliseconds.
     */
    var displayLengthMs by dirtyOnChange(800)

    init {
        width = fill()
        height = fill()
    }

    /**
     * Sets the current replay time. The overlay is rebuilt for the window ending at this time on the next draw.
     *
     * @param timeMs The current replay time, in milliseconds.
     */
    fun setTime(timeMs: Float) {
        if (this.timeMs != timeMs) {
            this.timeMs = timeMs
            isDirty = true
        }
    }

    override fun onDraw(renderer: Renderer) {
        if (isDirty) {
            isDirty = false
            geometry.build(timeMs, displayLengthMs, showCursorPath, showFrameMarkers, showTapMarkers)
        }

        renderer.drawSlice(geometry.path, pathColor)
        renderer.drawSlice(geometry.frameDots, pathColor)
        renderer.drawSlice(geometry.inducedTaps, inducedTapColor)
        renderer.drawSlice(geometry.directTaps, directTapColor)
    }

    // A slice holds x, y pairs from its start, three per triangle.
    private fun Renderer.drawSlice(slice: FloatArraySlice, color: Color4) {
        val vertexCount = slice.length / 2 / 3 * 3

        if (vertexCount > 0) {
            drawTriangles(slice.ary, vertexCount, color)
        }
    }

    /**
     * Creates a property delegate that marks the overlay as dirty when the value changes.
     *
     * @param initialValue The initial value of the property.
     */
    private fun <T> dirtyOnChange(initialValue: T) =
        Delegates.observable(initialValue) { _, oldValue, newValue ->
            if (oldValue != newValue) {
                isDirty = true
            }
        }
}
