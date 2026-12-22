package ru.nsu.ccfit.zuev.osu.game;

import com.osudroid.ui.Components;
import com.reco1l.verktex.ui.TransformsKt;
import com.osudroid.ui.GameTransforms;
import android.graphics.PointF;

import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.data.Anchor;
import com.osudroid.beatmaps.hitobjects.Spinner;


import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.Constants;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.scoring.ScoreNumber;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;

/**
 * Created by dgsrz on 15/10/19.
 */
public class GameplayModernSpinner extends GameplaySpinner {

    private final Sprite middle;
    private final Sprite middle2;
    private final Sprite bottom;
    private final Sprite top;
    private final Sprite glow;
    private final ScoreNumber bonusScore;

    public GameplayModernSpinner() {
        ResourceManager.getInstance().checkEvoSpinnerTextures();
        position.set(Constants.MAP_WIDTH / 2f, Constants.MAP_HEIGHT / 2f);
        Utils.trackToRealCoords(position);

        middle = new Sprite(ResourceManager.getInstance().getTexture("spinner-middle"));
        middle.setOrigin(Anchor.Center);
        Components.keepTextureSize(middle);
        middle.setPosition(position.x, position.y);

        middle2 = new Sprite(ResourceManager.getInstance().getTexture("spinner-middle2"));
        middle2.setOrigin(Anchor.Center);
        Components.keepTextureSize(middle2);
        middle2.setPosition(position.x, position.y);

        bottom = new Sprite(ResourceManager.getInstance().getTexture("spinner-bottom"));
        bottom.setOrigin(Anchor.Center);
        Components.keepTextureSize(bottom);
        bottom.setPosition(position.x, position.y);

        top = new Sprite(ResourceManager.getInstance().getTexture("spinner-top"));
        top.setOrigin(Anchor.Center);
        Components.keepTextureSize(top);
        top.setPosition(position.x, position.y);

        glow = new Sprite(ResourceManager.getInstance().getTexture("spinner-glow"));
        glow.setOrigin(Anchor.Center);
        Components.keepTextureSize(glow);
        glow.setPosition(position.x, position.y);

        bonusScore = new ScoreNumber(position.x, position.y + 100, "", 1.1f, true);

        // Spinners always end combo.
        endsCombo = true;
    }

    @Override
    public void init(final GameObjectListener listener, final Container scene,
                     final Spinner beatmapSpinner, final float rps, final StatisticV2 stat) {
        this.scene = scene;
        this.beatmapSpinner = beatmapSpinner;
        this.listener = listener;
        this.stat = stat;
        hitTime = (float) beatmapSpinner.startTime / 1000;
        duration = Math.max((float) beatmapSpinner.getDuration() / 1000f, 0);
        needRotations = rps * duration;

        if (duration < 0.05f) {
            needRotations = 0.1f;
        }

        clear = duration <= 0f;
        fullRotations = 0;
        rotations = 0;
        bonusScoreCounter = 1;
        startHit = false;

        reloadHitSounds();

        glow.setAlpha(0f);
        glow.setScale(0.9f);
        glow.setColor(0f, 0.8f, 1f);

        boolean isBackgroundVisible = (!GameHelper.isTraceable() ||
                (Config.isShowFirstApproachCircle() && GameHelper.getTraceable().getFirstObject() == beatmapSpinner));

        if (isBackgroundVisible) {
            middle.setAlpha(0);
            middle.setScale(0.9f);
            middle2.setAlpha(0);
            middle2.setScale(0.9f);
        }

        bottom.setAlpha(0f);
        bottom.setScale(0.9f);

        top.setAlpha(0f);
        top.setScale(0.9f);

        scene.plusAssign(glow);
        scene.plusAssign(bottom);
        scene.plusAssign(top);

        if (isBackgroundVisible) {
            scene.plusAssign(middle);
            scene.plusAssign(middle2);
        }

        float timePreempt = (float) beatmapSpinner.timePreempt / 1000f;
        passedTime = -timePreempt;

        fadeIn(top);
        fadeIn(bottom);

        if (isBackgroundVisible) {
            fadeIn(middle);
            fadeIn(middle2);
        }

        setLifetimeEnd(Float.MAX_VALUE);
    }

