package com.edlplan.framework.support.batch;

import com.edlplan.framework.support.graphics.Camera;
import com.edlplan.framework.support.graphics.ShaderGlobals;

import com.reco1l.verktex.graphics.BlendMode;
import com.reco1l.verktex.graphics.Renderer;

public class BatchEngine {

    /**
     * The renderer of the frame being drawn, set by {@link com.edlplan.framework.support.SupportSprite}.
     */
    public static Renderer renderer;

    /**
     * The blend mode the next flushed quads are drawn with, see {@link com.edlplan.framework.support.graphics.BlendProperty}.
     */
    public static BlendMode blendMode = BlendMode.Alpha.INSTANCE;
    public static ShaderGlobals shaderGlobals = new ShaderGlobals();
    private static AbstractBatch<?> savedbatch = null;
    private static boolean flushing = false;

    public static ShaderGlobals getShaderGlobals() {
        return shaderGlobals;
    }

    /**
     * 设置全局透明度，
     *
     * @param alpha
     */
    public static void setGlobalAlpha(float alpha) {
        if (Math.abs(shaderGlobals.alpha - alpha) > 0.002f) {
            flush();
            shaderGlobals.alpha = alpha;
        }
    }

    /**
     * 更换全局相机，调用时必定触发flush
     *
     * @param camera
     */
    public static void setGlobalCamera(Camera camera) {
        flush();
        shaderGlobals.camera.set(camera);
    }

    static <T> void bind(AbstractBatch<T> batch) {
        flush();
        savedbatch = batch;
    }

    static <T> void unbind(AbstractBatch<T> batch) {
        if (savedbatch == batch) {
            savedbatch = null;
        }
    }

    public static void flush() {
        if (flushing) return;
        if (savedbatch != null) {
            flushing = true;
            savedbatch.flush();
            flushing = false;
        }
    }

    public static AbstractBatch<?> currentBatch() {
        return savedbatch;
    }
}
