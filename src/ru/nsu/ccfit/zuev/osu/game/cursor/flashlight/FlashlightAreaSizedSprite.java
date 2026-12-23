package ru.nsu.ccfit.zuev.osu.game.cursor.flashlight;

import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.texture.TextureReference;
import com.reco1l.verktex.ui.Sprite;

public class FlashlightAreaSizedSprite extends Sprite {
    public static final float BASE_SIZE = 6f;

    public FlashlightAreaSizedSprite(TextureReference pTextureRegion) {
        super(pTextureRegion);
        setOrigin(Anchor.Center);
        setScale(BASE_SIZE);
    }
}
