package ru.nsu.ccfit.zuev.osu.game.cursor.flashlight;

import static com.reco1l.verktex.ui.TransformsKt.fadeTo;

import ru.nsu.ccfit.zuev.osu.ResourceManager;

public class FlashLightDimLayerSprite extends FlashlightAreaSizedSprite {
    public final float BASE_SLIDER_DIM_ALPHA = 0.8f;
    private boolean isTrackingSliders;

    public FlashLightDimLayerSprite() {
        super(ResourceManager.getInstance().getBlackTexture());
        setScaleX(MainFlashLightSprite.TEXTURE_WIDTH);
        setScaleY(MainFlashLightSprite.TEXTURE_HEIGHT);
        setAlpha(0);
    }

    public void onTrackingSliders(boolean isTrackingSliders) {
        if (this.isTrackingSliders == isTrackingSliders) {
            return;
        }

        this.isTrackingSliders = isTrackingSliders;

        fadeTo(this, isTrackingSliders ? BASE_SLIDER_DIM_ALPHA : 0, 0.05f);
    }
}
