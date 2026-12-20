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
import javax.microedition.khronos.opengles.GL10
import kotlin.properties.Delegates
import org.anddev.andengine.engine.camera.Camera
import org.anddev.andengine.opengl.util.GLHelper

/**
 * Draws the replay analysis overlay during replay playback, using the layers built by [ReplayAnalysisGeometry].
 *
 * Setters only mark the overlay as dirty. The geometry is rebuilt lazily in [onManagedDraw], not in [setTime],
 * because the game's catch-up loop may run several update ticks before a single draw. Rebuilding on every tick
 * would repeat the same work, while rebuilding once per draw produces the same result for the frame shown.
 *
 * @param data The [ReplayAnalysisData] to visualize.
 * @param scale The scale applied to sizes, used to convert osu! pixels to screen pixels.
 */
class ReplayAnalysisOverlay(data: ReplayAnalysisData, scale: Float) : Container() {
    private val geometry = ReplayAnalysisGeometry(data, scale)

    private val pathMesh = UITriangleMesh().apply { color = OsuColors.pink2 }

    private val frameDotMesh = UITriangleMesh().apply { color = OsuColors.pink2 }

    private val inducedTapMesh = UITriangleMesh().apply {
        color = OsuColors.yellow
        alpha = 0.5f
    }

    private val directTapMesh = UITriangleMesh().apply { color = OsuColors.yellow }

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
        +(pathMesh)
        +(frameDotMesh)
        +(inducedTapMesh)
        +(directTapMesh)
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

    override fun onManagedDraw(gl: GL10, camera: Camera) {
        if (isDirty) {
            isDirty = false
            geometry.build(timeMs, displayLengthMs, showCursorPath, showFrameMarkers, showTapMarkers)

            // Re-pointed on every rebuild, since build may have replaced the backing arrays.
            pathMesh.vertices.shareFrom(geometry.path)
            frameDotMesh.vertices.shareFrom(geometry.frameDots)
            inducedTapMesh.vertices.shareFrom(geometry.inducedTaps)
            directTapMesh.vertices.shareFrom(geometry.directTaps)
        }

        // UITriangleMesh does not set a blend function, so the state left by the previous draw (e.g. premultiplied
        // alpha from storyboard sprites) would otherwise apply and ignore the induced taps' alpha.
        GLHelper.enableBlend(gl)
        GLHelper.blendFunction(gl, GL10.GL_SRC_ALPHA, GL10.GL_ONE_MINUS_SRC_ALPHA)

        super.onManagedDraw(gl, camera)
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

private fun FloatArraySlice.shareFrom(other: FloatArraySlice) {
    ary = other.ary
    offset = 0
    length = other.length
}
