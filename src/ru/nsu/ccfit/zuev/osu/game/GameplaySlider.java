package ru.nsu.ccfit.zuev.osu.game;

import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.ui.TransformsKt;
import com.osudroid.ui.GameTransforms;
import android.graphics.PointF;

import com.reco1l.verktex.math.Easing;
import com.edlplan.framework.math.FMath;
import com.edlplan.framework.math.line.LinePath;
import com.edlplan.osu.support.slider.SliderBody;
import com.osudroid.game.CursorEvent;
import com.osudroid.game.PressResult;
import com.osudroid.game.ShakeKt;
import com.osudroid.utils.Execution;
import com.reco1l.verktex.ui.container.Container;
import com.osudroid.ui.SkinTextures;
import com.reco1l.verktex.ui.Component;
import com.reco1l.verktex.ui.AnimatedSprite;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.data.Anchor;
import com.osudroid.beatmaps.HitWindow;
import com.osudroid.beatmaps.constants.HitObjectType;
import com.osudroid.beatmaps.hitobjects.BankHitSampleInfo;
import com.osudroid.beatmaps.hitobjects.HitObject;
import com.osudroid.beatmaps.hitobjects.Slider;
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderTick;
import com.osudroid.beatmaps.sections.BeatmapControlPoints;
import com.osudroid.game.GameplayHitSampleInfo;
import com.osudroid.game.GameplaySequenceHitSampleInfo;
import com.osudroid.math.Precision;
import com.osudroid.mods.ModHidden;
import com.osudroid.mods.ModSynesthesia;
import com.osudroid.ui.v2.game.SliderTickSprite;
import com.osudroid.ui.v2.game.CirclePiece;
import com.osudroid.ui.v2.game.NumberedCirclePiece;
import com.osudroid.ui.v2.game.SliderTickContainer;
import com.reco1l.framework.Color4;


import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.game.GameHelper.SliderPath;
import ru.nsu.ccfit.zuev.osu.scoring.ResultType;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

import java.util.ArrayList;
import java.util.BitSet;

public class GameplaySlider extends GameObject {
    private static final String sliderStartCircleTexture = "sliderstartcircle";
    private static final String sliderStartCircleOverlayTexture = "sliderstartcircleoverlay";
    private static final String sliderEndCircleTexture = "sliderendcircle";
    private static final String sliderEndCircleOverlayTexture = "sliderendcircleoverlay";

    // Avoid rebuilding slider body mesh for tiny length deltas every frame.
    private static final float snakeLengthUpdateThreshold = 0.75f;

    private static final double reverseArrowPulsePeriod = 0.3;
    private static final double reverseArrowPulseOutDuration = 0.035;
    private static final double reverseArrowPulseInDuration = 0.25;
    private static final float reverseArrowPulseScale = 1.3f;
    private static final float reverseArrowFadeIn = 0.15f;

    private final Sprite approachCircle;
    private final Sprite startArrow, endArrow;
    private Slider beatmapSlider;
    private BeatmapControlPoints controlPoints;
    private Container scene;
    private StatisticV2 stat;
    private GameObjectListener listener;
    private SliderPath path;
    private HitWindow hitWindow;
    private double elapsedSpanTime;
    private float timePreempt;
    private double duration;
    private double spanDuration;
    private int completedSpanCount;
    private boolean reverse;
    private final boolean isSliderBallFlip;
    private boolean shouldSnakeOut;

    private final ArrayList<ArrayList<GameplayHitSampleInfo>> nestedHitSamples = new ArrayList<>(10);
    private final GameplaySequenceHitSampleInfo sliderSlideSample;
    private final GameplaySequenceHitSampleInfo sliderWhistleSample;

    private boolean headWasHit;
    private int currentNestedObjectIndex;
    private int ticksGot;
    private int currentTickSpriteIndex;

    private int trackingCursorId = -1;
    private boolean isTracking;
    private boolean spanStarted;

    private final Sprite followCircle;

    // Temporarily used PointF to avoid allocations
    private final PointF tmpPoint = new PointF();
    private final PointF tmpTargetPoint = new PointF();
    private float ballAngle;

    private boolean kiai;
    private Color4 bodyColor = new Color4();
    private Color4 circleColor = new Color4();

    //for replay
    private int firstHitAccuracy;
    private final BitSet tickSet = new BitSet();
    private int replayTickIndex;

    private LinePath superPath = null;
    private float superPathMaxLength;
    private boolean preStageFinish = false;
    private float lastSnakeInLength;
    private float lastSnakeOutStartLength;
    private float lastSnakeOutEndLength;

    private final SliderBody sliderBody;
    // Whether the head's late miss fade is placed and not ended, cancelled when the slider repeats.
    private boolean isSliderHeadLateMissFadePending;

    /**
     * The absolute slider's path end position.
     * This already takes into account the absolute object's position.
     */
    private final PointF pathEndPosition = new PointF();

    /**
     * The slider ball sprite.
     */
    private final AnimatedSprite ball;

    /**
     * The start circle piece of the slider.
     */
    private final NumberedCirclePiece headCirclePiece;

    /**
     * The end circle piece of the slider.
     */
    private final CirclePiece tailCirclePiece;

    /**
     * The slider tick container.
     */
    private final SliderTickContainer tickContainer;

    /**
     * Whether the slider has ended (and all its spans).
     */
    private boolean isOver;

    /**
     * Whether the cursor is in the slider's radius.
     */
    private boolean isInRadius;


    public GameplaySlider() {

        headCirclePiece = new NumberedCirclePiece(sliderStartCircleTexture, sliderStartCircleOverlayTexture);
        tailCirclePiece = new CirclePiece(sliderEndCircleTexture, sliderEndCircleOverlayTexture);

        approachCircle = new Sprite();
        approachCircle.setOrigin(Anchor.Center);

        startArrow = new Sprite(ResourceManager.getInstance().getTexture("reversearrow"));
        startArrow.setOrigin(Anchor.Center);

        endArrow = new Sprite(ResourceManager.getInstance().getTexture("reversearrow"));
        endArrow.setOrigin(Anchor.Center);

        ball = new AnimatedSprite(SkinTextures.skinFrames("sliderb", false), 60f);
        ball.setOrigin(Anchor.Center);

        // Avoid to use AnimatedSprite if not necessary.
        if (ResourceManager.getInstance().isTextureLoaded("sliderfollowcircle-0")) {
            followCircle = new AnimatedSprite(SkinTextures.skinFrames("sliderfollowcircle", true), OsuSkin.get().getAnimationFramerate());
        } else {
            followCircle = new Sprite(ResourceManager.getInstance().getTexture("sliderfollowcircle"));
        }
        followCircle.setOrigin(Anchor.Center);

        sliderBody = new SliderBody(OsuSkin.get().isSliderHintEnable());
        tickContainer = new SliderTickContainer();
        isSliderBallFlip = OsuSkin.get().isSliderBallFlip();

        sliderSlideSample = new GameplaySequenceHitSampleInfo();
        sliderWhistleSample = new GameplaySequenceHitSampleInfo();
    }

