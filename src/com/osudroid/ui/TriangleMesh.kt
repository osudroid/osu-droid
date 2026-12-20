package com.osudroid.ui

import com.edlplan.framework.utils.FloatArraySlice
import com.reco1l.verktex.data.Color3
import com.reco1l.verktex.data.Color4
import com.reco1l.verktex.graphics.CompareFunction
import com.reco1l.verktex.graphics.DepthState
import com.reco1l.verktex.graphics.Renderer
import com.reco1l.verktex.ui.Canvas

/**
 * Triangles in the component's color, the old engine's `UITriangleMesh`: [vertices] holds x, y pairs from its
 * start, three per triangle. Its depth testing is the canvas' [depthState] and [clearDepthBeforeDraw]: the slider
 * body draws each of its layers once per pixel by testing against what it drew already.
 */
class TriangleMesh : Canvas() {

    /**
     * The vertices of the mesh.
     */
    val vertices = FloatArraySlice().apply { ary = FloatArray(0) }

    private var drawnColor: Color3? = null
    private var drawnColor4 = Color4.White


    /**
     * Sets the size of the mesh explicitly, the extent of its vertices.
     */
    fun setContentSize(width: Float, height: Float) {
        setSize(width, height)
    }

    override fun onDraw(renderer: Renderer) {
        val vertexCount = vertices.length / 2 / 3 * 3
        if (vertexCount == 0) {
            return
        }

        // The component's alpha is applied by the renderer, its color is given to the triangles.
        if (drawnColor !== color) {
            drawnColor = color
            drawnColor4 = Color4(color.red, color.green, color.blue, 1f)
        }

        renderer.drawTriangles(vertices.ary, vertexCount, drawnColor4)
    }

    companion object {

        /**
         * Depth testing with a pixel drawn once: vertices are all at the same depth, so the first triangle covering a
         * pixel hides the others (the old engine's `DepthInfo.Less` and `DepthInfo.Default`).
         */
        @JvmField
        val DepthLess = DepthState(enabled = true, writeEnabled = true, function = CompareFunction.Less)
    }
}
