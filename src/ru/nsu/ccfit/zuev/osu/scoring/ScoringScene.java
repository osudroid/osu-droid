package ru.nsu.ccfit.zuev.osu.scoring;

import com.reco1l.verktex.data.Padding;
import com.osudroid.ui.Scenes;
import android.util.Log;

import com.edlplan.framework.utils.functionality.SmartIterator;
import com.osudroid.beatmaps.BeatmapCache;
import com.osudroid.data.DatabaseManager;
import com.osudroid.multiplayer.Multiplayer;
import com.osudroid.multiplayer.api.data.WinCondition;
import com.osudroid.ui.v2.modmenu.ModIcon;
import com.osudroid.ui.v2.multi.LobbyScene;
import com.reco1l.osu.ui.entity.StatisticSelector;

import com.osudroid.GameMode;
import com.osudroid.beatmaps.Beatmap;
import com.osudroid.difficulty.BeatmapDifficultyCalculator;
import com.osudroid.difficulty.attributes.DifficultyAttributes;
import com.osudroid.difficulty.attributes.DroidDifficultyAttributes;
import com.osudroid.difficulty.attributes.PerformanceAttributes;
import com.osudroid.difficulty.attributes.StandardDifficultyAttributes;
import com.osudroid.mods.ModAutoplay;
import com.osudroid.mods.ModCustomSpeed;
import com.osudroid.mods.ModDifficultyAdjust;
import com.osudroid.mods.ModFlashlight;
import com.osudroid.mods.ModNightCore;
import com.osudroid.mods.ModOldNightCore;
import com.osudroid.ui.SendingPanel;
import com.osudroid.ui.AreaTouch;
import com.osudroid.ui.ComponentExtensions;
import com.osudroid.ui.Components;
import com.osudroid.ui.TouchSprite;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.TransformsKt;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.shape.Box;
import com.reco1l.verktex.ui.text.Text;
import com.osudroid.utils.Debug;
import org.apache.commons.io.FilenameUtils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import ru.nsu.ccfit.zuev.audio.serviceAudio.SongService;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.DifficultyAlgorithm;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import com.osudroid.data.BeatmapInfo;

import ru.nsu.ccfit.zuev.osu.ToastLogger;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.game.GameScene;
import ru.nsu.ccfit.zuev.osu.menu.SongMenu;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osu.online.OnlineScoring;
import ru.nsu.ccfit.zuev.osuplus.BuildConfig;

public class ScoringScene {
    private final GameScene game;
    private final SongMenu menu;
    private Scene scene;
    private SongService songService;
    private StatisticV2 replayStat;
    private int replayID = -1;
    public BeatmapInfo beatmapInfo;

    // Multiplayer
    public StatisticV2 currentStatistic;

    private StatisticSelector selector;


    public ScoringScene(final GameScene pGame, final SongMenu pMenu) {
        game = pGame;
        menu = pMenu;
    }