    public void init(final GameObjectListener listener, final Container scene, final StatisticV2 stat,
                     final Slider beatmapSlider, final BeatmapControlPoints controlPoints, final Color4 comboColor,
                     final Color4 borderColor, final SliderPath sliderPath, final SliderBody.RenderPathCache buildCache) {
        this.listener = listener;
        this.scene = scene;
        this.stat = stat;
        this.beatmapSlider = beatmapSlider;
        this.controlPoints = controlPoints;

        var stackedPosition = beatmapSlider.getScreenSpaceGameplayStackedPosition();
        position.set(stackedPosition.x, stackedPosition.y);

        hitTime = (float) beatmapSlider.startTime / 1000;
        timePreempt = (float) beatmapSlider.timePreempt / 1000;
        endsCombo = beatmapSlider.isLastInCombo();
        elapsedSpanTime = -timePreempt;
        duration = beatmapSlider.getDuration() / 1000;
        spanDuration = beatmapSlider.getSpanDuration() / 1000;
        path = sliderPath;
        hitWindow = beatmapSlider.getHead().hitWindow;
        trackingCursorId = -1;
        isTracking = false;
        headWasHit = false;

        reloadHitSounds();

        float initialModifierTime = hitTime - timePreempt;
        float scale = beatmapSlider.getScreenSpaceGameplayScale();

        isOver = false;
        isInRadius = false;
        spanStarted = false;

        reverse = false;
        startHit = false;
        shouldSnakeOut = false;
        ticksGot = 0;
        completedSpanCount = 0;
        currentTickSpriteIndex = 0;
        replayTickIndex = 0;
        firstHitAccuracy = 0;
        tickSet.clear();
        kiai = GameHelper.isKiai();
        preStageFinish = false;
        superPathMaxLength = 0;
        lastSnakeInLength = Float.NaN;
        lastSnakeOutStartLength = Float.NaN;
        lastSnakeOutEndLength = Float.NaN;
        bodyColor = comboColor;
        if (!OsuSkin.get().isSliderFollowComboColor()) {
            var skinBodyColor = OsuSkin.get().getSliderBodyColor();
            bodyColor = skinBodyColor != null ? skinBodyColor : comboColor;
        }
        circleColor = comboColor;
        currentNestedObjectIndex = 0;

        boolean applyIncreasedVisibilityToCirclePiece = !GameHelper.isTraceable() ||
                (Config.isShowFirstApproachCircle() && GameHelper.getTraceable().getFirstObject() == beatmapSlider);

        // Start circle piece
        headCirclePiece.setCircleTextureRegion(sliderStartCircleTexture);
        headCirclePiece.setOverlayTextureRegion(sliderStartCircleOverlayTexture);
        headCirclePiece.showNumber();
        headCirclePiece.setScale(scale);
        headCirclePiece.setCircleColor(comboColor);
        headCirclePiece.setAlpha(0);
        headCirclePiece.setPosition(this.position.x, this.position.y);
        int comboNum = beatmapSlider.getIndexInCurrentCombo() + 1;
        if (OsuSkin.get().isLimitComboTextLength()) {
            comboNum %= 10;
        }
        headCirclePiece.setNumberText(comboNum);
        headCirclePiece.setNumberScale(OsuSkin.get().getComboTextScale());
        headCirclePiece.setVisible(applyIncreasedVisibilityToCirclePiece);

        approachCircle.setColor(comboColor.toColor3());
        approachCircle.setScale(scale * 3 * (float) (beatmapSlider.timePreempt / GameHelper.getOriginalTimePreempt()));
        approachCircle.setAlpha(0);
        approachCircle.setPosition(this.position.x, this.position.y);
        approachCircle.setVisible(!GameHelper.isHidden() ||
                (Config.isShowFirstApproachCircle() && GameHelper.getHidden().getFirstObject() == beatmapSlider));

        approachCircle.setTextureRegion(ResourceManager.getInstance().getTexture(
                GameHelper.isTraceable() ? "defaultapproachcircle" : "approachcircle"));

        scene.add(0, headCirclePiece);
        scene.plusAssign(approachCircle);

        // End circle
        getPositionAt(1, false, false);
        pathEndPosition.set(tmpPoint.x, tmpPoint.y);

        var initialTailColor = GameHelper.isSynesthesia() ?
            getSynesthesiaComboColor(beatmapSlider.startTime + beatmapSlider.getSpanDuration()) :
            comboColor;

        tailCirclePiece.setScale(scale);
        tailCirclePiece.setCircleColor(initialTailColor);
        tailCirclePiece.setAlpha(0);
        tailCirclePiece.setVisible(applyIncreasedVisibilityToCirclePiece);

        var tailCirclePosition = Config.isSnakingInSliders() ? position : pathEndPosition;
        tailCirclePiece.setPosition(tailCirclePosition.x, tailCirclePosition.y);

        // Repeat arrow at start
        int spanCount = beatmapSlider.getSpanCount();
        if (spanCount > 2) {
            startArrow.setAlpha(0);
            startArrow.setScale(scale);
            startArrow.setPosition(this.position.x, this.position.y);

            getPositionAt(0, true, false);
            startArrow.setRotationZ(ballAngle);

            scene.add(0, startArrow);
        }

        // When snaking in is enabled, the first repeat or tail needs to be delayed until the snaking completes.
        float fadeInDelay = Config.isSnakingInSliders() ? timePreempt / 3 : 0;
        float headFadeIn = (float) beatmapSlider.getHead().timeFadeIn / 1000;

        // Repeat arrow at end
        if (spanCount > 1) {
            endArrow.setAlpha(0);
            endArrow.setScale(scale);

            if (Config.isSnakingInSliders()) {
                getPositionAt(0, false, true);
                endArrow.setPosition(position.x, position.y);
            } else {
                getPositionAt(1, false, true);
                endArrow.setPosition(pathEndPosition.x, pathEndPosition.y);
            }

            scene.add(0, endArrow);

            GameTransforms.beginAbsoluteSequence(GameTransforms, endArrow, initialModifierTime, sequence -> sequence
                    .then(fadeInDelay)
                    .fadeIn(reverseArrowFadeIn));
        }

        scene.add(0, tailCirclePiece);

        if (GameHelper.isHidden() && !GameHelper.getHidden().isOnlyFadeApproachCircles()) {
            float fadeOutDuration = timePreempt * (float) ModHidden.FADE_OUT_DURATION_MULTIPLIER;
            float finalTailAlpha = (headFadeIn - fadeInDelay) / headFadeIn;

            GameTransforms.beginAbsoluteSequence(GameTransforms, headCirclePiece, initialModifierTime, sequence -> sequence
                    .fadeIn(headFadeIn)
                    .then()
                    .fadeOut(fadeOutDuration));

            GameTransforms.beginAbsoluteSequence(GameTransforms, tailCirclePiece, initialModifierTime, sequence -> sequence
                    .then(fadeInDelay)
                    .fadeTo(finalTailAlpha, headFadeIn - fadeInDelay)
                    .then()
                    .fadeOut(fadeOutDuration));
        } else {
            GameTransforms.beginAbsoluteSequence(GameTransforms, headCirclePiece, initialModifierTime,
                    sequence -> sequence.fadeIn(headFadeIn));

            float mehWindow = (float) hitWindow.getMehWindow() / 1000;
            float okWindow = (float) hitWindow.getOkWindow() / 1000;

            GameTransforms.beginAbsoluteSequence(GameTransforms, headCirclePiece, hitTime + okWindow,
                    sequence -> sequence
                            .fadeOut(mehWindow - okWindow)
                            .after(e -> isSliderHeadLateMissFadePending = false));
            isSliderHeadLateMissFadePending = true;

            GameTransforms.beginAbsoluteSequence(GameTransforms, tailCirclePiece, initialModifierTime, sequence -> sequence
                    .then(fadeInDelay)
                    .fadeIn(headFadeIn));
        }

        if (approachCircle.isVisible()) {
            Easing easing;
            var approachDifferentMod = GameHelper.getApproachDifferent();

            if (approachDifferentMod != null) {
                approachCircle.setScale(scale * approachDifferentMod.getScale());
                easing = approachDifferentMod.getEasing();
            } else {
                easing = Easing.None;
            }

            GameTransforms.beginAbsoluteSequence(GameTransforms, approachCircle, initialModifierTime, sequence -> sequence
                    .fadeTo(0.9f, Math.min(headFadeIn * 2, timePreempt))
                    .scaleTo(scale, timePreempt, easing)
                    .after(e -> e.setAlpha(0)));
        }

        // Slider track
        superPath = buildCache.sourcePath;
        superPathMaxLength = superPath.getMeasurer().maxLength();

        float sliderBodyWidth = OsuSkin.get().getSliderBodyWidth() * scale;
        float sliderBorderWidth = OsuSkin.get().getSliderBorderWidth() * scale;
        float sliderHintWidth = OsuSkin.get().getSliderHintWidth() * scale;
        boolean isHintVisible = OsuSkin.get().isSliderHintEnable() &&
            beatmapSlider.getDistance() > OsuSkin.get().getSliderHintShowMinLength();

        sliderBody.init(Config.isSnakingInSliders(), stackedPosition, buildCache);
        sliderBody.setBackgroundWidth(sliderBodyWidth);
        sliderBody.setBorderWidth(sliderBorderWidth);
        sliderBody.setBorderColor(borderColor);
        sliderBody.setAlpha(0);

        // Head circle not being visible means Traceable is applied to this slider
        if (GameHelper.isTraceable() && !headCirclePiece.isVisible()) {
            sliderBody.setBackgroundColor(0, 0, 0, 0);
        } else {
            sliderBody.setBackgroundColor(bodyColor, OsuSkin.get().getSliderBodyBaseAlpha());
        }

        if (isHintVisible) {
            sliderBody.setHintVisible(true);
            sliderBody.setHintWidth(sliderHintWidth);

            Color4 hintColor = OsuSkin.get().getSliderHintColor();
            if (hintColor != null) {
                sliderBody.setHintColor(hintColor, OsuSkin.get().getSliderHintAlpha());
            } else {
                sliderBody.setHintColor(bodyColor, OsuSkin.get().getSliderHintAlpha());
            }
        } else {
            sliderBody.setHintVisible(false);
        }

        scene.add(0, tickContainer);
        scene.add(0, sliderBody);

        tickContainer.init(beatmapSlider);

        if (Config.isDimHitObjects()) {
            applyDim(headCirclePiece);
            applyDim(tailCirclePiece);
            applyDim(endArrow);
            applyDim(sliderBody);
        }

        GameTransforms.beginAbsoluteSequence(GameTransforms, sliderBody, initialModifierTime, sequence -> {
            float fadeInDuration = (float) beatmapSlider.timeFadeIn / 1000;
            sequence.fadeInFromZero(fadeInDuration);

            if (GameHelper.isHidden() && !GameHelper.getHidden().isOnlyFadeApproachCircles()) {
                // New duration from completed fade in to end (before fading out)
                float fadeOutDuration = (float) duration + timePreempt - fadeInDuration;

                sequence.then().fadeOut(fadeOutDuration, Easing.OutQuad);
            }
        });

        setLifetimeEnd(Float.MAX_VALUE);
    }

