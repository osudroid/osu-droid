package com.edlplan.framework.support.batch.object;

import com.edlplan.framework.support.batch.AbstractBatch;
import com.edlplan.framework.support.batch.BatchEngine;
import com.edlplan.framework.support.batch.QuadBatchRenderer;
import com.edlplan.framework.support.graphics.Camera;
import com.reco1l.verktex.graphics.Renderer;
import com.reco1l.verktex.graphics.Texture;

public class TextureQuadBatch extends AbstractBatch<ATextureQuad> {

    private static final int SIZE_PER_QUAD = 4 * 8;

    private static TextureQuadBatch defaultBatch;
    private final int maxArySize;
    private float[] ary;
    private int offset;
    private Texture bindTexture;

    private TextureQuadBatch(int size) {
        if (size > Short.MAX_VALUE / 4 - 10) {
            throw new IllegalArgumentException("过大的QuadBatch");
        }
        maxArySize = size * SIZE_PER_QUAD;
        ary = new float[maxArySize];
    }

    public static TextureQuadBatch getDefaultBatch() {
        if (defaultBatch == null) {
            defaultBatch = new TextureQuadBatch(1023);
        }
        return defaultBatch;
    }

    @Override
    protected void onBind() {

    }

    @Override
    protected void onUnbind() {

    }

    @Override
    public void add(ATextureQuad textureQuad) {

        // Where the texture is now, it may move as others are loaded.
        var region = textureQuad.texture != null ? textureQuad.texture.getRegion() : null;
        if (region == null) {
            return;
        }

        if (!isBind()) {
            bind();
        }

        if (region.getTexture() != bindTexture) {
            flush();
            bindTexture = region.getTexture();
        }

        textureQuad.write(region, ary, offset);
        offset += SIZE_PER_QUAD;

        if (offset == maxArySize) {
            flush();
        }
    }

    @Override
    protected void clearData() {
        offset = 0;
    }

    @Override
    protected boolean applyToGL() {
        if (offset == 0) {
            return false;
        }

        Renderer renderer = BatchEngine.renderer;
        if (renderer != null && bindTexture != null) {
            Camera camera = BatchEngine.shaderGlobals.camera;
            QuadBatchRenderer.drawQuads(
                    renderer,
                    bindTexture,
                    BatchEngine.blendMode,
                    camera.getMaskMatrix(),
                    camera.getProjectionMatrix(),
                    ary,
                    offset
            );
        }
        return true;
    }

}