    public void load(final StatisticV2 stat, final BeatmapInfo beatmap,
                     final SongService player, final String replayPath, final String mapMD5,
                     final BeatmapInfo beatmapToReplay) {
        scene = new Scene();
        // Drawn under the display's cutouts, as the old engine's scenes were.
        scene.setPadding(Padding.Companion.getZero());
        songService = player;
        currentStatistic = stat;
        if (replayPath != null && beatmap == null) {
            replayStat = stat;
        }
        Texture.Region tex = ResourceManager.getInstance()
                .getTextureIfLoaded("::background");
        if (tex == null) {
            tex = ResourceManager.getInstance().getTexture("menu-background");
        }
        float height = tex.getDisplayHeight();
        height *= Config.getRES_WIDTH() / tex.getDisplayWidth();
        scene.plusAssign(stretchedSprite(tex, 0, (Config.getRES_HEIGHT() - height) / 2, Config.getRES_WIDTH(), height));

        final Box bgTopRect = new Box();
        bgTopRect.setSize(Config.getRES_WIDTH(), Utils.toRes(100));
        ComponentExtensions.setColor(bgTopRect, 0, 0, 0, 0.8f);
        scene.plusAssign(bgTopRect);

        beatmapInfo = beatmapToReplay;
        if (beatmapToReplay == null && beatmap != null) {
            beatmapInfo = beatmap;
        }

        float paddingButtom = Multiplayer.isConnected()
                ? Multiplayer.roomScene.getChat().getButtonHeight()
                : 0f;

        Container scaledContainer = new Container();
        scaledContainer.setSize(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
        scaledContainer.setPosition(0f, 100f);
        scaledContainer.setScaleOrigin(Anchor.TopLeft);
        scaledContainer.setScale((Config.getRES_HEIGHT() - paddingButtom) / Config.getRES_HEIGHT());
        scene.plusAssign(scaledContainer);

        final int x = 0, y = 0;
        final Texture.Region panelr = ResourceManager.getInstance().getTexture(
                "ranking-panel");
        scaledContainer.plusAssign(stretchedSprite(panelr, x, y, Utils.toRes(panelr.getDisplayWidth() * 0.9f),
                Utils.toRes(panelr.getDisplayHeight() * 0.9f)));

        final Texture.Region hit300sr = ResourceManager.getInstance().getTexture("hit300");
        final float hit300sWidth = Utils.toRes(hit300sr.getDisplayWidth()), hit300sHeight = Utils.toRes(hit300sr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit300sr, Utils.toRes(70 - hit300sWidth / 2 + x), Utils.toRes(130 - hit300sHeight / 2 + y), hit300sWidth, hit300sHeight));

        final Texture.Region hit100sr = ResourceManager.getInstance().getTexture("hit100");
        final float hit100sWidth = Utils.toRes(hit100sr.getDisplayWidth()), hit100sHeight = Utils.toRes(hit100sr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit100sr, Utils.toRes(70 - hit100sWidth / 2 + x), Utils.toRes(130 + 92 - hit100sHeight / 2 + y), hit100sWidth, hit100sHeight));