    private PointF getPositionAt(final float percentage, final boolean updateBallAngle, final boolean updateEndArrowRotation) {
        int index = path.positionAt(tmpPoint, percentage);
        tmpPoint.offset(position.x, position.y);

        if (path.anchorCount < 2) {
            return tmpPoint;
        }

        if (updateBallAngle || updateEndArrowRotation) {
            // Ball rotation depends on the movement direction (reverse or forward).
            // End arrows always point backward (towards the slider body) relative to the tip.
            int direction = updateBallAngle ? (reverse ? -1 : 1) : -1;

            // Search forward from the current segment index, or backward from the previous one.
            int searchStart = direction > 0 ? index : index - 1;

            boolean found = findRotationTarget(searchStart, direction, tmpPoint, tmpTargetPoint);

            if (!found) {
                // If we reached the end of the path in the intended direction without finding a valid point
                // (e.g., at 0% or 100% progress), search in the opposite direction.
                direction = -direction;
                searchStart = direction > 0 ? index : index - 1;
                found = findRotationTarget(searchStart, direction, tmpPoint, tmpTargetPoint);

                if (found) {
                    // Reflect the target point across the current position to maintain the original intended direction.
                    tmpTargetPoint.set(tmpPoint.x * 2 - tmpTargetPoint.x, tmpPoint.y * 2 - tmpTargetPoint.y);
                }
            }

            if (found) {
                float aimRotation = (float) Math.toDegrees(Utils.direction(tmpPoint.x, tmpPoint.y, tmpTargetPoint.x, tmpTargetPoint.y));

                if (updateBallAngle) {
                    ballAngle = wrapRotation(aimRotation, ballAngle);
                } else {
                    endArrow.setRotationZ(wrapRotation(aimRotation, endArrow.getRotationZ()));
                }
            }
        }

        return tmpPoint;
    }

    /**
     * Searches for the nearest point on the path that is spatially distinct from the current position.
     * This ensures a stable direction vector even when the path contains duplicate points.
     */
    private boolean findRotationTarget(int startIndex, int direction, PointF currentPos, PointF outTarget) {
        for (int i = startIndex; i >= 0 && i < path.anchorCount; i += direction) {
            float xi = path.getX(i) + position.x;
            float yi = path.getY(i) + position.y;

            if (!Precision.almostEquals(currentPos.x, xi) || !Precision.almostEquals(currentPos.y, yi)) {
                outTarget.set(xi, yi);
                return true;
            }
        }
        return false;
    }

    /**
     * Wraps the target rotation so that it takes the shortest path (<= 180 degrees) from the current rotation.
     * Prevents visual glitches where sprites might spin 360 degrees when crossing the 180/-180 degree boundary.
     */
    private float wrapRotation(float rotation, float currentRotation) {
        while (Math.abs(rotation - currentRotation) > 180) {
            rotation += rotation < currentRotation ? 360 : -360;
        }

        return rotation;
    }

