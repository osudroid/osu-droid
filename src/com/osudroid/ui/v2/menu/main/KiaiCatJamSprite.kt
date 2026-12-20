package com.osudroid.ui.v2.menu.main

import org.andengine.graphics.BlendMode
import com.reco1l.andengine.sprite.ScaleType
import com.reco1l.andengine.sprite.UISprite
import org.andengine.graphics.DrawContext
import org.andengine.graphics.batch.BatchTexture
import org.andengine.graphics.batch.MeshProgram
import org.andengine.graphics.batch.MeshRenderer
import org.andengine.graphics.batch.QuadBatcher
import org.andengine.graphics.batch.SharedMeshProgram
import org.andengine.opengl.texture.region.TextureRegion

/**
 * A catjam animation frame clipped to a circle by the fragment shader. Size it like the logo so that the
 * circle matches the logo's edge.
 */
class KiaiCatJamSprite(val frames: Array<TextureRegion>) : UISprite() {

    /** The radius of the clip circle in quad space, 0.5 fills the whole quad. */
    var clipRadius: Float = 0.5f

    // Draws with its own circle-clipping program, never through the quad batch.
    override val isBatchable: Boolean get() = false

    init {
        scaleType = ScaleType.Stretch
        if (frames.isNotEmpty()) textureRegion = frames[0]
        alpha = 0f
    }

    override fun onTextureRegionChanged() {
        textureRegion ?: return
        // The program outputs premultiplied alpha.
        blendMode = BlendMode.Premultiplied
        uvBuffer.update(this)
        requestBufferUpdate()
    }

    override fun onDrawBuffer(gl: DrawContext) {
        val texture = textureRegion?.texture ?: return
        val positions = buffer?.data ?: return

        val clipProgram = program.get()
        clipProgram.set(RADIUS, clipRadius)
        MeshRenderer.drawProgramQuad(
            clipProgram, positions, uvBuffer.data,
            gl.modelViewGLMatrix, gl.projectionGLMatrix,
            BatchTexture.of(texture),
            QuadBatcher.packColor(drawRed, drawGreen, drawBlue, drawAlpha),
            resolvedBlendMode
        )
    }

    companion object {
        const val GRID_COLS = 13
        const val FRAME_SIZE = 112
        const val TOTAL_FRAMES = 143

        private const val RADIUS = "uRadius"

        // The texture is premultiplied, so rgb only takes the clip and the sprite alpha.
        private const val FRAGMENT_SHADER = """#version 300 es
precision mediump float;
uniform sampler2D uTexture;
uniform float uRadius;
in vec2 vTexCoord;
in vec2 vLocal;
in vec4 vColor;
out vec4 fragColor;
void main() {
    float dist = length(vLocal - vec2(0.5, 0.5));
    float clip = 1.0 - smoothstep(uRadius - 0.02, uRadius, dist);
    if (clip <= 0.0) discard;
    vec4 cat = texture(uTexture, vTexCoord);
    float colorScale = clip * vColor.a;
    fragColor = vec4(cat.rgb * vColor.rgb * colorScale, cat.a * colorScale);
}
"""

        // Shared by all cat sprites.
        private val program = SharedMeshProgram("kiai-cat", FRAGMENT_SHADER, listOf(RADIUS))

        /** Disposes the shared GL program. The next draw creates it again. Tests call it to reset between cases. */
        fun releaseProgram() = program.release()
    }
}