        final Texture.Region hit50sr = ResourceManager.getInstance().getTexture("hit50");
        final float hit50sWidth = Utils.toRes(hit50sr.getDisplayWidth()), hit50sHeight = Utils.toRes(hit50sr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit50sr, Utils.toRes(70 - hit50sWidth / 2 + x), Utils.toRes(130 + 92 * 2 - hit50sHeight / 2 + y), hit50sWidth, hit50sHeight));

        final Texture.Region hit300ksr = ResourceManager.getInstance().getTexture("hit300g");
        final float hit300ksWidth = Utils.toRes(hit300ksr.getDisplayWidth()), hit300ksHeight = Utils.toRes(hit300ksr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit300ksr, Utils.toRes(340 - hit300ksWidth / 2 + x), Utils.toRes(130 - hit300ksHeight / 2 + y), hit300ksWidth, hit300ksHeight));

        final Texture.Region hit100ksr = ResourceManager.getInstance().getTexture("hit100k");
        final float hit100ksWidth = Utils.toRes(hit100ksr.getDisplayWidth()), hit100ksHeight = Utils.toRes(hit100ksr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit100ksr, Utils.toRes(340 - hit100ksWidth / 2 + x), Utils.toRes(130 + 92 - hit100ksHeight / 2 + y), hit100ksWidth, hit100ksHeight));

        final Texture.Region hit0sr = ResourceManager.getInstance().getTexture("hit0");
        final float hit0sWidth = Utils.toRes(hit0sr.getDisplayWidth()), hit0sHeight = Utils.toRes(hit0sr.getDisplayHeight());
        scaledContainer.plusAssign(stretchedSprite(hit0sr, Utils.toRes(340 - hit0sWidth / 2 + x), Utils.toRes(130 + 92 * 2 - hit0sHeight / 2 + y), hit0sWidth, hit0sHeight));

        final Texture.Region rankingTextTexture = ResourceManager.getInstance().getTexture("ranking-title");
        final Sprite rankingText = new Sprite(rankingTextTexture);
        rankingText.setPosition((float) (Config.getRES_WIDTH() * 5) / 6 - rankingTextTexture.getDisplayWidth() / 2, 0);
        scene.plusAssign(rankingText);

        StringBuilder scoreStr = new StringBuilder(String.valueOf(stat.getTotalScoreWithMultiplier()));
        while (scoreStr.length() < 8) {
            scoreStr.insert(0, "0");
        }
        final ScoreNumber scoreNum = new ScoreNumber(Utils.toRes(220 + x),
                Utils.toRes(18 + y), scoreStr.toString(), 1, false);
        scoreNum.attachToScene(scaledContainer);

        final ScoreNumber hit300num = new ScoreNumber(Utils.toRes(138 + x),
                Utils.toRes(110 + y), stat.getHit300() + "x", 1,
                false);
        hit300num.attachToScene(scaledContainer);
        final ScoreNumber hit100num = new ScoreNumber(Utils.toRes(138 + x),
                Utils.toRes(110 + 85 + y), stat.getHit100() + "x",
                1, false);
        hit100num.attachToScene(scaledContainer);
        final ScoreNumber hit50num = new ScoreNumber(Utils.toRes(138 + x),
                Utils.toRes(110 + 85 * 2 + y), stat.getHit50() + "x",
                1, false);
        hit50num.attachToScene(scaledContainer);

        final ScoreNumber hit300knum = new ScoreNumber(Utils.toRes(400 + x),
                Utils.toRes(110 + y), stat.getHit300k() + "x", 1,
                false);
        hit300knum.attachToScene(scaledContainer);
        final ScoreNumber hit100knum = new ScoreNumber(Utils.toRes(400 + x),
                Utils.toRes(110 + 85 + y), stat.getHit100k() + "x",
                1, false);
        hit100knum.attachToScene(scaledContainer);
        final ScoreNumber hit0num = new ScoreNumber(Utils.toRes(400 + x),
                Utils.toRes(110 + 85 * 2 + y), stat.getMisses() + "x",
                1, false);
        hit0num.attachToScene(scaledContainer);

        final Sprite maxComboText = new Sprite(ResourceManager.getInstance().getTexture(
                "ranking-maxcombo"));
        maxComboText.setPosition(Utils.toRes(20 + x), Utils.toRes(332 + y));
        scaledContainer.plusAssign(maxComboText);
        final Sprite accText = new Sprite(ResourceManager.getInstance().getTexture("ranking-accuracy"));
        accText.setPosition(Utils.toRes(260 + x), Utils.toRes(332 + y));
        scaledContainer.plusAssign(accText);
        final ScoreNumber maxCombo = new ScoreNumber(Utils.toRes(20 + x),
                Utils.toRes(332 + y + 38), stat.getScoreMaxCombo() + "x", 1,
                false);
        maxCombo.attachToScene(scaledContainer);
        final String accStr = String
                .format(Locale.ENGLISH, "%2.2f%%", stat.getAccuracy() * 100);
        final ScoreNumber accuracy = new ScoreNumber(Utils.toRes(260 + x),
                Utils.toRes(332 + y + 38), accStr, 1, false);
        accuracy.attachToScene(scaledContainer);

        final Texture.Region markTexture = ResourceManager.getInstance().getTexture("ranking-" + stat.getMark());
        final Sprite mark = new Sprite(markTexture);
        if (beatmap != null) {
            mark.setAlpha(0);
            mark.setScale(2);
            TransformsKt.fadeTo(mark, 1, 2);
            TransformsKt.scaleTo(mark, 1, 2);
        }
        mark.setPosition((float) (Config.getRES_WIDTH() * 5) / 6 - markTexture.getDisplayWidth() / 2, 80);
        scene.plusAssign(mark);

        final Texture.Region backTexture = ResourceManager.getInstance().getTexture("ranking-back");
        final Sprite backBtn = new TouchSprite(backTexture) {


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    ResourceManager.getInstance().getSound("menuback").play();
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    back();
                    return true;
                }
                return false;
            }

        };
        final float backY = Config.getRES_HEIGHT() - backTexture.getDisplayHeight() - 10 - paddingButtom;
        backBtn.setPosition(Config.getRES_WIDTH() - backTexture.getDisplayWidth() - 10, backY);
        scene.plusAssign(backBtn);

        Sprite retryBtn = null;
        final Texture.Region retryTexture = ResourceManager.getInstance().getTexture("ranking-retry");

        if (!Multiplayer.isMultiplayer)
        {
            retryBtn = new TouchSprite(retryTexture) {

                @Override
                public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                             final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                    if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                        ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                        ResourceManager.getInstance().getSound("menuback").play();
                        return true;
                    }
                    if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                        ResourceManager.getInstance().getSound("applause").stop();
                        Scenes.setScene(menu.getScene());
                        game.startGame(null, null, null);
                        scene = null;
                        stopMusic();
                        return true;
                    }
                    return false;
                }

            };
        }

        Sprite replayBtn = null;
        final Texture.Region replayTexture = ResourceManager.getInstance().getTexture("ranking-replay");
        var mods = stat.getMod();

        if (!Multiplayer.isMultiplayer && replayPath != null)
        {
            replayBtn = new TouchSprite(replayTexture) {

                @Override
                public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                             final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                    if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                        ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                        ResourceManager.getInstance().getSound("menuback").play();
                        return true;
                    }
                    if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                        ResourceManager.getInstance().getSound("applause").stop();
                        SongMenu.stopMusicStatic();
                        Scenes.setScene(menu.getScene());
                        game.startGame(beatmapToReplay, replayPath, mods);

                        scene = null;
                        stopMusic();
                        return true;
                    }
                    return false;
                }

            };
        }

        if (stat.isPerfect()) {
            final Sprite perfect = new Sprite(ResourceManager.getInstance().getTexture("ranking-perfect"));
            perfect.setPosition(0, Components.getY(accuracy) + accuracy.getNumberHeight() + 10);
            scaledContainer.plusAssign(perfect);
        }

        if (beatmap != null && retryBtn != null) {
            retryBtn.setPosition(Config.getRES_WIDTH() - backTexture.getDisplayWidth() - 10, backY - retryTexture.getDisplayHeight() - 10);
            scene.plusAssign(retryBtn);
        } else if (replayPath != null && replayBtn != null) {
            replayBtn.setPosition(Config.getRES_WIDTH() - backTexture.getDisplayWidth() - 10, backY - replayTexture.getDisplayHeight() - 10);
            scene.plusAssign(replayBtn);
        }

        var modX = (float) (Config.getRES_WIDTH() * 5) / 6 - markTexture.getDisplayWidth() / 2 - 30;
        var modY = 80 + markTexture.getDisplayHeight() * 2 / 3;
        for (var mod : mods.values()) {
            if (!mod.isUserPlayable()) {
                continue;
            }

            var modIcon = new ModIcon(mod);
            modIcon.setPosition(modX, modY);
            modIcon.setSize(68, 66);
            modX -= 30;
            scene.plusAssign(modIcon);
        }

        String infoStr = beatmapInfo.getArtistText() + " - " + beatmapInfo.getTitleText() + " [" + beatmapInfo.getVersion() + "]";

        String mapperStr = "Beatmap by " + beatmapInfo.getCreator();
        String playerStr = "Played by " + stat.getPlayerName() + " on " +
                new SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault()).format(new Date(stat.getTime()));
        playerStr += String.format("  %s(%s)", BuildConfig.VERSION_NAME, BuildConfig.BUILD_TYPE);
        if (mods.contains(ModCustomSpeed.class) ||
            mods.contains(ModDifficultyAdjust.class) ||
            (mods.contains(ModFlashlight.class) && !mods.ofType(ModFlashlight.class).getUsesDefaultSettings())) {

            var customSpeed = mods.ofType(ModCustomSpeed.class);
            var difficultyAdjust = mods.ofType(ModDifficultyAdjust.class);
            var flashlight = mods.ofType(ModFlashlight.class);

            mapperStr += " [";
            if (customSpeed != null && customSpeed.getTrackRateMultiplier() != 1f) {
                mapperStr += String.format(Locale.ENGLISH, "%.2fx,", customSpeed.getTrackRateMultiplier());
            }

            if (difficultyAdjust != null) {
                if (difficultyAdjust.getAr() != null) {
                    mapperStr += String.format(Locale.ENGLISH, "AR%.1f,", difficultyAdjust.getAr());
                }

                if (difficultyAdjust.getOd() != null) {
                    mapperStr += String.format(Locale.ENGLISH, "OD%.1f,", difficultyAdjust.getOd());
                }

                if (difficultyAdjust.getCs() != null) {
                    mapperStr += String.format(Locale.ENGLISH, "CS%.1f,", difficultyAdjust.getCs());
                }

                if (difficultyAdjust.getHp() != null) {
                    mapperStr += String.format(Locale.ENGLISH, "HP%.1f,", difficultyAdjust.getHp());
                }
            }

            if (flashlight != null && !flashlight.getUsesDefaultSettings()) {
                if (flashlight.getFollowDelay() != ModFlashlight.DEFAULT_FOLLOW_DELAY) {
                    mapperStr += String.format(Locale.ENGLISH, "FLD%.2f,", flashlight.getFollowDelay());
                }

                if (flashlight.getSizeMultiplier() != ModFlashlight.DEFAULT_SIZE_MULTIPLIER) {
                    mapperStr += String.format(Locale.ENGLISH, "%.2fx,", flashlight.getSizeMultiplier());
                }
            }

            if (mapperStr.endsWith(",")){
                mapperStr = mapperStr.substring(0, mapperStr.length() - 1);
            }

            mapperStr += "]";
        }
        Debug.i("playedtime " + stat.getTime());
        final Text beatmapInfoText = ResourceManager.getInstance().getFont("font").createText(infoStr);
        ComponentExtensions.measureNow(beatmapInfoText);
        beatmapInfoText.setPosition(Utils.toRes(4), Utils.toRes(2));
        final Text mapperInfo = ResourceManager.getInstance().getFont("smallFont").createText(mapperStr);
        ComponentExtensions.measureNow(mapperInfo);
        mapperInfo.setPosition(Utils.toRes(4), Utils.toRes(2) + Components.getHeight(beatmapInfoText) + Utils.toRes(2));
        final Text playerInfo = ResourceManager.getInstance().getFont("smallFont").createText(playerStr);
        playerInfo.setPosition(Utils.toRes(4), Components.getY(mapperInfo) + Components.getHeight(mapperInfo) + Utils.toRes(2));

        if (Config.isDisplayScoreStatistics() && !currentStatistic.isTeamStatistic()) {

            StringBuilder ppinfo = new StringBuilder();
            Beatmap beatmapData;

            try {
                beatmapData = BeatmapCache.getBeatmap(
                    beatmapInfo,
                    true,
                    switch (Config.getDifficultyAlgorithm()) {
                        case droid -> GameMode.Droid;
                        case standard -> GameMode.Standard;
                    }
                );
            } catch (Exception e) {
                Log.e("ScoringScene", "Failed to parse beatmap for difficulty calculation", e);
                beatmapData = null;
            }

            if (beatmapData != null) {
                DifficultyAttributes difficultyAttributes = null;
                PerformanceAttributes performanceAttributes = null;

                // Don't try to load online replay
                if (replayPath != null && beatmapToReplay != null && !replayPath.startsWith("https://")) {
                    var replay = new Replay();
                    replay.setObjectCount(beatmapToReplay.getTotalHitObjectCount());
                    replay.setBeatmap(beatmapToReplay.getFullBeatmapsetName(), beatmapToReplay.getFullBeatmapName(), mapMD5);

                    if (replay.load(replayPath, true)) {
                        // If statistics information is not complete, we populate it with information from replay.
                        if (
                            stat.getSliderHeadHits() == -1 ||
                            stat.getSliderTickHits() == -1 ||
                            stat.getSliderRepeatHits() == -1 ||
                            stat.getSliderEndHits() == -1
                        ) {
                            replay.populateStatistics(beatmapData, stat);
                        }

                        var copiedMods = mods;

                        if (mods.contains(ModNightCore.class) && replay.replayVersion <= 3) {
                            copiedMods = mods.deepCopy();
                            copiedMods.removeOfType(ModNightCore.class);
                            copiedMods.put(ModOldNightCore.class);
                        }

                        switch (Config.getDifficultyAlgorithm()) {
                            case droid -> {
                                var playableBeatmap = beatmapData.createDroidPlayableBeatmap(copiedMods.values());

                                difficultyAttributes = BeatmapDifficultyCalculator.calculateDroidDifficultyForReplay(beatmapData, playableBeatmap);

                                performanceAttributes = BeatmapDifficultyCalculator.calculateDroidPerformanceWithReplayStat(
                                    playableBeatmap, (DroidDifficultyAttributes) difficultyAttributes, replay, stat
                                );
                            }

                            case standard -> {
                                var playableBeatmap = beatmapData.createStandardPlayableBeatmap(copiedMods.values());

                                difficultyAttributes = BeatmapDifficultyCalculator.calculateStandardDifficulty(beatmapData, playableBeatmap);

                                performanceAttributes = BeatmapDifficultyCalculator.calculateStandardPerformanceWithReplayStat(
                                    playableBeatmap, (StandardDifficultyAttributes) difficultyAttributes,
                                    replay.objectData, stat
                                );
                            }
                        }
                    }
                }

                if (difficultyAttributes == null) {
                    difficultyAttributes = switch (Config.getDifficultyAlgorithm()) {
                        case droid -> BeatmapDifficultyCalculator.calculateDroidDifficulty(beatmapData, mods.values());
                        case standard -> BeatmapDifficultyCalculator.calculateStandardDifficulty(beatmapData, mods.values());
                    };

                    performanceAttributes = switch (Config.getDifficultyAlgorithm()) {
                        case droid -> BeatmapDifficultyCalculator.calculateDroidPerformance(
                            beatmapData, (DroidDifficultyAttributes) difficultyAttributes, stat
                        );

                        case standard -> BeatmapDifficultyCalculator.calculateStandardPerformance(
                            beatmapData, (StandardDifficultyAttributes) difficultyAttributes, stat
                        );
                    };
                }

                var maxPerformanceAttributes = switch (Config.getDifficultyAlgorithm()) {
                    case droid -> BeatmapDifficultyCalculator.calculateDroidPerformance(
                        (DroidDifficultyAttributes) difficultyAttributes
                    );

                    case standard -> BeatmapDifficultyCalculator.calculateStandardPerformance(
                        (StandardDifficultyAttributes) difficultyAttributes
                    );
                };

                ppinfo.append(String.format(
                    Locale.ENGLISH,
                    "%.2f★ | %.2f/%.2f" + (Config.getDifficultyAlgorithm() == DifficultyAlgorithm.droid ? "dpp" : "pp"),
                    difficultyAttributes.starRating,
                    performanceAttributes.total,
                    maxPerformanceAttributes.total
                ));
            }

            if (stat.getUnstableRate() > 0) {
                if (beatmapData != null) {
                    ppinfo.append("\n");
                }
                ppinfo.append(String.format(Locale.ENGLISH, "Error: %.2fms - %.2fms avg", stat.getNegativeHitError(), stat.getPositiveHitError()));
                ppinfo.append("\n");
                ppinfo.append(String.format(Locale.ENGLISH, "Unstable Rate: %.2f", stat.getUnstableRate()));
            }

            final Text ppInfo = ResourceManager.getInstance().getFont("smallFont").createText(ppinfo.toString());
            ComponentExtensions.measureNow(ppInfo);
            final float ppInfoWidth = Components.getWidth(ppInfo), ppInfoHeight = Components.getHeight(ppInfo);
            ppInfo.setPosition(Utils.toRes(244), Config.getRES_HEIGHT() - ppInfoHeight - Utils.toRes(2) - paddingButtom);
            final Box statisticRectangle = new Box();
            statisticRectangle.setPosition(Utils.toRes(240), Config.getRES_HEIGHT() - ppInfoHeight - Utils.toRes(4) - paddingButtom);
            statisticRectangle.setSize(ppInfoWidth + Utils.toRes(12), ppInfoHeight + Utils.toRes(4));
            ComponentExtensions.setColor(statisticRectangle, 0, 0, 0, 0.5f);
            scene.plusAssign(statisticRectangle);
            scene.plusAssign(ppInfo);
        }
        scene.plusAssign(beatmapInfoText);
        scene.plusAssign(mapperInfo);
        scene.plusAssign(playerInfo);

        // In case the scene was reloaded
        if (Multiplayer.isMultiplayer) {
            updateLeaderboard();
        }

        if (beatmap != null && beatmap.getMD5().equals(mapMD5)) {
            ResourceManager.getInstance().getSound("applause").play();

            // Save score
            if (stat.getTotalScoreWithMultiplier() <= 0 || mods.contains(ModAutoplay.class) ||
                    (Multiplayer.isMultiplayer &&
                        ((Multiplayer.room != null && Multiplayer.room.isTeamVersus()) || game.hasFailed))) {
                return;
            }

            int totalNotes = stat.getHit300() + stat.getHit100() + stat.getHit50() + stat.getMisses();

            // Do not save and submit score if note count does not match, since it indicates a corrupted score
            // (potentially from bugging the gameplay by any unnecessary means).
            if (totalNotes != beatmap.getTotalHitObjectCount()) {
                ToastLogger.showText(com.osudroid.resources.R.string.replay_corrupted, true);
                return;
            }

            stat.setReplayFilename(FilenameUtils.getName(replayPath));
            stat.setBeatmapMD5(beatmap.getMD5());

            try {
                DatabaseManager.getScoreInfoTable().insertScore(stat.toScoreInfo());
            } catch (Exception e) {
                Log.e("GameScene", "Failed to save score to database", e);
            }

            // Upload score
            if (!OnlineManager.getInstance().isStayOnline() ||
                    (Multiplayer.isMultiplayer && !Config.isSubmitScoreOnMultiplayer())) {
                return;
            }

            boolean hasUnrankedMod = SmartIterator.wrap(mods.values().iterator()).applyFilter(m -> !m.isRanked()).hasNext();

            if (hasUnrankedMod || Config.isRemoveSliderLock()) {
                return;
            }

            var sendingPanel = new SendingPanel(OnlineManager.getInstance().getRank(),
                    OnlineManager.getInstance().getScore(), OnlineManager.getInstance().getAccuracy(),
                    OnlineManager.getInstance().getPP());

            scene.plusAssign(sendingPanel);

            OnlineScoring.getInstance().sendRecord(beatmap, stat, sendingPanel, replayPath);
        }
    }

    /**
     * Shows {@link Multiplayer#finalData} on the results screen, replacing the leaderboard shown before, if any.
     * <p>
     * Must be called on the update thread.
     */
    public void updateLeaderboard() {

        if (Multiplayer.finalData != null) {

            if (selector != null) {
                selector.removeSelf();
                selector.clearChildren();
            }

            // The room is gone if the player was disconnected while on the results screen.
            var winCondition = Multiplayer.room != null ? Multiplayer.room.getWinCondition() : WinCondition.ScoreV1;

            selector = new StatisticSelector(Multiplayer.finalData, winCondition);

            if (scene != null) {
                scene.plusAssign(selector);
            }
        }
    }

    public void back() {
        ResourceManager.getInstance().getSound("applause").stop();
        Multiplayer.finalData = null;
        currentStatistic = null;

        if (Multiplayer.isMultiplayer)
        {
            Multiplayer.session.enterRoom();

            // Preventing NPEs when player gets disconnected while playing
            if (!Multiplayer.isConnected()) {
                Scenes.setScene(new LobbyScene());
            } else {
                Multiplayer.roomScene.show();
            }
            return;
        }
        replayMusic();
        Scenes.setScene(GlobalManager.getInstance().getSongMenu().getScene());
        GlobalManager.getInstance().getSongMenu().updateScore();
        setReplayID(-1);
    }

    public Scene getScene() {
        return scene;
    }

    public void stopMusic() {
        if (songService != null) {
            songService.stop();
        }
    }

    public void replayMusic() {
        if (songService != null) {
            songService.stop();
//            songService.preLoadWithLoop(game.filePath);
            songService.preLoad(beatmapInfo.getAudioPath());
            menu.updateMusicEffects();
            songService.play();
        }
    }

    private static Sprite stretchedSprite(Texture.Region texture, float x, float y, float width, float height) {
        var sprite = new Sprite(texture);
        sprite.setPosition(x, y);
        Components.setExactSize(sprite, width, height);
        sprite.setScaleType(ScaleType.Stretch);
        return sprite;
    }

    public StatisticV2 getReplayStat() {
        return replayStat;
    }

    public void setReplayStat(StatisticV2 replayStat) {
        this.replayStat = replayStat;
    }

    public int getReplayID() {
        return replayID;
    }

    public void setReplayID(int id) {
        this.replayID = id;
    }
}