    private void fadeIn(Sprite sprite) {
        float timePreempt = (float) beatmapSpinner.timePreempt / 1000;

        GameTransforms.beginAbsoluteSequence(sprite, hitTime - timePreempt,
                sequence -> sequence.fadeIn(timePreempt));
    }

    @Override
    public void update(final float dt) {
        passedTime = listener.getElapsedTime() - hitTime;

        // Allow the spinner to fully fade in first before receiving spins.
        if (passedTime < 0) {
            return;
        }

        if (!startHit) {
            listener.onSpinnerStart(id);
            startHit = true;

            // Fast-forward rotation state when spawned mid-spinner after a seek in Autoplay.
            if (autoPlay && passedTime > 0) {
                applySeekRotations();

                // Unlike GameplaySpinner, GameplayModernSpinner has no clearText sprite; clear state is applied
                // visually on next frame.
                if (bonusScoreCounter > 1) {
                    bonusScore.setText(String.valueOf((bonusScoreCounter - 1) * 1000));
                    scene.plusAssign(bonusScore);
                }
            }
        }

        updateSamples(dt);
        PointF mouse = null;

        for (int i = 0, count = listener.getCursorsCount(); i < count; ++i) {
            var cursor = listener.getCursor(i);
            var latestEvent = cursor.getLatestEvent();

            if (mouse == null) {
                if (autoPlay) {
                    mouse = position;
                } else {
                    if (latestEvent != null && !latestEvent.isActionUp()) {
                        mouse = latestEvent.position;
                    } else {
                        continue;
                    }
                }
                currMouse.set(mouse.x - position.x, mouse.y - position.y);
            }

            if (oldMouse == null || (!autoPlay && latestEvent != null && latestEvent.isActionDown())) {
                if (oldMouse == null) {
                    oldMouse = new PointF();
                }
                oldMouse.set(currMouse);
                return;
            }
        }

        if (mouse != null) {
            float degree = (float) Math.toDegrees(Utils.direction(currMouse));
            top.setRotationZ(degree);
            bottom.setRotationZ(degree / 2);

            var len1 = Utils.length(currMouse);
            var len2 = Utils.length(oldMouse);
            var dFill = (currMouse.x / len1) * (oldMouse.y / len2) - (currMouse.y / len1) * (oldMouse.x / len2);

            if (Math.abs(len1) < 0.0001f || Math.abs(len2) < 0.0001f)
                dFill = 0;

            if (autoPlay) {
                dFill = 5 * 4 * dt;
                degree = (rotations + dFill / 4f) * 360;
                top.setRotationZ(degree);
                //auto时，FL光圈绕中心旋转
                if (GameHelper.isAutopilot() || GameHelper.isAutoplay()) {
                    float pX = position.x + 50 * (float) Math.sin(degree);
                    float pY = position.y + 50 * (float) Math.cos(degree);
                    listener.updateAutoBasedPos(pX, pY);
                }
                // bottom.setRotationZ(-degree);
            }

            rotations += dFill / 4f;
            float percentFilled = (Math.abs(rotations) + fullRotations) / needRotations;
            float percent = Math.min(percentFilled, 1);

            if (dFill != 0) {
                updateSpinSampleFrequency(percentFilled);
                spinnerSpinSample.play();
            } else {
                spinnerSpinSample.stopAll();
            }

            middle.setColor(1, 1 - percent, 1 - percent);
            top.setScale(0.9f + percent * 0.1f);
            bottom.setScale(0.9f + percent * 0.1f);

            if (middle.isVisible()) {
                middle.setScale(0.9f + percent * 0.1f);
            }

            if (middle2.isVisible()) {
                middle2.setScale(0.9f + percent * 0.1f);
            }

            glow.setAlpha(percent * 0.8f);
            glow.setScale(0.9f + percent * 0.1f);

            if (percentFilled > 1 || clear) {
                if (!clear) {
                    // Clear Sprite
                    clear = true;

                    // rotations is intentionally NOT reset here. Resetting would shift the first bonus threshold
                    // from ceil(needRotations) to needRotations + 1, matching osu!lazer but reducing Autoplay
                    // scores and altering overall game balance.
                }

                if (Math.abs(rotations) > 1) {
                    rotations -= 1 * Math.signum(rotations);
                    bonusScore.setText(String.valueOf(bonusScoreCounter * 1000));
                    listener.onSpinnerHit(id, 1000, false, 0);
                    bonusScoreCounter++;
                    if (bonusScore.getParent() == null) {
                        scene.plusAssign(bonusScore);
                    }
                    spinnerBonusSample.play();

                    GameTransforms.beginSequence(glow, sequence -> sequence
                            .colorTo(0, 1, 0.8f)
                            .colorTo(1, 1, 1, 0.1f)
                            .then()
                            .colorTo(1, 0, 1)
                            .colorTo(0.8f, 1, 1, 0.1f));

                    float rate = 0.375f;
                    if (GameHelper.getHealthDrain() > 0) {
                        rate = 1 + (GameHelper.getHealthDrain() / 4f);
                    }
                    stat.changeHp(rate * 0.01f * duration / needRotations);
                }
            } else if (Math.abs(rotations) > 1) {
                rotations -= 1 * Math.signum(rotations);
                if (replayObjectData == null || replayObjectData.accuracy / 4 > fullRotations) {
                    fullRotations++;
                    stat.registerSpinnerHit();
                    float rate = 0.375f;
                    if (GameHelper.getHealthDrain() > 0) {
                        rate = 1 + (GameHelper.getHealthDrain() / 2f);
                    }
                    stat.changeHp(rate * 0.01f * duration / needRotations);
                }
            }

            oldMouse.set(currMouse);
        }

        if (passedTime >= duration) {
            removeFromScene();
        }
    }

