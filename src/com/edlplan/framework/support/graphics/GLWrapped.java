package com.edlplan.framework.support.graphics;


import com.edlplan.framework.math.Color4;
import com.edlplan.framework.support.batch.BatchEngine;
import com.edlplan.framework.utils.advance.BooleanSetting;

import java.nio.Buffer;
import java.util.Stack;

public class GLWrapped {

    public static final
    BooleanSetting depthTest = new BooleanSetting(t -> BatchEngine.flush(), false).initial();
    public static int GL_MAX_TEXTURE_SIZE;
    public static BlendSetting blend = new BlendSetting().setUp();
    private static boolean enable = true;
    private static int drawCalls = 0;
    private static int fboCreate = 0;
    private static int px1, pw, py1, ph;
    private static Stack<BaseCanvas> canvasStack = new Stack<>();

    public static boolean isEnable() {
        return enable;
    }

    public static void setEnable(boolean enable) {
        GLWrapped.enable = enable;
    }

    public static void onFrame() {
        drawCalls = 0;
        fboCreate = 0;
    }

    public static void drawArrays(int mode, int offset, int count) {
        // Drawn through Verktex's renderer, which owns the context.
        drawCalls++;
    }

    public static void drawElements(int mode, int count, int type, Buffer b) {
        // Drawn through Verktex's renderer, which owns the context.
        drawCalls++;
    }

    public static int frameDrawCalls() {
        return drawCalls;
    }

    public static void setViewport(int x1, int y1, int w, int h) {
        // Drawn through Verktex's renderer, which owns the context.
        px1 = x1;
        pw = w;
        py1 = y1;
        ph = h;
    }

    public static void setClearColor(float r, float g, float b, float a) {
        // Drawn through Verktex's renderer, which owns the context.
    }

    public static void clearColorBuffer() {
        // Drawn through Verktex's renderer, which owns the context.
    }

    public static void clearDepthBuffer() {
        // Drawn through Verktex's renderer, which owns the context.
    }

    public static void clearDepthAndColorBuffer() {
        // Drawn through Verktex's renderer, which owns the context.
    }

    public static void setClearColor(Color4 c) {
        setClearColor(c.r, c.g, c.b, c.a);
    }

    public static int getFboCreate() {
        return fboCreate;
    }

    public static int getIntegerValue(int key) {
        return 0;
    }

    public static void checkGlError(String op) {

    }

    protected static void prepareCanvas(BaseCanvas canvas) {
        if (!canvasStack.empty()) {
            final BaseCanvas pre = canvasStack.peek();
            if (pre.isPrepared()) {
                //忘记释放，这里就帮忙释放
                pre.onUnprepare();
            }
        }
        BatchEngine.flush();
        canvasStack.push(canvas);
        canvas.onPrepare();
        BatchEngine.setGlobalCamera(canvas.getCamera());
    }

    protected static void unprepareCanvas(BaseCanvas canvas) {
        if (canvasStack.empty() || canvasStack.peek() != canvas) {
            //发生错误，释放的画板不是当前画板
            throw new GLException("错误的canvas释放顺序！");
        }
        BatchEngine.flush();
        canvas.onUnprepare();
        canvasStack.pop();
        if (!canvasStack.empty()) {
            canvasStack.peek().onPrepare();
        }
    }

    public static BaseCanvas getUsingCanvas() {
        return canvasStack.empty() ? null : canvasStack.peek();
    }
}