    private void removeFromScene() {
        if (scene == null) {
            return;
        }

        float modifierStartTime = hitTime +
                (float) Math.max(duration, (headWasHit ? firstHitAccuracy : hitWindow.getMehWindow()) / 1000.0);

        setLifetimeEnd(modifierStartTime);

        if (Config.isAnimateFollowCircle()) {
            if (isInRadius) {
                TransformsKt.clearTransforms(followCircle);

                GameTransforms.beginAbsoluteSequence(GameTransforms, followCircle, modifierStartTime, sequence -> {
                    sequence.scaleTo(beatmapSlider.getScreenSpaceGameplayScale() * 0.8f, 0.2f, Easing.OutQuad)
                            .fadeOut(0.2f, Easing.InQuad);
                });

                extendLifetime(followCircle);
            }
        } else {
            followCircle.removeSelf();
        }

        if (GameHelper.getHidden() != null && !GameHelper.getHidden().isOnlyFadeApproachCircles()) {
            sliderBody.removeSelf();
        } else {
            GameTransforms.beginAbsoluteSequence(GameTransforms, sliderBody, modifierStartTime, sequence -> {
                // Short fade for snaking out sliders to allow for any body color to smoothly disappear.
                sequence.fadeOut(headWasHit && shouldSnakeOut ? 0.04f : 0.24f)
                        .after(e -> Execution.updateThread(e::removeSelf));
            });

            extendLifetime(sliderBody);
        }

        if (!headCirclePiece.isAnimating()) {
            // When animating, the head circle will detach after the animation ends.
            headCirclePiece.removeSelf();
        }

        tailCirclePiece.removeSelf();
        approachCircle.removeSelf();
        startArrow.removeSelf();
        endArrow.removeSelf();
        tickContainer.removeSelf();

        stopSlidingSamples();

        for (int i = 0, iSize = nestedHitSamples.size(); i < iSize; ++i) {
            var hitSamples = nestedHitSamples.get(i);

            for (int j = hitSamples.size() - 1; j >= 0; --j) {
                hitSamples.get(j).release();
            }

            hitSamples.clear();
        }

        path = null;
        scene = null;
    }

    @Override
    public void onExpire() {
        TransformsKt.clearTransforms(headCirclePiece);
        TransformsKt.clearTransforms(tailCirclePiece);
        TransformsKt.clearTransforms(startArrow);
        TransformsKt.clearTransforms(endArrow);
        TransformsKt.clearTransforms(approachCircle);
        TransformsKt.clearTransforms(followCircle);
        TransformsKt.clearTransforms(ball);
        TransformsKt.clearTransforms(sliderBody);
        TransformsKt.clearTransforms(tickContainer);

        // Clearing modifiers may interrupt a shake. Reset its translation so it does not leak into the next use.
        headCirclePiece.setTranslationX(DimensionKt.getPx(0f));
        tailCirclePiece.setTranslationX(DimensionKt.getPx(0f));
        startArrow.setTranslationX(DimensionKt.getPx(0f));
        endArrow.setTranslationX(DimensionKt.getPx(0f));
        approachCircle.setTranslationX(DimensionKt.getPx(0f));
        sliderBody.setTranslationX(DimensionKt.getPx(0f));
        tickContainer.setTranslationX(DimensionKt.getPx(0f));

        headCirclePiece.removeSelf();
        tailCirclePiece.removeSelf();
        startArrow.removeSelf();
        endArrow.removeSelf();
        approachCircle.removeSelf();
        followCircle.removeSelf();
        ball.removeSelf();
        sliderBody.removeSelf();
        tickContainer.removeSelf();

        // removeFromScene() stops looping sounds and releases hit samples, but during a seek, onExpire() fires without
        // removeFromScene(). This causes looping sounds to continuously play after a seek, and nested hit samples
        // remain populated, so when the pool reuses this slider, reloadHitSounds() appends to them instead of an empty
        // list, resulting in doubled hitsounds at every tick/repeat.
        stopLoopingSamples();

        for (int i = 0, iSize = nestedHitSamples.size(); i < iSize; ++i) {
            var hitSamples = nestedHitSamples.get(i);

            for (int j = hitSamples.size() - 1; j >= 0; --j) {
                hitSamples.get(j).release();
            }

            hitSamples.clear();
        }

        GameObjectPool.getInstance().putSlider(this);
    }

    private void onSpanFinish() {
        if (hitWindow == null) {
            return;
        }

        ++completedSpanCount;

        int totalSpanCount = beatmapSlider.getSpanCount();
        int remainingSpans = totalSpanCount - completedSpanCount;
        boolean stillHasSpan = remainingSpans > 0;
        boolean isTracking = isTracking();

        // If slider was in reverse mode, we should swap start and end points
        var spanEndJudgementPosition = reverse ? position : pathEndPosition;

        // Do not judge slider repeats if the slider head has not been hit.
        if (startHit) {
            if (isTracking) {
                playCurrentNestedObjectHitSound();
                ticksGot++;
                tickSet.set(replayTickIndex++, true);
            } else {
                tickSet.set(replayTickIndex++, false);
            }

            if (stillHasSpan) {
                listener.onSliderHit(id, isTracking ? 30 : -1, spanEndJudgementPosition, false,
                        bodyColor, GameObjectListener.SLIDER_REPEAT, isTracking);
            }

            updateSlidingSamplesVolume();
            currentNestedObjectIndex++;
        }

        // If slider has more spans
        if (stillHasSpan) {
            reverse = !reverse;
            elapsedSpanTime -= spanDuration;

            if (isSliderBallFlip) {
                ball.setFlippedHorizontal(reverse);
            }

            // Restore ticks
            tickContainer.onNewSpan(completedSpanCount);
            currentTickSpriteIndex = reverse ? tickContainer.getChildCount() - 1 : 0;

            // Setting visibility of repeat arrows
            if (reverse) {
                if (remainingSpans <= 2) {
                    endArrow.setAlpha(0);
                    tailCirclePiece.setAlpha(0);
                } else if (GameHelper.isSynesthesia()) {
                    var newColor = getSynesthesiaComboColor(beatmapSlider.getNestedHitObjects().get(currentNestedObjectIndex));

                    tailCirclePiece.setColor(newColor.toColor3());
                }
            } else if (remainingSpans <= 2 && startHit) {
                startArrow.setAlpha(0);
                headCirclePiece.setAlpha(0);
            } else if (GameHelper.isSynesthesia()) {
                var newColor =
                    getSynesthesiaComboColor(beatmapSlider.getNestedHitObjects().get(currentNestedObjectIndex));

                headCirclePiece.setCircleColor(newColor);
            }

            ((GameScene) listener).onSliderReverse(
                    spanEndJudgementPosition,
                    reverse ? endArrow.getRotationZ() : startArrow.getRotationZ(),
                    bodyColor);

            if (elapsedSpanTime >= spanDuration) {
                // This condition can happen under low frame rate and/or short span duration, which will cause all
                // slider tick judgements in this span to be skipped. Ensure that all slider ticks in the current
                // span has been judged before proceeding to the next span.
                judgeSliderTicks();
                updateSlidingSamplesVolume();

                onSpanFinish();
            }

            return;
        }
        isOver = true;

        if (!startHit) {
            // Slider head was never hit - miss the entire slider before the end.
            onSliderHeadHit(getLateHitOffset());
        }

        // Calculating score
        int score = 0;

        if (replayObjectData == null) {
            int firstHitScore = 0;

            if (GameHelper.isScoreV2()) {
                // If ScoreV2 is active, the accuracy of hitting the slider head is additionally accounted for when judging the entire slider:
                // Getting a 300 for a slider requires getting a 300 judgement for the slider head.
                // Getting a 100 for a slider requires getting a 100 judgement or better for the slider head.
                if (Math.abs(firstHitAccuracy) <= hitWindow.getGreatWindow()) {
                    firstHitScore = 300;
                } else if (Math.abs(firstHitAccuracy) <= hitWindow.getOkWindow()) {
                    firstHitScore = 100;
                }
            }

            int totalTicks = beatmapSlider.getNestedHitObjects().size();

            if (ticksGot > 0) {
                score = 50;
            }

            if (ticksGot >= totalTicks / 2 && (!GameHelper.isScoreV2() || firstHitScore >= 100)) {
                score = 100;
            }

            if (ticksGot >= totalTicks && (!GameHelper.isScoreV2() || firstHitScore == 300)) {
                score = 300;
            }
        } else if (replayObjectData.result == ResultType.HIT300.getId()) {
            score = 300;
        } else if (replayObjectData.result == ResultType.HIT100.getId()) {
            score = 100;
        } else if (replayObjectData.result == ResultType.HIT50.getId()) {
            score = 50;
        }

        // In replays older than version 6, slider ends always give combo even when not being tracked.
        boolean awardCombo = isTracking || (replayObjectData != null && GameHelper.getReplayVersion() < 6);

        listener.onSliderHit(id, score, spanEndJudgementPosition, endsCombo, bodyColor,
            GameObjectListener.SLIDER_END, awardCombo);

        listener.onSliderEnd(id, firstHitAccuracy, tickSet);

        removeFromScene();
    }

