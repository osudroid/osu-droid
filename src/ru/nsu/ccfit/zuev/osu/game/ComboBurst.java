package ru.nsu.ccfit.zuev.osu.game;

import static com.reco1l.verktex.ui.TransformsKt.transformSequence;

import com.osudroid.ui.PositionTransforms;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;

import kotlin.Unit;

import java.util.ArrayList;
import java.util.List;

import ru.nsu.ccfit.zuev.audio.BassSoundProvider;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.ResourceManager;

/**
 * Created by dgsrz on 15/11/1.
 */
public class ComboBurst {

    private final List<Sprite> comboBursts = new ArrayList<>();
    private final List<BassSoundProvider> comboBurstVocals = new ArrayList<>();

    private final float rightX;
    private final float bottomY;

    private int nextKeyComboNum = 0;
    private float fromX = 0;
    private int nextShowId = 0;
    private int nextSoundId = 0;

    public ComboBurst(float rightX, float bottomY) {
        this.rightX = rightX;
        this.bottomY = bottomY;
        breakCombo();

        Texture.Region globalTex = ResourceManager.getInstance().getTexture("comboburst");
        if (globalTex != null) {
            Sprite sprite = new Sprite(globalTex);
            sprite.setAlpha(0f);
            comboBursts.add(sprite);
        }
        BassSoundProvider sound = ResourceManager.getInstance().getSound("comboburst");
        if (sound != null) {
            comboBurstVocals.add(sound);
        }
        for (int i = 0; i < 10; i++) {
            Texture.Region tex = ResourceManager.getInstance().getTexture("comboburst-" + i);
            if (tex != null) {
                Sprite sprite = new Sprite(tex);
                sprite.setAlpha(0f);
                comboBursts.add(sprite);
            }
            sound = ResourceManager.getInstance().getSound("comboburst-" + i);
            if (sound != null) {
                comboBurstVocals.add(sound);
            }
        }
    }

    public void checkAndShow(int currentCombo) {
        if (Config.isComboburst() && currentCombo >= nextKeyComboNum) {
            if (comboBurstVocals.size() > 0) {
                comboBurstVocals.get(nextSoundId).play(0.8f);
            }
            if (comboBursts.size() > 0) {
                Sprite sprite = comboBursts.get(nextShowId);
                float width = sprite.getTextureRegion() != null ? sprite.getTextureRegion().getDisplayWidth() : 0f;
                float height = sprite.getTextureRegion() != null ? sprite.getTextureRegion().getDisplayHeight() : 0f;
                float toX;
                if (fromX > 0) {
                    toX = fromX - width;
                } else {
                    fromX = -width;
                    toX = 0;
                }
                final float startX = fromX;
                sprite.setPosition(startX, bottomY - height);
                transformSequence(sprite, 0f, sequence -> {
                    sequence.animate(PositionTransforms.getPositionXProperty(sprite), toX, 0.5f, Easing.OutSine)
                            .fadeIn(0.5f, Easing.None)
                            .then(1.0f)
                            .animate(PositionTransforms.getPositionXProperty(sprite), startX, 0.5f, Easing.OutSine)
                            .fadeOut(0.5f, Easing.None)
                            .after(c -> sprite.setAlpha(0f));
                    return Unit.INSTANCE;
                });
            }

            if (comboBursts.size() > 0) {
                int length = comboBursts.size();
                nextShowId = (nextShowId + 1) % length;
            }
            if (comboBurstVocals.size() > 0) {
                int length = comboBurstVocals.size();
                nextSoundId = (nextSoundId + 1) % length;
            }
            if (nextKeyComboNum == 30) {
                nextKeyComboNum = 60;
                fromX = rightX;
            } else if (nextKeyComboNum == 60) {
                nextKeyComboNum = 100;
                fromX = -1;
            } else {
                nextKeyComboNum += 100;
                int mod = nextKeyComboNum / 100;
                if (mod % 2 == 0) {
                    fromX = rightX;
                } else {
                    fromX = -1;
                }
            }
        }
    }

    public void breakCombo() {
        fromX = 0;
        nextKeyComboNum = 30;
    }

    public void attachAll(Container scene) {
        for (final Sprite sprite : comboBursts) {
            scene.plusAssign(sprite);
        }
    }

    public void detachAll() {
        for (final Sprite sprite : comboBursts) {
            sprite.removeSelf();
        }
    }
}
