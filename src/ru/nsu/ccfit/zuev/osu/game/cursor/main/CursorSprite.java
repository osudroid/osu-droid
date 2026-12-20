package ru.nsu.ccfit.zuev.osu.game.cursor.main;

import static com.reco1l.verktex.ui.TransformsKt.rotateTo;
import static com.reco1l.verktex.ui.TransformsKt.scaleTo;

import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.ui.OnTransformFinished;
import com.reco1l.verktex.ui.Sprite;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.game.ISliderListener;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class CursorSprite extends Sprite implements ISliderListener {
    public final float baseSize = Config.getCursorSize() * 2;
    private final float clickAnimationTime = 0.25f;

    private final OnTransformFinished rotationFinished = c -> {
        setRotationZ(0);
        startRotationLoop();
    };

    public CursorSprite() {
        super(ResourceManager.getInstance().getTexture("cursor"));

        setAnchor(Anchor.Center);
        setOrigin(Anchor.Center);
        setScale(baseSize);
    }

    @Override
    public void onAttached() {
        super.onAttached();
        startRotationLoop();
    }

    public void handleClick() {
        setScale(baseSize);
        scaleTo(this, baseSize * 1.25f, clickAnimationTime)
                .then()
                .scaleTo(baseSize, clickAnimationTime, Easing.None);
    }

    public void update(float pSecondsElapsed) {
        if (getScaleX() > 2f) {
            setScale(Math.max(baseSize, this.getScaleX() - (baseSize * 0.75f) * pSecondsElapsed));
        }
    }

    @Override
    public void onSliderStart() {

    }

    @Override
    public void onSliderTracking() {
        setScale(baseSize);
        scaleTo(this, baseSize * 1.25f, clickAnimationTime);
    }

    @Override
    public void onSliderEnd() {
        setScale(baseSize * 1.25f);
        scaleTo(this, baseSize, clickAnimationTime);
    }

    private void startRotationLoop() {
        if (OsuSkin.get().isRotateCursor()) {
            rotateTo(this, 360, 14).after(rotationFinished);
        }
    }
}