    private void updateTracking(PointF position) {
        if (!startHit) {
            // Do not allow tracking to happen when the slider head is not yet judged.
            isTracking = false;
            trackingCursorId = -1;
            return;
        }

        updateTrackingCursor(position, false);
        updateFollowCircleTrackingState();
    }

    /**
     * Updates the tracking state and tracking cursor without updating the follow circle.
     *
     * @param position The position of the slider ball.
     * @param useExpandedFollowArea Whether cursors that are not yet tracking may begin tracking anywhere within
     *                              the expanded follow area rather than only within the slider ball.
     */
    private void updateTrackingCursor(PointF position, boolean useExpandedFollowArea) {
        if (autoPlay || replayObjectData != null) {
            trackingCursorId = 0;
            isTracking = true;
            return;
        }

        if (trackingCursorId != -1) {
            // If the slider is being tracked, we only want to check if the tracking cursor is still tracking it.
            var trackingCursor = listener.getCursor(trackingCursorId);
            var latestEvent = trackingCursor.getLatestEvent();

            if (latestEvent != null && !latestEvent.isActionUp()) {
                isTracking = isCursorTracking(position, latestEvent, useExpandedFollowArea || isTracking());
            } else {
                trackingCursorId = -1;
                isTracking = false;
            }
        }

        if (trackingCursorId == -1) {
            // Check if any cursor is tracking the slider.
            for (int i = 0, count = listener.getCursorsCount(); i < count; i++) {
                var cursor = listener.getCursor(i);
                var latestEvent = cursor.getLatestEvent();

                if (latestEvent != null && isCursorTracking(position, latestEvent, useExpandedFollowArea || isTracking())) {
                    trackingCursorId = i;
                    isTracking = true;
                    break;
                }
            }
        }
    }

    private boolean isCursorTracking(PointF trackingPosition, CursorEvent cursorEvent, boolean useExpandedFollowArea) {
        if (cursorEvent.isActionUp()) {
            return false;
        }

        if (GameHelper.isAutopilot()) {
            return true;
        }

        float trackingDistanceThresholdSquared = getTrackingDistanceThresholdSquared(useExpandedFollowArea);
        return Utils.squaredDistance(trackingPosition, cursorEvent.position) <= trackingDistanceThresholdSquared;
    }

    private boolean isTracking() {
        return isTracking && replayObjectData == null ||
                replayObjectData != null && replayObjectData.tickSet.get(replayTickIndex);
    }

    private void updateFollowCircleTrackingState() {
        float scale = beatmapSlider.getScreenSpaceGameplayScale();
        boolean isTracking = isTracking();

        if (isTracking && !isInRadius) {
            playSlidingSamples();

            if (Config.isAnimateFollowCircle()) {
                float remainTime = (float) Math.max(0, duration - elapsedSpanTime);
                float initialScale = followCircle.getAlpha() == 0 ? scale * 0.5f : followCircle.getScaleX();

                TransformsKt.clearTransforms(followCircle);
                followCircle.setScale(initialScale);

                TransformsKt.scaleTo(followCircle, scale, Math.min(remainTime, 0.18f), Easing.OutQuad);
                TransformsKt.fadeIn(followCircle, Math.min(remainTime, 0.06f));
            } else {
                followCircle.setAlpha(1);
            }
        } else if (!isTracking && isInRadius) {
            stopSlidingSamples();

            if (Config.isAnimateFollowCircle()) {
                TransformsKt.clearTransforms(followCircle);

                TransformsKt.scaleTo(followCircle, scale * 2, 0.1f);
                TransformsKt.fadeOut(followCircle, 0.1f);
            } else {
                followCircle.setAlpha(0);
            }
        }

        isInRadius = isTracking;
    }

    private void startShake() {
        float intensity = Config.getShakeIntensity();

        if (intensity == 0) {
            return;
        }

        float headMagnitude = getShakeMagnitude(beatmapSlider) * intensity;

        ShakeKt.shake(approachCircle, headMagnitude);
        ShakeKt.shake(headCirclePiece, headMagnitude);

        // The body always shakes by 8 osu!pixels regardless of circle size.
        float bodyMagnitude = 8 *
                beatmapSlider.getScreenSpaceGameplayScale() / beatmapSlider.getGameplayScale() *
                intensity;

        ShakeKt.shake(tailCirclePiece, bodyMagnitude);
        ShakeKt.shake(startArrow, bodyMagnitude);
        ShakeKt.shake(endArrow, bodyMagnitude);
        ShakeKt.shake(sliderBody, bodyMagnitude);
        ShakeKt.shake(tickContainer, bodyMagnitude);
    }

