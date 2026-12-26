package ru.nsu.ccfit.zuev.osu.game;

import android.graphics.PointF;

import com.reco1l.verktex.texture.TextureReference;
import static com.reco1l.verktex.ui.TransformsKt.transformSequence;

import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.TransformSequence;
import com.reco1l.verktex.ui.container.Container;

import java.util.function.Consumer;

import kotlin.Unit;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.Constants;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.Utils;

public class Countdown extends GameObject {
    public static final float COUNTDOWN_LENGTH = 3f;
    private final Sprite ready;
    private final Sprite count1, count2, count3;
    private final Sprite go;
    private final float speed;
    private float timepassed;
    private Container scene;

    public Countdown(final Container scene,
                     final float speed, final float offset, final float time) {
        this.speed = speed;
        this.scene = scene;
        timepassed = -time + COUNTDOWN_LENGTH * speed;
        final PointF center = Utils.trackToRealCoords(new PointF((float) Constants.MAP_WIDTH / 2, (float) Constants.MAP_HEIGHT / 2));

        ready = new Sprite(ResourceManager.getInstance().getTexture("ready"));
        ready.setOrigin(Anchor.Center);
        ready.setPosition(center.x, center.y);
        ready.setRotationZ(-90);
        ready.setVisible(false);

        TextureReference count3Texture = ResourceManager.getInstance().getTexture("count3");
        count3 = new Sprite(count3Texture);
        count3.setPosition(0, center.y - count3Texture.getRegion().getDisplayHeight() / 2);
        count3.setVisible(false);

        TextureReference count2Texture = ResourceManager.getInstance().getTexture("count2");
        count2 = new Sprite(count2Texture);
        count2.setPosition(Config.getRES_WIDTH() - count2Texture.getRegion().getDisplayWidth(), center.y
                - count2Texture.getRegion().getDisplayHeight() / 2);
        count2.setVisible(false);

        TextureReference count1Texture = ResourceManager.getInstance().getTexture("count1");
        count1 = new Sprite(count1Texture);
        count1.setPosition(center.x - count1Texture.getRegion().getDisplayWidth() / 2,
                center.y - count1Texture.getRegion().getDisplayHeight() / 2);
        count1.setVisible(false);

        go = new Sprite(ResourceManager.getInstance().getTexture("go"));
        go.setOrigin(Anchor.Center);
        go.setPosition(center.x, center.y);
        go.setRotationZ(-180);
        go.setVisible(false);

        scene.add(0, ready);
        scene.add(0, go);
        scene.add(0, count1);
        scene.add(0, count2);
        scene.add(0, count3);
    }

    private void playIfNotNull(String resname) {
        var sound = ResourceManager.getInstance().getCustomSound(resname, 1);
        if (sound != null)
            sound.play();
    }

    // The old engine's modifiers were registered from the start and frozen until shown: they start as it's shown.
    private static void show(Sprite sprite, Consumer<TransformSequence> sequence) {
        sprite.setAlpha(0f);
        sprite.setVisible(true);
        transformSequence(sprite, 0f, s -> {
            sequence.accept(s);
            return Unit.INSTANCE;
        });
    }

    private void showCount(Sprite count, int delayEighteenths) {
        show(count, s -> s.fadeIn(COUNTDOWN_LENGTH * speed / 18, Easing.None)
                .then(COUNTDOWN_LENGTH * speed * delayEighteenths / 18)
                .fadeOut(COUNTDOWN_LENGTH * speed / 18, Easing.None));
    }

    @Override
    public void update(final float dt) {
        if (scene == null) {
            return;
        }
        timepassed += dt;

        if (timepassed >= 0 && timepassed - dt < 0) {
            playIfNotNull("readys");
            show(ready, s -> s.fadeIn(COUNTDOWN_LENGTH * speed / 9, Easing.None)
                    .rotateTo(0, COUNTDOWN_LENGTH * speed / 9, Easing.None)
                    .then(COUNTDOWN_LENGTH * speed / 9)
                    .fadeOut(COUNTDOWN_LENGTH * speed / 9, Easing.None)
                    .scaleTo(1.5f, COUNTDOWN_LENGTH * speed / 9, Easing.None));
        }

        if (timepassed >= COUNTDOWN_LENGTH * speed * 2 / 6
                && timepassed - dt < COUNTDOWN_LENGTH * speed * 2 / 6) {
            playIfNotNull("count3s");
            showCount(count3, 8);
        }

        if (timepassed >= COUNTDOWN_LENGTH * speed * 3 / 6
                && timepassed - dt < COUNTDOWN_LENGTH * speed * 3 / 6) {
            playIfNotNull("count2s");
            showCount(count2, 5);
        }

        if (timepassed >= COUNTDOWN_LENGTH * speed * 4 / 6
                && timepassed - dt < COUNTDOWN_LENGTH * speed * 4 / 6) {
            playIfNotNull("count1s");
            showCount(count1, 2);
        }

        if (timepassed >= COUNTDOWN_LENGTH * speed * 5 / 6
                && timepassed - dt < COUNTDOWN_LENGTH * speed * 5 / 6) {
            playIfNotNull("gos");
            show(go, s -> s.fadeIn(COUNTDOWN_LENGTH * speed / 18, Easing.None)
                    .rotateTo(0, COUNTDOWN_LENGTH * speed / 18, Easing.None)
                    .then(COUNTDOWN_LENGTH * speed / 18)
                    .fadeOut(COUNTDOWN_LENGTH * speed / 18, Easing.None));
        }

        if (timepassed >= COUNTDOWN_LENGTH * speed
                && timepassed - dt < COUNTDOWN_LENGTH * speed) {
            scene = null;
            GlobalManager.getInstance().getGameScene().countdownAnimator = null;
            ready.removeSelf();
            go.removeSelf();
            count1.removeSelf();
            count2.removeSelf();
            count3.removeSelf();
        }
    }

}
