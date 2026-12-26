package ru.nsu.ccfit.zuev.osu.scoring;

import com.reco1l.verktex.texture.TextureReference;
import static com.reco1l.verktex.ui.TransformsKt.scaleTo;

import com.osudroid.utils.Execution;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;

import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class ScoreNumber extends Container {


    private final float scale;

    private final boolean center;


    private float height;


    public ScoreNumber(final float x, final float y, final String text, final float scale, final boolean center) {
        setPosition(x, y);
        this.scale = scale;
        this.center = center;
        setText(text);
    }


    public void setText(String text) {

        Execution.updateThread(() -> {

            clearChildren();

            float totalWidth = 0;
            for (int i = 0; i < text.length(); i++) {

                var ch = text.charAt(i);
                String textureName;

                if (ch <= '9' && ch >= '0') {
                    textureName = String.valueOf(ch);
                } else if (ch == '.' || ch == ',') {
                    textureName = "comma";
                } else if (ch == '%') {
                    textureName = "percent";
                } else {
                    textureName = "x";
                }

                TextureReference reference = ResourceManager.getInstance().getTextureWithPrefix(OsuSkin.get().getScorePrefix(), textureName);
                Sprite letter = new Sprite(reference);
                letter.setPosition(totalWidth * scale, 0);

                float letterWidth = reference.getRegion().getDisplayWidth() * scale;
                float letterHeight = reference.getRegion().getDisplayHeight() * scale;
                letter.setSize(letterWidth, letterHeight);
                letter.setScaleType(ScaleType.Stretch);

                totalWidth += letterWidth * scale;
                height = letterHeight * scale;

                plusAssign(letter);
            }

            if (center) {
                totalWidth /= 2 * scale;
                for (int i = 0, count = getChildCount(); i < count; i++) {
                    var sp = get(i);
                    sp.setPosition(sp.getPosition().getX() - totalWidth, sp.getPosition().getY());
                    sp.setScale(scale);
                    scaleTo(sp, scale * 1.5f, 0.2f)
                            .then()
                            .scaleTo(scale, 0.4f, Easing.None);
                }
            }
        });
    }


    // Leaving this to support old usages.
    public void attachToScene(final Container scene) {
        scene.plusAssign(this);
    }

    // Leaving this to support old usages.
    public void detachFromScene(final Container scene) {
        scene.minusAssign(this);
    }

    public float getNumberHeight() {
        return height;
    }
}