    @Override
    public void update(final float dt) {

        if (scene == null) {
            return;
        }
        elapsedSpanTime = listener.getElapsedTime() - hitTime - completedSpanCount * spanDuration;

        double elapsedTime = completedSpanCount * spanDuration + elapsedSpanTime;

        // If the slider head is not judged yet
        if (!startHit) {
            if (replayObjectData == null) {
                if (!autoPlay) {
                    if (elapsedTime <= getLateHitThreshold()) {
                        var press = checkPresses(listener, beatmapSlider.getHead(), elapsedTime);

                        if (press instanceof PressResult.Hit hit) {
                            onSliderHeadHit((hit.getEvent().getHitTime() - beatmapSlider.startTime) / 1000);
                        } else if (press == PressResult.Shake.INSTANCE) {
                            startShake();
                        }
                    } else {
                        // If it's too late, mark this hit missing.
                        onSliderHeadHit(getLateHitOffset());
                    }
                } else if (elapsedSpanTime >= 0) {
                    onSliderHeadHit(0);
                }
            } else {
                double accuracy = replayObjectData.accuracy / 1000d;

                if (elapsedTime + dt / 2 > accuracy) {
                    onSliderHeadHit(accuracy);
                }
            }
        }

        if (headCirclePiece.isVisible()) {
            if (GameHelper.isKiai()) {
                var kiaiModifier = (float) Math.max(0, 1 - GameHelper.getCurrentBeatTime() / GameHelper.getBeatLength()) * 0.5f;
                var r = Math.min(1, circleColor.getRed() + (1 - circleColor.getRed()) * kiaiModifier);
                var g = Math.min(1, circleColor.getGreen() + (1 - circleColor.getGreen()) * kiaiModifier);
                var b = Math.min(1, circleColor.getBlue() + (1 - circleColor.getBlue()) * kiaiModifier);
                kiai = true;
                headCirclePiece.setCircleColor(r, g, b);
            } else if (kiai) {
                headCirclePiece.setCircleColor(circleColor);
                kiai = false;
            }
        }

        if (elapsedSpanTime < 0) // we at approach time
        {
            if (startHit) {
                // Hide the approach circle if the slider is already hit.
                TransformsKt.clearTransforms(approachCircle);
                approachCircle.setAlpha(0);
            }

            if (Config.isSnakingInSliders()) {
                float percentage = FMath.clamp((float) (timePreempt + elapsedSpanTime) / (timePreempt / 3), 0, 1);

                if (percentage < 1) {
                    if (superPath != null && sliderBody != null) {
                        float length = superPathMaxLength * percentage;
                        applySnakeBodyLength(false, length, false);
                    }

                    var position = getPositionAt(percentage, false, true);

                    tailCirclePiece.setPosition(position.x, position.y);
                    endArrow.setPosition(position.x, position.y);
                } else {
                    if (!preStageFinish && superPath != null && sliderBody != null) {
                        applySnakeBodyLength(false, superPathMaxLength, true);
                        preStageFinish = true;
                    }

                    getPositionAt(1, false, true);

                    tailCirclePiece.setPosition(pathEndPosition.x, pathEndPosition.y);
                    endArrow.setPosition(pathEndPosition.x, pathEndPosition.y);
                }
            }

            animateEndArrow();
            return;
        }

        // If we entered this phase without going through the approach phase (e.g., after a seek), the snake-in
        // animation may not have completed yet. Force the body to its full length here.
        if (!preStageFinish && Config.isSnakingInSliders() && superPath != null && sliderBody != null) {
            applySnakeBodyLength(false, superPathMaxLength, true);
            preStageFinish = true;
        }

        sliderSlideSample.update(dt);
        sliderWhistleSample.update(dt);

        float scale = beatmapSlider.getScreenSpaceGameplayScale();

        // Note that this is not using ball.getParent() != null because the ball's auto-detach animation can fire slightly
        // before onSpanFinish() due to float/double precision differences in end-time computation, causing
        // ball.getParent() != null == false while followCircle is still attached.
        if (!spanStarted) {
            spanStarted = true;

            ball.setFrameTime(1f / ((float) beatmapSlider.getVelocity() * Slider.BASE_SCORING_DISTANCE * scale));
            ball.setScale(scale);
            ball.setFlippedHorizontal(false);
            ball.setAlpha(1);

            followCircle.setAlpha(0);
            if (!Config.isAnimateFollowCircle()) {
                followCircle.setScale(scale);
            }

            // isInRadius may already be true if the slider head was hit during the approach phase,
            // before this block ran. Reset it so updateFollowCircleTrackingState correctly enters
            // the "tracking starts" branch and makes the follow circle visible.
            isInRadius = false;

            scene.plusAssign(ball);
            scene.plusAssign(followCircle);

            GameTransforms.beginAbsoluteSequence(GameTransforms, ball, (float) beatmapSlider.getEndTime() / 1000,
                    sequence -> sequence.fadeOut().after(e -> Execution.updateThread(e::removeSelf)));
        }

        TransformsKt.clearTransforms(approachCircle);

        if (startHit) {
            approachCircle.setAlpha(0);
        } else {
            approachCircle.setAlpha(1 - FMath.clamp((float) elapsedTime / 0.05f, 0, 1));
        }

        final float percentage = FMath.clamp((float) (elapsedSpanTime / spanDuration), 0, 1);
        final float bodyProgress = reverse ? 1 - percentage : percentage;

        if (shouldSnakeOut && Config.isSnakingOutSliders() && completedSpanCount == beatmapSlider.getSpanCount() - 1) {
            float length = bodyProgress * superPathMaxLength;

            // In reverse, the snaking out animation starts from the end node.
            applySnakeBodyLength(!reverse, length, false);
        }

        // Ball position
        var ballPos = getPositionAt(bodyProgress, true, false);
        updateTracking(ballPos);
        listener.onTrackingSliders(isTracking());

        judgeSliderTicks();
        updateSlidingSamplesVolume();

        // Setting position of ball and follow circle
        followCircle.setPosition(ballPos.x, ballPos.y);
        ball.setPosition(ballPos.x, ballPos.y);
        ball.setRotationZ(ballAngle);

        animateEndArrow();

        if (GameHelper.isAutoplay() || GameHelper.isAutopilot()) {
            listener.updateAutoBasedPos(ballPos.x, ballPos.y);
        }

        // If we got 100% time, finishing slider
        if (percentage >= 1) {
            onSpanFinish();
        }
    }

    private void animateEndArrow() {
        if (!Config.isAnimateReverseArrows() ||
                (!Config.isSnakingInSliders() && !Config.isSnakingOutSliders()) ||
                beatmapSlider == null || beatmapSlider.getSpanCount() <= 1) {
            return;
        }

        double t = elapsedSpanTime + (completedSpanCount == 0 ? timePreempt : spanDuration);

        if (t < 0) {
            return;
        }

        double loopTime = t % reverseArrowPulsePeriod;
        float pulse;

        if (loopTime < reverseArrowPulseOutDuration) {
            float progress = (float) (loopTime / reverseArrowPulseOutDuration);
            pulse = 1f + (reverseArrowPulseScale - 1f) * Easing.OutQuad.interpolate(progress);
        } else {
            float progress = (float) ((loopTime - reverseArrowPulseOutDuration) / reverseArrowPulseInDuration);
            pulse = reverseArrowPulseScale - (reverseArrowPulseScale - 1f) * Easing.OutQuad.interpolate(progress);
        }

        endArrow.setScale(beatmapSlider.getScreenSpaceGameplayScale() * pulse);
    }

    @Override
    public boolean isJudged() {
        return Config.isRemoveSliderLock() ? startHit : isOver;
    }

    private float getTrackingDistanceThresholdSquared(boolean isTracking) {
        float radius = (float) beatmapSlider.getScreenSpaceGameplayRadius();
        float distanceThresholdSquared = radius * radius;

        if (isTracking) {
            // Multiply by 4 as the follow circle radius is 2 times larger than the object radius.
            distanceThresholdSquared *= 4;
        }

        return distanceThresholdSquared;
    }

