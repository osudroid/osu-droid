package ru.nsu.ccfit.zuev.osu.game;

import com.reco1l.verktex.ui.TransformsKt;
import com.osudroid.ui.GameTransforms;
import android.graphics.PointF;

import com.reco1l.verktex.ui.container.Container;
import com.osudroid.ui.ComponentExtensions;
import com.osudroid.ui.Components;
import com.osudroid.ui.SkinTextures;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.data.Anchor;
import com.osudroid.beatmaps.hitobjects.BankHitSampleInfo;
import com.osudroid.beatmaps.hitobjects.Spinner;
import com.osudroid.game.GameplayHitSampleInfo;
import com.osudroid.game.GameplaySequenceHitSampleInfo;


import java.util.ArrayList;

import ru.nsu.ccfit.zuev.audio.serviceAudio.SongService;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.Constants;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.scoring.ScoreNumber;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class GameplaySpinner extends GameObject {
    private final Sprite background;
    private final Sprite circle;
    private final Sprite approachCircle;
    private final Sprite metre;
    private float metreY;
    private final Sprite spinText;
    private final Texture.Region metreRegion;
    private final Sprite clearText;
    private final ScoreNumber bonusScore;

    protected Spinner beatmapSpinner;
    protected PointF oldMouse;
    protected GameObjectListener listener;
    protected Container scene;
    protected int fullRotations = 0;
    protected float rotations = 0;
    protected float needRotations;
    protected boolean clear = false;
    protected int bonusScoreCounter = 1;
    protected StatisticV2 stat;
    protected float passedTime;
    protected float duration;

    protected final boolean isSpinnerFrequencyModulate;
    protected final ArrayList<GameplayHitSampleInfo> hitSamples = new ArrayList<>(5);
    protected final GameplaySequenceHitSampleInfo spinnerSpinSample;
    protected final GameplaySequenceHitSampleInfo spinnerBonusSample;

    protected final PointF currMouse = new PointF();

    public GameplaySpinner() {
        ResourceManager.getInstance().checkSpinnerTextures();
        position.set(Constants.MAP_WIDTH / 2f, Constants.MAP_HEIGHT / 2f);
        Utils.trackToRealCoords(position);

        background = new Sprite(ResourceManager.getInstance().getTexture("spinner-background"));
        background.setOrigin(Anchor.Center);
        Components.keepTextureSize(background);
        background.setPosition(position.x, position.y);
        background.setScale(Config.getRES_WIDTH() / background.getTextureRegion().getDisplayWidth());

        circle = new Sprite(ResourceManager.getInstance().getTexture("spinner-circle"));
        circle.setOrigin(Anchor.Center);
        Components.keepTextureSize(circle);
        circle.setPosition(position.x, position.y);

        metreRegion = ResourceManager.getInstance().getTexture("spinner-metre");

        metre = new Sprite(metreRegion);
        metre.setScaleType(ScaleType.Stretch);
        metre.setPosition(Components.getX(background) - getBackgroundWidthScaled() / 2f, position.y);
        Components.setWidth(metre, getBackgroundWidthScaled());
        Components.setHeight(metre, getBackgroundHeightScaled());

        approachCircle = new Sprite(ResourceManager.getInstance().getTexture("spinner-approachcircle"));
        approachCircle.setOrigin(Anchor.Center);
        Components.keepTextureSize(approachCircle);
        approachCircle.setPosition(position.x, position.y);

        spinText = new Sprite(ResourceManager.getInstance().getTexture("spinner-spin"));
        spinText.setOrigin(Anchor.Center);
        spinText.setPosition(position.x, position.y * 1.5f);

        clearText = new Sprite(ResourceManager.getInstance().getTexture("spinner-clear"));
        clearText.setOrigin(Anchor.Center);
        clearText.setPosition(position.x, position.y * 0.5f);

        bonusScore = new ScoreNumber(position.x, position.y + 100, "", 1.1f, true);

        isSpinnerFrequencyModulate = OsuSkin.get().isSpinnerFrequencyModulate();
        spinnerSpinSample = new GameplaySequenceHitSampleInfo();
        spinnerBonusSample = new GameplaySequenceHitSampleInfo();

        // Spinners always end combo.
        endsCombo = true;
    }

    public void init(final GameObjectListener listener, final Container scene,
                     final Spinner beatmapSpinner, final float rps, final StatisticV2 stat) {
        fullRotations = 0;
        rotations = 0;
        this.scene = scene;
        this.duration = Math.max((float) beatmapSpinner.getDuration() / 1000f, 0);
        this.beatmapSpinner = beatmapSpinner;

        needRotations = rps * duration;
        if (duration < 0.05f) {
            needRotations = 0.1f;
        }

        this.listener = listener;
        this.stat = stat;
        clear = duration <= 0f;
        bonusScoreCounter = 1;
        startHit = false;

        reloadHitSounds();
        ResourceManager.getInstance().checkSpinnerTextures();

        hitTime = (float) beatmapSpinner.startTime / 1000f;
        float timePreempt = (float) beatmapSpinner.timePreempt / 1000f;
        passedTime = -timePreempt;

        background.setVisible(!GameHelper.isTraceable() ||
                (Config.isShowFirstApproachCircle() && GameHelper.getTraceable().getFirstObject() == beatmapSpinner));

        metre.setTextureRegion(SkinTextures.cropBottom(metreRegion, 0f));
        Components.setHeight(metre, 0);
        
        scene.add(0, spinText);

        if (!GameHelper.isHidden()) {
            scene.add(0, approachCircle);
            approachCircle.setAlpha(0);

            GameTransforms.beginAbsoluteSequence(approachCircle, hitTime, sequence -> sequence
                    .fadeTo(0.75f)
                    .fadeTo(1, duration)
                    .scaleTo(2)
                    .scaleTo(0, duration));
        }

        scene.add(0, circle);
        scene.add(0, metre);
        scene.add(0, background);

        float fadeDuration = timePreempt * 0.25f;
        float fadeInStartTime = hitTime - fadeDuration;

        if (background.isVisible()) {
            background.setAlpha(0);
            GameTransforms.beginAbsoluteSequence(background, fadeInStartTime, sequence -> sequence.fadeIn(fadeDuration));
        }

        circle.setAlpha(0);
        GameTransforms.beginAbsoluteSequence(circle, fadeInStartTime, sequence -> sequence.fadeIn(fadeDuration));

        metreY = Components.getY(background) - getBackgroundHeightScaled() / 2f;
        ComponentExtensions.setY(metre, Components.getY(background) + getBackgroundHeightScaled() / 2f);

        metre.setAlpha(0);
        GameTransforms.beginAbsoluteSequence(metre, fadeInStartTime, sequence -> sequence.fadeIn(fadeDuration));

        spinText.setAlpha(0);
        GameTransforms.beginAbsoluteSequence(spinText, fadeInStartTime, sequence -> sequence
                .fadeIn(fadeDuration)
                .then(timePreempt / 2)
                .fadeOut(fadeDuration));

        oldMouse = null;

        setLifetimeEnd(Float.MAX_VALUE);
    }

    private float getBackgroundWidthScaled() {
        return background.getTextureRegion().getDisplayWidth() * background.getScaleX();
    }

    private float getBackgroundHeightScaled() {
        return background.getTextureRegion().getDisplayHeight() * background.getScaleY();
    }

    protected void detachFromScene() {
        if (scene == null) {
            return;
        }

        TransformsKt.clearTransforms(clearText);
        scene.minusAssign(clearText);

        TransformsKt.clearTransforms(spinText);
        scene.minusAssign(spinText);

        TransformsKt.clearTransforms(background);
        scene.minusAssign(background);

        TransformsKt.clearTransforms(approachCircle);
        approachCircle.removeSelf();

        TransformsKt.clearTransforms(circle);
        scene.minusAssign(circle);

        TransformsKt.clearTransforms(metre);
        scene.minusAssign(metre);

        scene.minusAssign(bonusScore);
        setLifetimeEnd(hitTime + duration);
        scene = null;
    }

    void removeFromScene() {
        if (scene == null) {
            return;
        }

        detachFromScene();

        int score = 0;
        if (replayObjectData != null) {
            //int bonusRot = (int) (replayData.accuracy / 4 - needRotations + 1);
            //while (bonusRot < 0) {
            //    bonusRot++;
            //    listener.onSpinnerHit(id, 1000, false, 0);
            //}

            //if (rotations count < the rotations in replay), let rotations count = the rotations in replay
            while (fullRotations + this.bonusScoreCounter < replayObjectData.accuracy / 4 + 1){
                fullRotations++;
                listener.onSpinnerHit(id, 1000, false, 0);
            }
            if (fullRotations >= needRotations)
                clear = true;
        }
        float percentfill = (Math.abs(rotations) + fullRotations) / needRotations;
        if(needRotations <= 0.1f){
            clear = true;
            percentfill = 1;
        }
        if (percentfill > 0.9f) {
            score = 50;
        }
        if (percentfill > 0.95f) {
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

                if (clear) {
                    scene.plusAssign(clearText);
                }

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
            circle.setRotationZ((float) Math.toDegrees(Utils.direction(currMouse)));

            var len1 = Utils.length(currMouse);
            var len2 = Utils.length(oldMouse);
            var dfill = (currMouse.x / len1) * (oldMouse.y / len2) - (currMouse.y / len1) * (oldMouse.x / len2);

            if (Math.abs(len1) < 0.0001f || Math.abs(len2) < 0.0001f)
                dfill = 0;

            if (autoPlay) {
                dfill = 5 * 4 * dt;
                circle.setRotationZ((rotations + dfill / 4f) * 360);
                //auto时，FL光圈绕中心旋转
                if (GameHelper.isAutoplay() || GameHelper.isAutopilot()) {
                    float angle = (rotations + dfill / 4f) * 360;
                    float pX = position.x + 50 * (float)Math.sin(angle);
                    float pY = position.y + 50 * (float)Math.cos(angle);
                    listener.updateAutoBasedPos(pX, pY);
                }
            }

            rotations += dfill / 4f;
            float percentfill = (Math.abs(rotations) + fullRotations) / needRotations;

            if (dfill != 0) {
                updateSpinSampleFrequency(percentfill);
                spinnerSpinSample.play();
            } else {
                spinnerSpinSample.stopAll();
            }

            if (percentfill > 1 || clear) {
                percentfill = 1;

                if (!clear) {
                    scene.plusAssign(clearText);
                    clearText.setAlpha(0f);
                    TransformsKt.fadeIn(clearText, 0.25f);
                    clearText.setScale(1.5f);
                    TransformsKt.scaleTo(clearText, 1, 0.25f);

                    clear = true;

                    // rotations is intentionally NOT reset here. Resetting would shift the first bonus threshold from
                    // ceil(needRotations) to needRotations + 1, matching osu!stable but reducing the highest possible
                    // obtainable score and altering leaderboard balance.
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

            float fillOffset = 1 - Math.min(1, Math.abs(percentfill));

            Components.setHeight(metre, getBackgroundHeightScaled() * Math.min(1, Math.abs(percentfill)));
            metre.setPosition(Components.getX(metre), metreY + getBackgroundHeightScaled() * fillOffset);

            metre.setTextureRegion(SkinTextures.cropBottom(metreRegion, Math.min(1, Math.abs(percentfill))));

            oldMouse.set(currMouse);
        }

        if (passedTime >= duration) {
            removeFromScene();
        }
    }

    @Override
    public void onExpire() {
        detachFromScene();
        stopLoopingSamples();

        for (int i = hitSamples.size() - 1; i >= 0; --i) {
            hitSamples.get(i).release();
        }

        hitSamples.clear();
        GameObjectPool.getInstance().putSpinner(this);
    }

    @Override
    public boolean isJudged() {
        // In remove spinner lock mode, the spinner is assumed to be judged to allow other objects to be judged while
        // the spinner is still active.
        return Config.isRemoveSliderLock() || passedTime >= duration;
    }

    protected void applySeekRotations() {
        float totalRotations = 5f * passedTime;
        int wholeRotations = (int) totalRotations;

        if (clear) {
            // Already cleared (e.g. zero-duration spinner); all whole rotations are bonus.
            for (int i = 0; i < wholeRotations; i++) {
                bonusScoreCounter++;
                listener.onSpinnerHit(id, 1000, false, 0);
                float rate = 0.375f;

                if (GameHelper.getHealthDrain() > 0) {
                    rate = 1 + (GameHelper.getHealthDrain() / 4f);
                }

                stat.changeHp(rate * 0.01f * duration / needRotations);
            }

            rotations = totalRotations - wholeRotations;
        } else {
            // ceil(needRotations) - 1 rotations are pre-clear; bonus rotations begin at ceil(needRotations) total.
            int preClear = Math.min(wholeRotations, (int) Math.ceil(needRotations) - 1);

            for (int i = 0; i < preClear; i++) {
                fullRotations++;
                stat.registerSpinnerHit();
                float rate = 0.375f;

                if (GameHelper.getHealthDrain() > 0) {
                    rate = 1 + (GameHelper.getHealthDrain() / 2f);
                }

                stat.changeHp(rate * 0.01f * duration / needRotations);
            }

            if (totalRotations > needRotations) {
                clear = true;
                int bonus = Math.max(0, wholeRotations - (int) Math.ceil(needRotations) + 1);

                for (int i = 0; i < bonus; i++) {
                    bonusScoreCounter++;
                    listener.onSpinnerHit(id, 1000, false, 0);
                    float rate = 0.375f;

                    if (GameHelper.getHealthDrain() > 0) {
                        rate = 1 + (GameHelper.getHealthDrain() / 4f);
                    }

                    stat.changeHp(rate * 0.01f * duration / needRotations);
                }
            }

            rotations = totalRotations - wholeRotations;
        }
    }

    protected void reloadHitSounds() {
        var parsedSamples = beatmapSpinner.getSamples();
        hitSamples.ensureCapacity(parsedSamples.size());

        for (int i = 0, size = parsedSamples.size(); i < size; ++i) {
            var gameplaySample = GameplayHitSampleInfo.obtain();
            gameplaySample.init(parsedSamples.get(i));

            if (GameHelper.isSamplesMatchPlaybackRate()) {
                gameplaySample.setFrequency(GameHelper.getSpeedMultiplier());
            }

            hitSamples.add(gameplaySample);
        }

        spinnerSpinSample.reset();
        spinnerBonusSample.reset();

        float startTime = (float) beatmapSpinner.startTime;

        for (int i = 0, size = beatmapSpinner.getAuxiliarySamples().size(); i < size; ++i) {
            if (spinnerSpinSample.isInitialized() && spinnerBonusSample.isInitialized()) {
                break;
            }

            var auxiliarySample = beatmapSpinner.getAuxiliarySamples().get(i);
            var firstSample = auxiliarySample.get(0).getSecond();

            if (!(firstSample instanceof BankHitSampleInfo bankSample)) {
                continue;
            }

            if (bankSample.name.equals("spinnerbonus")) {
                spinnerBonusSample.init(startTime, auxiliarySample);
            } else if (bankSample.name.equals("spinnerspin")) {
                spinnerSpinSample.init(startTime, auxiliarySample);
            }
        }

        spinnerSpinSample.setLooping(true);

        var muted = GameHelper.getMuted();

        if (muted != null && muted.affectsHitSounds()) {
            float volume = muted.volumeAt(stat.getCombo());

            spinnerSpinSample.setVolume(volume);
            spinnerBonusSample.setVolume(volume);
        }
    }

    protected void playAndFreeHitSamples(int obtainedScore) {
        if (obtainedScore > 0) {
            listener.playHitSamples(hitSamples);
        }

        for (int i = hitSamples.size() - 1; i >= 0; --i) {
            hitSamples.get(i).release();
        }

        hitSamples.clear();
    }

    @Override
    public void stopLoopingSamples() {
        spinnerSpinSample.stopAll();
    }

    protected void updateSamples(float dt) {
        spinnerSpinSample.update(dt);
        spinnerBonusSample.update(dt);
    }

    protected void updateSpinSampleFrequency(float progress) {
        boolean applyTrackRate = GameHelper.isSamplesMatchPlaybackRate();

        if (isSpinnerFrequencyModulate) {
            // Note that osu!stable sets the frequency directly at BassSoundProvider level.
            // This implementation tries to closely follow that behavior with the default frequency in mind.
            float frequency = Math.min(100000, 20000 + 40000 * progress) / SongService.defaultFrequency;

            if (applyTrackRate) {
                frequency *= GameHelper.getSpeedMultiplier();
            }

            spinnerSpinSample.setFrequency(frequency);
        } else if (applyTrackRate) {
            spinnerSpinSample.setFrequency(GameHelper.getSpeedMultiplier());
        } else {
            spinnerSpinSample.setFrequency(1);
        }
    }
}
