package ru.nsu.ccfit.zuev.osu.game;

import android.graphics.PointF;

import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.data.Color3;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.shape.Box;

import ru.nsu.ccfit.zuev.osu.Utils;

public class LinearSongProgress extends GameObject {
    private final Box progressRect;
    private final Box bgRect;
    private final float width;
    private float time;
    private float startTime;
    private float passedTime;
    private float initialPassedTime;

    public LinearSongProgress(final Container scene, final float time, final float startTime, final PointF pos) {
        this(scene, time, startTime, pos, Utils.toRes(300), Utils.toRes(7));
    }

    public LinearSongProgress(final Container scene, final float time, final float startTime, final PointF pos, float width, float height) {
        this.time = time;
        this.startTime = startTime;
        this.width = width;

        bgRect = new Box();
        bgRect.setPosition(pos.x, pos.y);
        bgRect.setSize(width, height);
        bgRect.setColor(0, 0, 0);
        bgRect.setAlpha(0.3f);
        scene.plusAssign(bgRect);

        progressRect = new Box();
        progressRect.setPosition(pos.x, pos.y);
        progressRect.setSize(0, height);
        progressRect.setColor(153f / 255f, 204f / 255f, 51f / 255f);
        scene.plusAssign(progressRect);
    }


    @Override
    public void update(final float dt) {
        if (passedTime >= startTime) {
            passedTime = Math.min(time, passedTime + dt);
            progressRect.setWidth(DimensionKt.getPx(width * (passedTime - startTime) / (time - startTime)));
        } else {
            passedTime = Math.min(startTime, passedTime + dt);
            progressRect.setWidth(DimensionKt.getPx(width * (passedTime - initialPassedTime) / (startTime - initialPassedTime)));
            if (passedTime >= startTime) {
                progressRect.setColor(1, 1, 150f / 255f);
            }
        }
    }

    public void setTime(float time) {
        this.time = time;
    }

    public void setStartTime(float startTime) {
        this.startTime = startTime;
    }

    public void setPassedTime(float passedTime) {
        this.passedTime = passedTime;
    }

    public void setInitialPassedTime(float initialPassedTime) {
        this.initialPassedTime = initialPassedTime;
    }

    public void setProgressRectColor(Color3 color) {
        progressRect.setColor(color);
    }

    public void setProgressRectAlpha(float alpha) {
        this.progressRect.setAlpha(alpha);
    }
}