    private void onSliderHeadHit(double hitOffset) {
        // Reference: https://github.com/ppy/osu/blob/bca42e9d24f1b8e433f63db8dbf5d36d8b811b36/osu.Game.Rulesets.Osu/Objects/Drawables/SliderInputManager.cs#L78
        // The reference does not fully represent the cases below as they are mixed with replay handling.
        if (startHit || hitWindow == null) {
            return;
        }

        startHit = true;

        // Override hit offset with replay data when available.
        firstHitAccuracy = replayObjectData != null ? replayObjectData.accuracy : (int) (hitOffset * 1000);
        double mehWindow = hitWindow.getMehWindow() / 1000;

        if (replayObjectData == null || GameHelper.getReplayVersion() >= 6 || mehWindow <= duration) {
            listener.registerAccuracy(HitObjectType.Slider, hitOffset);
            headWasHit = -mehWindow <= hitOffset && hitOffset <= getLateHitThreshold();

            if (headWasHit) {
                if (!listener.isAfterSeek()) {
                    playCurrentNestedObjectHitSound();
                }
                ticksGot++;
                shouldSnakeOut = true;
                listener.onSliderHit(id, 30, position,
                        false, bodyColor, GameObjectListener.SLIDER_START, true);
            } else {
                listener.onSliderHit(id, -1, position,
                        false, bodyColor, GameObjectListener.SLIDER_START, false);
            }
        } else if (hitOffset <= duration) {
            // In replays older than version 6, when the 50 hit window is longer than the duration of the slider,
            // the slider head is considered to *not* exist if it was not hit until the slider is over.
            // It is a very weird behavior, but that's what it actually was...
            listener.registerAccuracy(HitObjectType.Slider, hitOffset);
            headWasHit = true;
            if (!listener.isAfterSeek()) {
                playCurrentNestedObjectHitSound();
            }
            ticksGot++;
            shouldSnakeOut = true;
            listener.onSliderHit(id, 30, position,
                    false, bodyColor, GameObjectListener.SLIDER_START, true);
        }

        updateSlidingSamplesVolume();
        currentNestedObjectIndex++;

        // When the head is hit late:
        // - If the cursor has at all times been within range of the expanded follow area, hit all nested objects that have been passed through.
        // - If the cursor has at some point left the expanded follow area, miss those nested objects instead.

        // Get current ball position.
        float progress = (float) FMath.clamp(elapsedSpanTime / spanDuration, 0, 1);
        var ballPos = getPositionAt(reverse ? 1 - progress : progress, false, false);

        float distanceTrackingThresholdSquared = getTrackingDistanceThresholdSquared(true);

        // Check whether the cursor is within the follow area.
        updateTrackingCursor(ballPos, headWasHit);

        double currentTime = getGameplayPassedTimeMilliseconds();
        boolean allTicksInRange = false;

        var nestedObjects = beatmapSlider.getNestedHitObjects();

        // Replays force their hit results per nested object, so we do not need to check for tracking here.
        if (isTracking() && replayObjectData == null) {
            allTicksInRange = true;

            // In Autoplay, the cursor is always at the ball's exact position, so the distance check below
            // is always satisfied and can be skipped. This also avoids false misses after seeking: when
            // seeking into the middle of a slider, elapsedSpanTime > 0 immediately, so past ticks are
            // evaluated with the ball already ahead of them — their positions would fail the distance
            // check even though Autoplay would always have tracked them.
            if (!autoPlay) {
                // Do not judge the slider end as it will be judged in onSpanFinish.
                for (int i = 1; i < nestedObjects.size() - 1; ++i) {
                    var nestedObject = nestedObjects.get(i);

                    // Stop the process when a nested object that can't be hit before the current time is reached.
                    if (nestedObject.startTime > currentTime) {
                        break;
                    }

                    // When the first nested object that is further outside the follow area is reached,
                    // forcefully miss all other nested objects that would otherwise be valid to be hit.
                    // This covers a case of a slider overlapping itself that requires tracking to a tick on an outer edge.
                    var nestedPosition = nestedObject.getScreenSpaceGameplayStackedPosition();
                    var distanceSquared = Utils.squaredDistance(nestedPosition.x, nestedPosition.y, ballPos.x, ballPos.y);

                    if (distanceSquared > distanceTrackingThresholdSquared) {
                        allTicksInRange = false;
                        break;
                    }
                }
            }
        }

        // Reset span count completion counter to properly account for judged nested objects.
        completedSpanCount = 0;

        // Do not judge the slider end as it will be judged in onSpanFinish.
        for (int i = 1; i < nestedObjects.size() - 1; ++i) {
            var nestedObject = nestedObjects.get(i);

            // Stop the process when a nested object that can't be hit before the current time is reached.
            if (nestedObject.startTime > currentTime) {
                break;
            }

            var nestedPosition = nestedObject.getScreenSpaceGameplayStackedPosition();
            tmpPoint.set(nestedPosition.x, nestedPosition.y);

            boolean isSliderTick = nestedObject instanceof SliderTick;
            boolean isHit = allTicksInRange || (replayObjectData != null && replayObjectData.tickSet.get(replayTickIndex));
            int type = isSliderTick ? GameObjectListener.SLIDER_TICK : GameObjectListener.SLIDER_REPEAT;

            if (isHit) {
                if (!listener.isAfterSeek()) {
                    playCurrentNestedObjectHitSound();
                }
                ticksGot++;
                tickSet.set(replayTickIndex++, true);
                listener.onSliderHit(id, isSliderTick ? 10 : 30, tmpPoint, false, bodyColor, type, true);
            } else {
                tickSet.set(replayTickIndex++, false);
                listener.onSliderHit(id, -1, tmpPoint, false, bodyColor, type, false);
            }

            if (!isSliderTick) {
                // When a repeat is encountered, one span has passed.
                ++completedSpanCount;
            }

            currentNestedObjectIndex++;
        }

        // Recalculate elapsedSpanTime using the now-correct completedSpanCount so that
        // getGameplayPassedTimeMilliseconds() and percentage reflect the actual playback position
        // rather than an inflated value that would trigger premature span finishes or tick judgements.
        elapsedSpanTime = listener.getElapsedTime() - hitTime - completedSpanCount * spanDuration;

        // If all ticks were hit so far, enable tracking the full extent.
        // If any ticks were missed, assume tracking would've broken at some point, and should only activate if the
        // cursor is within the slider ball.
        if (isTracking() && !allTicksInRange && replayObjectData == null) {
            trackingCursorId = -1;
            isTracking = false;
            updateTrackingCursor(ballPos, false);
        }

        updateFollowCircleTrackingState();

        if (beatmapSlider.getSpanCount() - completedSpanCount > 1) {
            if (isSliderHeadLateMissFadePending) {
                // Verktex can't remove one transform: clearing them leaves the head as it is, as removing the fade did.
                TransformsKt.clearTransforms(headCirclePiece);
                isSliderHeadLateMissFadePending = false;
            }

            // Change the head circle to the end circle piece.
            headCirclePiece.hideNumber();
            headCirclePiece.setCircleTextureRegion(sliderEndCircleTexture);
            headCirclePiece.setOverlayTextureRegion(sliderEndCircleOverlayTexture);

            startArrow.setAlpha(1);
        } else if (headCirclePiece.isVisible()) {
            TransformsKt.clearTransforms(headCirclePiece);
            headCirclePiece.setTranslationX(DimensionKt.getPx(0f));

            if (hitOffset >= -mehWindow || headCirclePiece.getAlpha() == 0) {
                headCirclePiece.removeSelf();
            } else {
                // Slider head is hit too early - slowly fade it.
                TransformsKt.fadeOut(headCirclePiece, 0.1f).after(e -> Execution.updateThread(e::removeSelf));
                extendLifetime(headCirclePiece);
            }
        }
    }

    private double getLateHitThreshold() {
        double mehWindow = hitWindow.getMehWindow() / 1000;

        // In replays older than version 7, the slider head's hit window is capped to the slider's duration.
        if (replayObjectData != null && GameHelper.getReplayVersion() <= 7) {
            return Math.min(mehWindow, duration);
        }

        return mehWindow;
    }

    private double getLateHitOffset() {
        // Add 0.013s to maintain pre-version 1.8 behavior where the slider head is judged 13ms after the 50 hit window.
        // This also ensures that hit accuracy truncation in replay does not affect the late hit judgement.
        return (hitWindow.getMehWindow() + 13) / 1000.0;
    }

    private double getGameplayPassedTimeMilliseconds() {
        return beatmapSlider.startTime + (completedSpanCount * spanDuration + elapsedSpanTime) * 1000;
    }

