package com.edlplan.framework.support;

import com.edlplan.framework.support.batch.BatchEngine;
import com.edlplan.framework.support.graphics.BaseCanvas;
import com.edlplan.framework.support.graphics.BlendType;
import com.edlplan.framework.support.graphics.GLWrapped;
import com.edlplan.framework.support.graphics.SupportCanvas;
import com.reco1l.verktex.graphics.Renderer;
import com.reco1l.verktex.ui.Canvas;

/**
 * Draws through the storyboard's batches, which flush their quads into the renderer of the frame
 * (see {@link com.edlplan.framework.support.batch.QuadBatchRenderer}), in its own space of
 * {@code width} x {@code height}, the component's size.
 */
public class SupportSprite extends Canvas {

    private OnSupportDraw draw;

    private SupportCanvas canvas;

    private final float width, height;

    public SupportSprite(float width, float height) {
        this.width = width;
        this.height = height;
        setSize(width, height);
    }

    public OnSupportDraw getDraw() {
        return draw;
    }

    public void setDraw(OnSupportDraw draw) {
        this.draw = draw;
    }

    protected void onSupportDraw(BaseCanvas canvas) {
        if (draw != null) {
            draw.draw(canvas);
        }
    }

    @Override
    protected void onDraw(Renderer renderer) {
        BatchEngine.renderer = renderer;
        SupportState.setUsingSupportCamera(true);

        GLWrapped.blend.setBlendType(BlendType.Normal);
        GLWrapped.blend.apply();

        com.edlplan.framework.support.graphics.Camera camera = new com.edlplan.framework.support.graphics.Camera();
        BatchEngine.setGlobalCamera(camera);

        if (canvas == null) {
            canvas = new SupportCanvas(new SupportCanvas.SupportInfo() {{
                supportWidth = width;
                supportHeight = height;
            }});
        }
        canvas.prepare();
        int count = canvas.save();
        int count2 = canvas.getBlendSetting().save();

        onSupportDraw(canvas);

        canvas.getBlendSetting().restoreToCount(count2);
        canvas.restoreToCount(count);
        canvas.unprepare();

        SupportState.setUsingSupportCamera(false);
        BatchEngine.renderer = null;
    }

    public interface OnSupportDraw {

        void draw(BaseCanvas canvas);

    }
}
