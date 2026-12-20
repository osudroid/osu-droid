package com.edlplan.framework.support.batch.object;

import com.reco1l.verktex.graphics.Texture;

public abstract class ATextureQuad {

    public Texture.Region texture;

    public abstract void write(float[] ary, int offset);

}