    private void judgeSliderTicks() {
        // Do not judge slider ticks until the slider head is hit.
        if (!startHit || tickContainer.getChildCount() == 0) {
            return;
        }

        float scale = beatmapSlider.getScreenSpaceGameplayScale();

        var nestedObjects = beatmapSlider.getNestedHitObjects();
        var nestedObjectToJudge = nestedObjects.get(currentNestedObjectIndex);
        double currentTime = getGameplayPassedTimeMilliseconds();

        while (nestedObjectToJudge instanceof SliderTick && currentTime >= nestedObjectToJudge.startTime) {
            boolean isTracking = isTracking();

            if (isTracking) {
                if (Config.isAnimateFollowCircle() && followCircle.getScaleX() > 1f) {
                    TransformsKt.clearTransforms(followCircle);

                    followCircle.setScale(scale * 1.1f);
                    TransformsKt.scaleTo(followCircle, scale, 0.2f);
                }

                playCurrentNestedObjectHitSound();
                ticksGot++;
                tickSet.set(replayTickIndex++, true);
            } else {
                tickSet.set(replayTickIndex++, false);
            }

            var tickPosition = nestedObjectToJudge.getScreenSpaceGameplayStackedPosition();
            tmpPoint.set(tickPosition.x, tickPosition.y);

            listener.onSliderHit(id, isTracking ? 10 : -1, tmpPoint, false, bodyColor, GameObjectListener.SLIDER_TICK, isTracking);
            currentNestedObjectIndex++;

            var tickSprite = (SliderTickSprite) tickContainer.getChild(currentTickSpriteIndex);
            tickSprite.onHit(isTracking);

            if (reverse && currentTickSpriteIndex > 0) {
                currentTickSpriteIndex--;
            } else if (!reverse && currentTickSpriteIndex < tickContainer.getChildCount() - 1) {
                currentTickSpriteIndex++;
            }

            nestedObjectToJudge = nestedObjects.get(currentNestedObjectIndex);
        }
    }

    private void reloadHitSounds() {
        var nestedObjects = beatmapSlider.getNestedHitObjects();
        nestedHitSamples.ensureCapacity(nestedObjects.size());

        for (int i = 0, size = nestedObjects.size(); i < size; ++i) {
            var nestedObjectSamples = nestedObjects.get(i).getSamples();
            int nestedObjectSampleCount = nestedObjectSamples.size();

            var nestedHitSample = i < nestedHitSamples.size() ? nestedHitSamples.get(i) : null;

            if (nestedHitSample != null) {
                nestedHitSample.ensureCapacity(nestedObjectSampleCount);
            } else {
                nestedHitSample = new ArrayList<>(Math.max(5, nestedObjectSampleCount));
                nestedHitSamples.add(nestedHitSample);
            }

            for (int j = 0; j < nestedObjectSampleCount; ++j) {
                var gameplaySample = GameplayHitSampleInfo.obtain();
                gameplaySample.init(nestedObjectSamples.get(j));

                if (GameHelper.isSamplesMatchPlaybackRate()) {
                    gameplaySample.setFrequency(GameHelper.getSpeedMultiplier());
                }

                nestedHitSample.add(gameplaySample);
            }
        }

        sliderSlideSample.reset();
        sliderWhistleSample.reset();

        float startTime = (float) beatmapSlider.startTime;

        for (int i = 0, size = beatmapSlider.getAuxiliarySamples().size(); i < size; ++i) {
            if (sliderSlideSample.isInitialized() && sliderWhistleSample.isInitialized()) {
                break;
            }

            var auxiliarySample = beatmapSlider.getAuxiliarySamples().get(i);
            var firstSample = auxiliarySample.get(0).getSecond();

            if (!(firstSample instanceof BankHitSampleInfo bankSample)) {
                continue;
            }

            if (bankSample.name.equals("sliderslide")) {
                sliderSlideSample.init(startTime, auxiliarySample);
            } else if (bankSample.name.equals("sliderwhistle")) {
                sliderWhistleSample.init(startTime, auxiliarySample);
            }
        }

        if (GameHelper.isSamplesMatchPlaybackRate()) {
            sliderSlideSample.setFrequency(GameHelper.getSpeedMultiplier());
            sliderWhistleSample.setFrequency(GameHelper.getSpeedMultiplier());
        }

        sliderSlideSample.setLooping(true);
        sliderWhistleSample.setLooping(true);

        updateSlidingSamplesVolume();
    }

    private void playCurrentNestedObjectHitSound() {
        listener.playHitSamples(nestedHitSamples.get(currentNestedObjectIndex));
    }

    private void applyDim(Component piece) {
        if (piece.getParent() == null || !piece.isVisible()) {
            return;
        }

        // Source: https://github.com/peppy/osu/blob/60271fb0f7e091afb754455f93180094c63fc3fb/osu.Game.Rulesets.Osu/Objects/Drawables/DrawableOsuHitObject.cs#L101
        float colorDim = 195f / 255f;

        piece.setColor(colorDim, colorDim, colorDim);
        GameTransforms.beginAbsoluteSequence(GameTransforms, piece, hitTime - (float) HitWindow.MISS_WINDOW / 1000,
                sequence -> sequence.colorTo(1, 1, 1, 0.1f));
    }

    @Override
    public void playLoopingSamples() {
        if (isInRadius) {
            playSlidingSamples();
        }
    }

    @Override
    public void stopLoopingSamples() {
        sliderSlideSample.stopAll();
        sliderWhistleSample.stopAll();
    }

    private void playSlidingSamples() {
        sliderSlideSample.play();
        sliderWhistleSample.play();
    }

    private void stopSlidingSamples() {
        sliderSlideSample.stop();
        sliderWhistleSample.stop();
    }

    private void updateSlidingSamplesVolume() {
        var muted = GameHelper.getMuted();

        if (muted != null && muted.affectsHitSounds()) {
            float volume = muted.volumeAt(stat.getCombo());

            sliderSlideSample.setVolume(volume);
            sliderWhistleSample.setVolume(volume);
        }
    }

    private Color4 getSynesthesiaComboColor(HitObject hitObject) {
        return getSynesthesiaComboColor(hitObject.startTime);
    }

    private Color4 getSynesthesiaComboColor(double time) {
        return ModSynesthesia.getColorFor(controlPoints.getClosestBeatDivisor(time));
    }

    private void applySnakeBodyLength(boolean updateStartLength, float targetLength, boolean force) {
        if (sliderBody == null) {
            return;
        }

        if (updateStartLength) {
            if (!force && !Float.isNaN(lastSnakeOutStartLength) &&
                Math.abs(targetLength - lastSnakeOutStartLength) < snakeLengthUpdateThreshold) {
                return;
            }

            sliderBody.setStartLength(targetLength);
            lastSnakeOutStartLength = targetLength;
            return;
        }

        float previous = Float.isNaN(lastSnakeInLength) ? lastSnakeOutEndLength :
            (Float.isNaN(lastSnakeOutEndLength) ? lastSnakeInLength : Math.max(lastSnakeInLength, lastSnakeOutEndLength));

        if (!force && !Float.isNaN(previous) && Math.abs(targetLength - previous) < snakeLengthUpdateThreshold) {
            return;
        }

        sliderBody.setEndLength(targetLength);
        lastSnakeInLength = targetLength;
        lastSnakeOutEndLength = targetLength;
    }
}
