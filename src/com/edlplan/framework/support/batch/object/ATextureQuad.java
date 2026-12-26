package com.edlplan.framework.support.batch.object;

import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.texture.TextureReference;

public abstract class ATextureQuad {

    public TextureReference texture;

    /**
     * Writes the vertices of this quad, drawing [region], where its texture is now.
     */
    public abstract void write(Texture.Region region, float[] ary, int offset);

}