    @Override
    protected void detachFromScene() {
        if (scene == null) {
            return;
        }

        setLifetimeEnd((float) beatmapSpinner.getEndTime() / 1000);

        TransformsKt.clearTransforms(middle);
        scene.minusAssign(middle);

        TransformsKt.clearTransforms(middle2);
        scene.minusAssign(middle2);

        TransformsKt.clearTransforms(bottom);
        scene.minusAssign(bottom);

        TransformsKt.clearTransforms(top);
        scene.minusAssign(top);

        TransformsKt.clearTransforms(glow);
        scene.minusAssign(glow);

        scene.minusAssign(bonusScore);
        scene = null;
    }

    public void removeFromScene() {
        if (scene == null) {
            return;
        }

        detachFromScene();

        int score = 0;
        if (replayObjectData != null) {
            while (fullRotations + bonusScoreCounter < replayObjectData.accuracy / 4 + 1) {
                fullRotations++;
                listener.onSpinnerHit(id, 1000, false, 0);
            }
            clear = fullRotations >= needRotations;
        }
        float percentFilled = (Math.abs(rotations) + fullRotations)
                / needRotations;
        if (percentFilled > 0.9f) {
            score = 50;
        }
        if (percentFilled > 0.95f) {
            score = 100;
        }
        if (clear) {
            score = 300;
        }
        if (replayObjectData != null) {
            score = switch (replayObjectData.accuracy % 4) {
                case 0 -> 0;
                case 1 -> 50;
                case 2 -> 100;
                case 3 -> 300;
                default -> score;
            };
        }
        stopLoopingSamples();
        listener.onSpinnerHit(id, score, endsCombo, this.bonusScoreCounter + fullRotations - 1);
        playAndFreeHitSamples(score);
    }
}
