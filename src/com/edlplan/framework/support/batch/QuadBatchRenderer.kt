package com.edlplan.framework.support.batch

import com.edlplan.framework.math.Mat4
import com.edlplan.framework.support.graphics.BlendType
import com.reco1l.verktex.BuiltIn
import com.reco1l.verktex.graphics.BlendMode
import com.reco1l.verktex.graphics.Renderer
import com.reco1l.verktex.graphics.Shader
import com.reco1l.verktex.graphics.Texture
import kotlin.math.roundToInt

/**
 * Draws the quads of the storyboard's batches through Verktex's [Renderer], in place of the GL10
 * calls they made. A quad is 4 vertices of x, y, u, v, r, g, b, a (straight colors), in the space of
 * the support camera, whose matrices (column-major, as GL took them) bring it into the space of the
 * component drawing the storyboard.
 */
object QuadBatchRenderer {

    private const val FLOATS_PER_VERTEX = 8

    private const val FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 4

    // Its own set, as the renderer's empty one isn't public: quads of one texture still share commands.
    private val uniforms = Shader.UniformSet()

    private val points = FloatArray(8)

    private val colors = IntArray(4)

    private val color = FloatArray(4)

    @JvmStatic
    fun blendModeOf(type: BlendType?): BlendMode = when (type) {
        BlendType.Additive -> BlendMode.Additive
        else -> BlendMode.Alpha
    }

    @JvmStatic
    fun drawQuads(
        renderer: Renderer,
        texture: Texture,
        blendMode: BlendMode,
        mask: Mat4,
        projection: Mat4,
        vertices: FloatArray,
        floatCount: Int
    ) {
        renderer.pushBlendMode(blendMode)
        renderer.setState(shader = BuiltIn.Shaders.TextureQuad, texture = texture, uniformSet = uniforms)

        val m = mask.data
        val p = projection.data

        renderer.drawGeometry { transform, _ ->
            var offset = 0

            while (offset + FLOATS_PER_QUAD <= floatCount) {

                for (i in 0 until 4) {
                    val o = offset + i * FLOATS_PER_VERTEX
                    val x = vertices[o]
                    val y = vertices[o + 1]

                    val mx = m[0] * x + m[4] * y + m[12]
                    val my = m[1] * x + m[5] * y + m[13]
                    val px = p[0] * mx + p[4] * my + p[12]
                    val py = p[1] * mx + p[5] * my + p[13]

                    transform.transform(px, py, points, i * 2)

                    renderer.transformColorInto(
                        vertices[o + 4], vertices[o + 5], vertices[o + 6], vertices[o + 7], color
                    )
                    colors[i] = pack(color)
                }

                // The quads' vertices are top left, top right, bottom left, bottom right.
                putVertex(points[0], points[1], vertices[offset + 2], vertices[offset + 3], colors[0])
                putVertex(points[2], points[3], vertices[offset + 10], vertices[offset + 11], colors[1])
                putVertex(points[4], points[5], vertices[offset + 18], vertices[offset + 19], colors[2])

                putVertex(points[2], points[3], vertices[offset + 10], vertices[offset + 11], colors[1])
                putVertex(points[6], points[7], vertices[offset + 26], vertices[offset + 27], colors[3])
                putVertex(points[4], points[5], vertices[offset + 18], vertices[offset + 19], colors[2])

                offset += FLOATS_PER_QUAD
            }
        }

        renderer.popBlendMode()
    }

    private fun pack(c: FloatArray): Int =
        channel8(c[0]) or (channel8(c[1]) shl 8) or (channel8(c[2]) shl 16) or (channel8(c[3]) shl 24)

    private fun channel8(value: Float) = (value * 255f).roundToInt().coerceIn(0, 255)
}
