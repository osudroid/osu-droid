package ru.nsu.ccfit.zuev.osu.game;

import com.osudroid.ui.v2.hud.GameplayHUD;
import com.reco1l.verktex.texture.TextureReference;
import static com.reco1l.verktex.ui.TransformsKt.transformSequence;

import com.osudroid.multiplayer.Multiplayer;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.ui.Component;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;

import kotlin.Unit;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class BreakAnimator extends GameObject {
    private final Container scene;
    private final StatisticV2 stat;
    private final Sprite[] arrows = new Sprite[4];
    private Component dimRectangle;
    // The time the warning arrows flash with, see updateArrows().
    private float arrowTime;
    private final GameplayHUD hud;
    private float length;
    private float time;
    private Sprite passfail;
    private String ending;
    private Sprite mark = null;
    private boolean isbreak = false;
    private boolean over = false;
    private float dimBrightness = Config.getBackgroundBrightness();

    public BreakAnimator(final Container scene, final StatisticV2 stat, GameplayHUD hud) {
        length = 0;
        this.scene = scene;
        this.stat = stat;
        this.hud = hud;

        for (int i = 0; i < 4; i++) {
            arrows[i] = new Sprite(ResourceManager.getInstance()
                    .getTexture("play-warningarrow"));
            arrows[i].setAlpha(0f);
            if (i > 1) {
                arrows[i].setFlippedHorizontal(true);
            }
        }
        TextureReference arrowTexture = ResourceManager.getInstance().getTexture("play-warningarrow");
        float arrowWidth = arrowTexture.getRegion().getDisplayWidth();
        float arrowHeight = arrowTexture.getRegion().getDisplayHeight();
        arrows[0].setPosition(Utils.toRes(64), Utils.toRes(72));
        arrows[1].setPosition(Utils.toRes(64), Config.getRES_HEIGHT()
                - arrowHeight);
        arrows[2].setPosition(Config.getRES_WIDTH() - arrowWidth
                - Utils.toRes(64), Utils.toRes(72));
        arrows[3].setPosition(Config.getRES_WIDTH() - arrowWidth
                        - Utils.toRes(64),
                Config.getRES_HEIGHT() - arrowHeight);

    }

    public void setDimRectangle(Component dimRectangle) {
        this.dimRectangle = dimRectangle;
    }

    public void setDimBrightness(float brightness) {
        dimBrightness = brightness;
    }

    public boolean isBreak() {
        return isbreak;
    }

    public boolean isOver() {
        final boolean isover = over;
        over = false;
        return isover;
    }

    public void reset() {
        isbreak = false;
        over = false;
        length = 0;
        time = 0;

        if (mark != null) {
            mark.removeSelf();
            mark = null;
        }

        if (passfail != null) {
            passfail.removeSelf();
            passfail = null;
        }

        for (final Sprite sp : arrows) {
            sp.removeSelf();
        }

        resumeBgFade();
    }

    public void init(final float length) {
        init(length, 0);
    }

    public void init(final float length, final float initialTime) {
        if (this.length > 0 && time < this.length) {
            return;
        }
        isbreak = true;
        over = false;
        this.length = length;
        time = initialTime;
        ending = stat.getHp() > 0.5f ? "pass" : "fail";

        passfail = new Sprite(ResourceManager.getInstance().getTexture("section-" + ending));
        passfail.setOrigin(Anchor.Center);
        passfail.setPosition(Config.getRES_WIDTH() / 2f, Config.getRES_HEIGHT() / 2f);

        hud.add(0, passfail);
        passfail.setVisible(false);

        for (int i = 0; i < 4; i++) {
            // If we are seeking into a break that is already within 1 second of ending,
            // the warning arrows should be visible immediately.
            boolean arrowsVisible = length - initialTime <= 1;
            arrows[i].setVisible(arrowsVisible);
            scene.add(0, arrows[i]);
        }

        arrowTime = 0;

        final TextureReference zeroRect = ResourceManager.getInstance()
                .getTextureWithPrefix(OsuSkin.get().getScorePrefix(), "0");

        mark = new Sprite(getRankingTexture());
        mark.setPosition(Config.getRES_WIDTH() - zeroRect.getRegion().getDisplayWidth() * 11, 5);
        mark.setScale(1.2f);
        hud.add(0, mark);

        // Apply the background brightness that matches the current position within the break.
        // The update() loop only uses crossing-event checks to set this, so we must prime it
        // here for seek cases where time starts past those thresholds.
        if (length > 1) {
            if (initialTime < 0.5f) {
                setBgFade(initialTime * 2);
            } else if (length - initialTime < 0.5f) {
                setBgFade((length - initialTime) * 2);
            } else {
                setBgFade(1);
            }
        }
    }

    private void setBgFade(float percent) {
        if (dimRectangle != null && !Config.isNoChangeDimInBreaks()) {
            dimRectangle.setAlpha((1 - dimBrightness) * (1 - percent));
        }
    }

    private void resumeBgFade() {
        if (dimRectangle != null && !Config.isNoChangeDimInBreaks()) {
            dimRectangle.setAlpha(1 - dimBrightness);
        }
    }

    private TextureReference getRankingTexture() {
        return ResourceManager.getInstance().getTexture("ranking-" + stat.getMark() + "-small");
    }

    /**
     * Flashes the visible warning arrows: a fade in of 0.05 seconds, 0.1 seconds shown and a fade out of 0.1 seconds,
     * looped, as the old engine's looped sequence of modifiers.
     */
    private void updateArrows(float dt) {
        if (!arrows[0].isVisible()) {
            return;
        }

        arrowTime += dt;
        float phase = arrowTime % 0.25f;
        float alpha = phase < 0.05f ? phase / 0.05f : phase < 0.15f ? 1f : Math.max(0f, 1f - (phase - 0.15f) / 0.1f);

        for (final Sprite sp : arrows) {
            sp.setAlpha(alpha);
        }
    }

    @Override
    public void update(final float dt) {
        if (length == 0 || time >= length) {
            return;
        }
        time += dt;
        updateArrows(dt);

        if (length > 3 && time > (length - 1) / 2
                && time - dt < (length - 1) / 2) {
            passfail.setVisible(true);
            transformSequence(passfail, 0f, sequence -> {
                sequence.then(0.25f).fadeOut(0.025f, Easing.None)
                        .then(0.025f).fadeIn(0.025f, Easing.None)
                        .then(0.6725f).fadeOut(0.3f, Easing.None);
                return Unit.INSTANCE;
            });

            var sound = ResourceManager.getInstance().getCustomSound("section" + ending, 1);
            if (sound != null)
                sound.play();
        }
        if (length - time <= 1 && length - time + dt > 1) {
            for (final Sprite sp : arrows) {
                sp.setVisible(true);
            }

            if (Multiplayer.isMultiplayer) {
                Multiplayer.roomScene.getChat().hide();
            }
        }
        if (length > 1) {
            if (time < 0.5f) {
                setBgFade(time * 2);
            } else if (length - time < 0.5f) {
                setBgFade((length - time) * 2);
            } else if (time >= 0.5f && time - dt < 0.5f)
                setBgFade(1);
        }

        mark.setTexture(getRankingTexture());

        if (time >= length) {
            isbreak = false;
            over = true;
            resumeBgFade();
            if (mark != null) {
                mark.removeSelf();
            }
            for (final Sprite sp : arrows) {
                sp.removeSelf();
            }
            passfail.removeSelf();
        }
    }

}
