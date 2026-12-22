package ru.nsu.ccfit.zuev.osu.game;

import android.graphics.PointF;

import static com.reco1l.verktex.ui.TransformsKt.clearTransforms;
import static com.reco1l.verktex.ui.TransformsKt.delay;
import static com.reco1l.verktex.ui.TransformsKt.getTransformTime;
import static com.reco1l.verktex.ui.TransformsKt.transformSequence;
import static com.reco1l.verktex.ui.TransformsKt.transformsEndTime;

import com.osudroid.ui.SkinTextures;
import com.osudroid.utils.Execution;
import com.reco1l.framework.Color4;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.graphics.BlendMode;
import com.reco1l.verktex.ui.AnimatedSprite;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.TransformSequence;
import com.reco1l.verktex.ui.container.Container;

import java.util.Arrays;
import java.util.HashSet;
import java.util.function.Consumer;

import javax.annotation.Nullable;
import javax.microedition.khronos.opengles.GL10;

import kotlin.Unit;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class GameEffect extends GameObject {
    private static final HashSet<String> animationEffects = new HashSet<>(Arrays.asList(
            "hit0", "hit50", "hit100", "hit100k", "hit300", "hit300k", "hit300g"
    ));

    Sprite hit;
    String texname;

    public GameEffect(final String texname) {
        this.texname = texname;

        if (isAnimationEffect(texname) && ResourceManager.getInstance().isTextureLoaded(texname + "-0")) {
            var hit = new AnimatedSprite(SkinTextures.skinFrames(texname, true), OsuSkin.get().getAnimationFramerate());
            hit.setLoop(false);
            this.hit = hit;
        } else {
            hit = new Sprite(ResourceManager.getInstance().getTexture(texname));
        }
    }

    private static boolean isAnimationEffect(String textureName) {
        return animationEffects.contains(textureName);
    }

    public void setColor(@Nullable Color4 color) {
        if (color == null) {
            hit.setColor(1f, 1f, 1f);
        } else {
            hit.setColor(color.toColor3());
            hit.setAlpha(color.getAlpha());
        }
    }

    @SafeVarargs
    public final void init(final Container scene, final PointF pos, final float scale,
                           final Consumer<TransformSequence>... sequenceConsumers) {
        if (hit instanceof AnimatedSprite animatedHit) {
            animatedHit.stop();
            animatedHit.play();
        }
        hit.setPosition(pos.x, pos.y);
        hit.setOrigin(Anchor.Center);
        hit.setScale(scale);
        hit.setAlpha(1);
        hit.removeSelf();
        hit.setBlendMode(BlendMode.Alpha.INSTANCE);
        scene.plusAssign(hit);

        for (var consumer : sequenceConsumers) {
            transformSequence(hit, 0f, sequence -> {
                consumer.accept(sequence);
                return Unit.INSTANCE;
            });
        }

        // Back to the pool once every sequence ended.
        float duration = Math.max(0f, transformsEndTime(hit) - getTransformTime(hit));

        delay(hit, duration).after(c -> Execution.updateThread(() -> {
            hit.removeSelf();
            clearTransforms(hit);
            GameObjectPool.getInstance().putEffect(GameEffect.this);
        }));
    }

    /**
     * The old engine's blend functions: those adding to the destination are Verktex's additive blending.
     */
    public void setBlendFunction(int sourceBlend, int destBlend) {
        hit.setBlendMode(destBlend == GL10.GL_ONE || destBlend == GL10.GL_DST_ALPHA
                ? BlendMode.Additive.INSTANCE
                : BlendMode.Alpha.INSTANCE);
    }

    public String getTexname() {
        return texname;
    }

    @Override
    public void update(final float dt) {
    }

}
