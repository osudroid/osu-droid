package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.data.Padding;
import com.reco1l.verktex.Verktex;
import com.osudroid.ui.Scenes;
import static com.osudroid.data.BeatmapsKt.BeatmapInfo;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.util.Log;

import com.edlplan.framework.easing.Easing;
import com.edlplan.ui.fragment.SearchBarFragment;
import com.edlplan.ui.fragment.BeatmapPropertiesFragment;
import com.edlplan.ui.fragment.ScoreMenuFragment;
import com.osudroid.beatmaps.BeatmapCache;
import com.osudroid.ui.v1.BeatmapAttributeDisplay;
import com.osudroid.utils.Execution;
import com.reco1l.framework.EasingKt;
import com.osudroid.multiplayer.api.RoomAPI;
import com.osudroid.data.BeatmapInfo;
import com.osudroid.data.BeatmapSetInfo;
import com.osudroid.data.DatabaseManager;
import com.osudroid.multiplayer.Multiplayer;

import com.osudroid.ui.v2.modmenu.ModMenu;
import com.osudroid.GameMode;
import com.osudroid.difficulty.BeatmapDifficultyCalculator;
import com.osudroid.math.Precision;
import com.osudroid.mods.LegacyModConverter;
import com.osudroid.mods.ModDifficultyAdjust;
import com.osudroid.mods.ModNightCore;
import com.osudroid.mods.ModPrecise;
import com.osudroid.mods.ModReplayV6;
import com.osudroid.utils.LRUCache;
import com.osudroid.utils.ModUtils;

import com.osudroid.ui.AreaTouch;
import com.osudroid.ui.ComponentExtensions;
import com.osudroid.ui.Components;
import com.osudroid.ui.SkinTextures;
import com.osudroid.ui.TouchAnimatedSprite;
import com.osudroid.ui.TouchContainer;
import com.osudroid.ui.TouchSprite;
import com.osudroid.utils.Debug;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.data.Background;
import com.reco1l.verktex.data.Color3;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.input.InputEvent;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.shape.Box;
import com.reco1l.verktex.ui.text.Text;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CancellationException;

import org.jetbrains.annotations.Nullable;

import kotlin.Unit;
import kotlinx.coroutines.Job;
import kotlinx.coroutines.JobKt;
import ru.nsu.ccfit.zuev.audio.BassSoundProvider;
import ru.nsu.ccfit.zuev.audio.Status;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.DifficultyAlgorithm;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.LibraryManager;
import ru.nsu.ccfit.zuev.osu.RankedStatus;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.ToastLogger;
import ru.nsu.ccfit.zuev.osu.Utils;
import ru.nsu.ccfit.zuev.osu.game.GameHelper;
import ru.nsu.ccfit.zuev.osu.game.GameScene;
import ru.nsu.ccfit.zuev.osu.helper.StringTable;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager.OnlineManagerException;
import ru.nsu.ccfit.zuev.osu.online.OnlinePanel;
import ru.nsu.ccfit.zuev.osu.online.OnlineScoring;
import ru.nsu.ccfit.zuev.osu.scoring.BeatmapLeaderboardScoringMode;
import ru.nsu.ccfit.zuev.osu.scoring.ScoringScene;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;
import ru.nsu.ccfit.zuev.skins.OsuSkin;
import ru.nsu.ccfit.zuev.skins.SkinLayout;

public class SongMenu implements MenuItemListener,
        IScrollBarListener {
    public Scene scene;
    public Container frontLayer = new Container();
    SortOrder sortOrder = SortOrder.Title;
    public GameScene game;
    private ScoringScene scoreScene;
    private float camY = 0;
    private float velocityY;
    private Activity context;
    private Container backLayer = new Container();
    private ArrayList<BeatmapSetItem> items = new ArrayList<>();
    private BeatmapSetItem selectedItem = null;
    private BeatmapInfo selectedBeatmap;
    private Sprite bg = null;
    private float bgLuminance = 1;
    private String backgroundPath = "";
    private ScoreBoard board;
    private Float touchY = null;
    private String filterText = "";
    private boolean favsOnly = false;
    @Nullable private List<String> limitC;
    private float maxY = 100500;
    private int pointerId = -1;
    private float initalY = -1;
    private float secPassed = 0, tapTime;
    private ScrollBar scrollbar;
    private boolean allowAutomaticPlaybackRestart = true;
    private ValueAnimator musicVolumeAnimator;

    private Job calculationJob,
                musicLoadingJob,
                backgroundLoadingJob,
                mapStatusJob;

    private Text
            beatmapMetadataText,
            beatmapCreatorText;

    private BeatmapStatisticToggleText
            beatmapLengthText,
            beatmapHitObjectsText,
            beatmapDifficultyText;

    private Object currentPressedButton;
    private Sprite scoringSwitcher = null;
    private SearchBarFragment searchBar = null;
    private GroupType groupType = GroupType.MapSet;

    private Timer previousSelectionTimer;
    private final long previousSelectionInterval = 1000;
    private boolean previousSelectionPerformed;
    private final LinkedList<BeatmapSetItem> previousSelectedItems = new LinkedList<>();
    private final LRUCache<String, RankedStatus> mapStatuses = new LRUCache<>(50);

    public SongMenu() {
    }

    public static void stopMusicStatic() {
        var songService = GlobalManager.getInstance().getSongService();

        if (songService != null) {
            songService.stop();
        }
    }

    public void setScoringScene(final ScoringScene ss) {
        scoreScene = ss;
    }

    @Nullable
    public ArrayList<ScoreBoardItem> getBoard() {
        return board.getScoreBoardItems();
    }

    public boolean isBoardOnline() {
        return board.isShowOnlineScores();
    }

    public ArrayList<BeatmapSetItem> getMenuItems() {
        return items;
    }

    public void init(final Activity context, final GameScene pGame) {
        game = pGame;
        this.context = context;
    }

    public void loadFilter(IFilterMenu filterMenu) {
        setFilter(
            filterMenu.getFilter(),
            filterMenu.getOrder(),
            filterMenu.isFavoritesOnly(),
            filterMenu.getFavoriteFolder().isEmpty() ? null : DatabaseManager.getBeatmapCollectionsTable().getBeatmaps(filterMenu.getFavoriteFolder())
        );
    }

    public void reload() {
        frontLayer = new Container();
        backLayer = new Container();
        load();
        GlobalManager.getInstance().getGameScene().setOldScene(scene);
    }

    public synchronized void load() {
        scene = new Scene() {
            @Override
            protected void onUpdate(FrameClock clock) {
                super.onUpdate(clock);
                SongMenu.this.onUpdate(clock.getElapsedFrameTime());
            }

            @Override
            public boolean onInputEvent(InputEvent event) {
                // As the old engine's scene touch listener, what no component under the pointer took scrolls the list.
                return super.onInputEvent(event) || event instanceof PointerEvent pointerEvent && onSceneTouch(pointerEvent);
            }
        };
        // Drawn under the display's cutouts, as the old engine's scenes were.
        scene.setPadding(Padding.Companion.getZero());
        frontLayer.setSize(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
        backLayer.setSize(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
        camY = 0;
        velocityY = 0;
        selectedItem = null;
        items = new ArrayList<>();
        selectedBeatmap = null;
        SongMenuPool.getInstance().init();
        loadFilterFragment();
        updateMusicEffects();

        scene.plusAssign(backLayer);
        scene.plusAssign(frontLayer);

        final Texture.Region tex = ResourceManager.getInstance().getTexture("menu-background");
        setSpriteBackground(createBackgroundSprite(tex));

        final Box bgDimRect = new Box();
        bgDimRect.setSize(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
        ComponentExtensions.setColor(bgDimRect, 0, 0, 0, 0.2f);
        backLayer.plusAssign(bgDimRect);

        board = new ScoreBoard(scene, backLayer, this);

//        float oy = 10;
        for (final BeatmapSetInfo i : LibraryManager.getLibrary()) {
            final BeatmapSetItem item = new BeatmapSetItem(this, i);
            items.add(item);
            item.attachToScene(scene, backLayer);
//            oy += item.getHeight();
        }
        sortOrder = SortOrder.Title;
        sort();

        if (items.size() == 0) {
            final Text text = ResourceManager.getInstance()
                    .getFont("CaptionFont").createText("There are no songs in library, try using the beatmap downloader.");
            text.setAlignment(Anchor.TopCenter);
            ComponentExtensions.measureNow(text);
            text.setPosition(Config.getRES_WIDTH() / 2f - Components.getWidth(text) / 2,
                    Config.getRES_HEIGHT() / 2f - Components.getHeight(text) / 2);
            text.setScale(1.5f);
            ComponentExtensions.setColor(text, 0, 0, 0, 1);
            scene.plusAssign(text);
            return;
        }

        scrollbar = new ScrollBar(scene);

        final Texture.Region songSelectTopTexture = ResourceManager.getInstance().getTexture("songselect-top");
        final Sprite songSelectTop = new Sprite(songSelectTopTexture);
        songSelectTop.setScaleType(ScaleType.Stretch);
        Components.setExactSize(songSelectTop, songSelectTopTexture.getDisplayWidth() * songSelectTopTexture.getDisplayHeight() / 184f, 184);
        songSelectTop.setPosition(-1640, 0);
        songSelectTop.setAlpha(0.6f);
        frontLayer.plusAssign(songSelectTop);

        beatmapMetadataText = ResourceManager.getInstance().getFont("font").createText("title");
        beatmapMetadataText.setPosition(Utils.toRes(70), Utils.toRes(2));
        ComponentExtensions.measureNow(beatmapMetadataText);
        frontLayer.plusAssign(beatmapMetadataText);

        beatmapCreatorText = ResourceManager.getInstance().getFont("middleFont").createText("mapper");
        beatmapCreatorText.setPosition(Utils.toRes(70), Utils.toRes(2) + Components.getHeight(beatmapMetadataText) + Utils.toRes(2));
        ComponentExtensions.measureNow(beatmapCreatorText);
        frontLayer.plusAssign(beatmapCreatorText);

        beatmapLengthText = new BeatmapStatisticToggleText(Utils.toRes(4), Components.getY(beatmapCreatorText) + Components.getHeight(beatmapCreatorText) + Utils.toRes(2),
                "middleFont", "beatmapInfo");
        frontLayer.plusAssign(beatmapLengthText);

        beatmapHitObjectsText = new BeatmapStatisticToggleText(Utils.toRes(4), beatmapLengthText.getBottom() + Utils.toRes(2),
                "middleFont", "beatmapInfo2");
        frontLayer.plusAssign(beatmapHitObjectsText);

        beatmapDifficultyText = new BeatmapStatisticToggleText(Utils.toRes(4), beatmapHitObjectsText.getBottom() + Utils.toRes(2),
                "smallFont", "dimensionInfo");
        frontLayer.plusAssign(beatmapDifficultyText);

        loadButtons();
    }

    /**
     * Scrolls the list with the touches no component took on the right of the screen, as the old engine's scene touch
     * listener.
     */
    private boolean onSceneTouch(PointerEvent evt) {
        var position = scene.toLocalSpaceFromScene(evt.getX(), evt.getY());
        float evtX = position.getX(), evtY = position.getY();

        if (evtX < Config.getRES_WIDTH() / 5f * 2) {
            return false;
        }
        switch (evt.getAction()) {
                case Down:
                    velocityY = 0;
                    touchY = evtY;
                    pointerId = evt.getPointerId();
                    tapTime = secPassed;
                    initalY = touchY;
                    break;
                case Move:
                    if (pointerId != -1 && pointerId != evt.getPointerId()) {
                        break;
                    }
                    if (initalY == -1) {
                        velocityY = 0;
                        touchY = evtY;
                        initalY = touchY;
                        tapTime = secPassed;
                        pointerId = evt.getPointerId();
                    }
                    final float dy = evtY - touchY;

                    camY -= dy;
                    touchY = evtY;
                    if (camY <= -Config.getRES_HEIGHT() / 2f) {
                        camY = -Config.getRES_HEIGHT() / 2f;
                        velocityY = 0;
                    } else if (camY >= maxY) {
                        camY = maxY;
                        velocityY = 0;
                    }

                    // velocityY = -3f * dy;
                    break;
                default: {
                    if (pointerId != -1 && pointerId != evt.getPointerId()) {
                        break;
                    }
                    touchY = null;
                    if (secPassed - tapTime < 0.001f || initalY == -1) {
                        velocityY = 0;
                    } else {
                        velocityY = (initalY - evtY)
                                / (secPassed - tapTime);
                    }
                    pointerId = -1;
                    initalY = -1;

                }
                break;
        }
        return true;
    }

    private void loadButtons() {

        var clickShortSound = ResourceManager.getInstance().getSound("click-short");
        var clickShortConfirmSound = ResourceManager.getInstance().getSound("click-short-confirm");

        SkinLayout layoutBackButton = OsuSkin.get().getLayout("BackButton");
        SkinLayout layoutMods = null;

        if (!Multiplayer.isMultiplayer)
            layoutMods = OsuSkin.get().getLayout("ModsButton");

        SkinLayout layoutOptions = OsuSkin.get().getLayout("OptionsButton");
        SkinLayout layoutRandom = OsuSkin.get().getLayout("RandomButton");

        var backButton = new TouchAnimatedSprite(SkinTextures.skinFrames("menu-back", true), OsuSkin.get().getAnimationFramerate()) {
            boolean moved = false;
            float dx = 0, dy = 0;
            boolean scaleWhenHold = true;

            {
                if (layoutBackButton != null) {
                    scaleWhenHold = layoutBackButton.property.optBoolean("scaleWhenHold", true);
                }

                setScaleOrigin(Anchor.BottomLeft);
            }

            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    if (currentPressedButton == null) {
                        currentPressedButton = this;
                        if (scaleWhenHold) setScale(1.25f);
                        moved = false;
                        dx = pTouchAreaLocalX;
                        dy = pTouchAreaLocalY;
                        BassSoundProvider playSnd = ResourceManager.getInstance().getSound("menuback");
                        if (playSnd != null) {
                            playSnd.play();
                        }
                    }
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    if (currentPressedButton == this) {
                        currentPressedButton = null;

                        if (selectedBeatmap != null && !moved) {
                            setScale(1f);
                            back();
                        }
                    }
                    return true;
                }
                if (AreaTouch.isActionMove(pSceneTouchEvent)
                        && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50 && currentPressedButton == this) {
                    currentPressedButton = null;
                    setScale(1f);
                    moved = true;
                }
                return false;
            }
        };

        Sprite modSelection = null;

        if (!Multiplayer.isMultiplayer)
            modSelection = new TouchSprite() {
                boolean moved = false;
                private float dx = 0, dy = 0;

                {
                    setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-mods"));
                }

                @Override
                public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                             final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                    if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                        if (currentPressedButton == null) {
                            currentPressedButton = this;
                            setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-mods-over"));
                            moved = false;
                            dx = pTouchAreaLocalX;
                            dy = pTouchAreaLocalY;
                        }
                        return true;
                    }
                    if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                        if (currentPressedButton == this) {
                            currentPressedButton = null;

                            if (!moved) {
                                setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-mods"));
                                velocityY = 0;
                                if (clickShortConfirmSound != null) {
                                    clickShortConfirmSound.play();
                                }
                                ModMenu.INSTANCE.show();
                            }
                        }
                        return true;
                    }
                    if (AreaTouch.isActionMove(pSceneTouchEvent)
                        && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50 && currentPressedButton == this) {
                        if (!moved && clickShortSound != null) {
                            clickShortSound.play();
                        }

                        currentPressedButton = null;
                        moved = true;
                        setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-mods"));
                    }
                    return false;
                }
            };

        var optionSelection = new TouchSprite() {
            boolean moved = false;
            private float dx = 0, dy = 0;

            {
                setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-options"));
            }

            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    if (currentPressedButton == null) {
                        currentPressedButton = this;
                        setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-options-over"));
                        moved = false;
                        dx = pTouchAreaLocalX;
                        dy = pTouchAreaLocalY;
                    }
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    if (currentPressedButton == this) {
                        currentPressedButton = null;

                        if (!moved) {
                            setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-options"));
                            velocityY = 0;
                            if (clickShortConfirmSound != null) {
                                clickShortConfirmSound.play();
                            }

                            searchBar.loadConfig(context);
                            searchBar.showMenu(SongMenu.this);
                        }
                    }
                    return true;
                }
                if (AreaTouch.isActionMove(pSceneTouchEvent)
                        && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50 && currentPressedButton == this) {
                    if (!moved && clickShortSound != null) {
                        clickShortSound.play();
                    }

                    currentPressedButton = null;
                    moved = true;
                    setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-options"));
                }
                return false;
            }
        };

        var randomMap = new TouchSprite() {
            boolean moved = false;
            private float dx = 0, dy = 0;

            {
                setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-random"));
            }

            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    if (currentPressedButton == null) {
                        currentPressedButton = this;

                        setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-random-over"));
                        moved = false;
                        dx = pTouchAreaLocalX;
                        dy = pTouchAreaLocalY;

                        if (previousSelectionTimer != null) {
                            previousSelectionTimer.cancel();
                        }

                        previousSelectionTimer = new Timer();
                        previousSelectionTimer.scheduleAtFixedRate(new TimerTask() {
                            @Override
                            public void run() {
                                BeatmapSetItem previousItem = previousSelectedItems.pollLast();
                                while (previousItem != null && previousItem.isDeleted()) {
                                    previousItem = previousSelectedItems.pollLast();
                                }

                                if (previousItem == null) {
                                    cancel();
                                    return;
                                }

                                previousSelectionPerformed = true;

                                if (clickShortConfirmSound != null) {
                                    clickShortConfirmSound.play();
                                }

                                previousItem.select();
                            }

                            @Override
                            public boolean cancel() {
                                previousSelectionTimer = null;
                                return super.cancel();
                            }
                        }, previousSelectionInterval, previousSelectionInterval);

                        previousSelectionPerformed = false;
                    }
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    if (currentPressedButton == this) {
                        currentPressedButton = null;

                        setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-random"));

                        if (previousSelectionTimer != null) {
                            previousSelectionTimer.cancel();
                        }

                        if (!moved && !previousSelectionPerformed) {
                            velocityY = 0;
                            if (items.size() <= 1) {
                                return true;
                            }
                            int rnd = new Random().nextInt(items.size());
                            int index = 0;
                            while (rnd > 0) {
                                rnd--;
                                int oldIndex = index;
                                do {
                                    index = (index + 1) % items.size();
                                    if (index == oldIndex)
                                        return true;
                                } while (!items.get(index).isVisible());
                            }
                            if (!items.get(index).isVisible()) {
                                return true;
                            }
                            if (selectedItem == items.get(index)) {
                                return true;
                            }
                            if (clickShortConfirmSound != null) {
                                clickShortConfirmSound.play();
                            }
                            items.get(index).select();
                        }

                        previousSelectionPerformed = false;
                    }

                    return true;
                }
                if (AreaTouch.isActionMove(pSceneTouchEvent)
                        && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50 && currentPressedButton == this) {
                    if (!moved && clickShortSound != null) {
                        clickShortSound.play();
                    }

                    currentPressedButton = null;
                    moved = true;
                    setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("selection-random"));

                    if (previousSelectionTimer != null) {
                        previousSelectionTimer.cancel();
                    }
                }
                return false;
            }
        };

        float paddingBottom = Multiplayer.isConnected() ? Multiplayer.roomScene.getChat().getButtonHeight() : 0f;

        if (modSelection != null) {
            // The old engine's components scaled from their top left corner.
            modSelection.setScaleOrigin(Anchor.TopLeft);
            modSelection.setScale(1.5f);
        }

        optionSelection.setScaleOrigin(Anchor.TopLeft);
        optionSelection.setScale(1.5f);
        randomMap.setScaleOrigin(Anchor.TopLeft);
        randomMap.setScale(1.5f);

        var isNewLayout = OsuSkin.get().isUseNewLayout();

        if (isNewLayout && layoutBackButton != null) {
            layoutBackButton.apply(backButton, null, paddingBottom);
        } else {
            backButton.setPosition(0, Config.getRES_HEIGHT() - Components.getHeightScaled(backButton) - paddingBottom);
        }

        if (modSelection != null) {
            if (isNewLayout && layoutMods != null) {
                layoutMods.apply(modSelection, backButton, paddingBottom);
            } else {
                modSelection.setPosition(Components.getX(backButton) + Components.getWidthScaled(backButton), Config.getRES_HEIGHT() - Components.getHeightScaled(modSelection) - paddingBottom);
            }
        }

        if (isNewLayout && layoutOptions != null) {
            layoutOptions.apply(optionSelection, modSelection != null ? modSelection : backButton, paddingBottom);
        } else {
            Sprite prevButton = modSelection != null ? modSelection : backButton;
            optionSelection.setPosition(Components.getX(prevButton) + Components.getWidthScaled(prevButton), Config.getRES_HEIGHT() - Components.getHeightScaled(optionSelection) - paddingBottom);
        }

        if (isNewLayout && layoutRandom != null) {
            layoutRandom.apply(randomMap, optionSelection, paddingBottom);
        } else {
            randomMap.setPosition(Components.getX(optionSelection) + Components.getWidthScaled(optionSelection), Config.getRES_HEIGHT() - Components.getHeightScaled(randomMap) - paddingBottom);
        }

        frontLayer.plusAssign(backButton);

        if (modSelection != null)
        {
            frontLayer.plusAssign(modSelection);
        }
        frontLayer.plusAssign(optionSelection);
        frontLayer.plusAssign(randomMap);

        if (OnlineScoring.getInstance().createSecondPanel() != null) {
            OnlinePanel panel = OnlineScoring.getInstance().getSecondPanel();
            panel.removeSelf();
            panel.setPosition(Components.getX(randomMap) + Components.getWidthScaled(randomMap) + 20, Config.getRES_HEIGHT() - 110 - paddingBottom);
            OnlineScoring.getInstance().loadProfileAssets(false);
            frontLayer.plusAssign(panel);

            scoringSwitcher = new TouchSprite() {
                @Override
                public boolean onAreaTouched(PointerEvent pSceneTouchEvent, float pTouchAreaLocalX, float pTouchAreaLocalY) {
                    if (!AreaTouch.isActionDown(pSceneTouchEvent)) return false;
                    toggleScoringSwitcher();
                    return true;
                }
            };
            scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("ranking_disabled"));
            scoringSwitcher.setPosition(10, 10);
            panel.rect.setTouchEnabled(!Multiplayer.isMultiplayer);
            frontLayer.plusAssign(scoringSwitcher);
        }
    }

    public void loadFilterFragment() {
        searchBar = new SearchBarFragment();
        searchBar.loadConfig(context);
    }

    public void toggleScoringSwitcher() {
        if (board.isShowOnlineScores()) {
            switch (Config.getBeatmapLeaderboardScoringMode()) {
                case SCORE -> Config.setBeatmapLeaderboardScoringMode(BeatmapLeaderboardScoringMode.PP);
                case PP -> board.setShowOnlineScores(false);
            }

            board.init(selectedBeatmap);
        } else if (OnlineManager.getInstance().isStayOnline()) {
            board.setShowOnlineScores(true);
            Config.setBeatmapLeaderboardScoringMode(BeatmapLeaderboardScoringMode.SCORE);
            board.init(selectedBeatmap);
        }

        updateScoringSwitcherStatus(true);
    }

    public Scene getScene() {
        return scene;
    }
    public SearchBarFragment getSearchBar() { return searchBar; }

    public void show() {
        Scenes.setScene(scene);
    }

    public void setFilter(final String filter, final SortOrder order,
                          final boolean favsOnly, @Nullable List<String> limit) {
        String beatmapFilename = "";
        if (selectedBeatmap != null) {
            beatmapFilename = selectedBeatmap.getFilename();
        }
        if (!order.equals(sortOrder)) {
            sortOrder = order;
            tryReloadMenuItems(sortOrder);
            sort();
            reSelectItem(beatmapFilename);
        }
        if (filter == null || filterText.equals(filter)) {
            if (favsOnly == this.favsOnly && limitC == limit) {
                return;
            }
        }
        limitC = limit;
        filterText = filter;
        camY = 0;
        velocityY = 0;
        final String lowerFilter = filter.toLowerCase();
        for (final BeatmapSetItem item : items) {
            item.applyFilter(lowerFilter, favsOnly, limit);
        }
        if (favsOnly != this.favsOnly) {
            this.favsOnly = favsOnly;
        } else {
            reSelectItem(beatmapFilename);
        }
        if (selectedItem != null && !selectedItem.isVisible()) {
            selectedItem = null;
        }
    }

    public void sort() {
        if (!sortOrder.equals(searchBar.getOrder())) {
            sortOrder = searchBar.getOrder();
        }
        Collections.sort(items, (i1, i2) -> {
            String s1;
            String s2;
            switch (sortOrder) {
                case Artist:
                    s1 = i1.getFirstBeatmap().getArtist();
                    s2 = i2.getFirstBeatmap().getArtist();
                    break;
                case Creator:
                    s1 = i1.getFirstBeatmap().getCreator();
                    s2 = i2.getFirstBeatmap().getCreator();
                    break;
                case Date:
                    final Long int1 = i1.getFirstBeatmap().getDateImported();
                    final Long int2 = i2.getFirstBeatmap().getDateImported();
                    return int2.compareTo(int1);
                case Bpm:
                    final float bpm1 = i1.getFirstBeatmap().getBpmMax();
                    final float bpm2 = i2.getFirstBeatmap().getBpmMax();
                    return Float.compare(bpm2, bpm1);
                case DroidStars:
                    final float droid1 = i1.getFirstBeatmap().getStarRating(DifficultyAlgorithm.droid);
                    final float droid2 = i2.getFirstBeatmap().getStarRating(DifficultyAlgorithm.droid);
                    return Float.compare(droid2, droid1);
                case StandardStars:
                    final float standard1 = i1.getFirstBeatmap().getStarRating(DifficultyAlgorithm.standard);
                    final float standard2 = i2.getFirstBeatmap().getStarRating(DifficultyAlgorithm.standard);
                    return Float.compare(standard2, standard1);
                case Length:
                    final Long length1 = i1.getFirstBeatmap().getLength();
                    final Long length2 = i2.getFirstBeatmap().getLength();
                    return length2.compareTo(length1);
                default:
                    s1 = i1.getFirstBeatmap().getTitle();
                    s2 = i2.getFirstBeatmap().getTitle();
            }

            return s1.compareToIgnoreCase(s2);
        });
    }

    public void onUpdate(final float pSecondsElapsed) {
        secPassed += pSecondsElapsed;
        increaseBackgroundLuminance(pSecondsElapsed);

        if (Config.isPlayMusicPreview()) {
            var songService = GlobalManager.getInstance().getSongService();
            if (allowAutomaticPlaybackRestart && songService != null) {
                int length = songService.getLength();

                // We want to restart playback.
                // Checking for 0 length here sounds counterintuitive, but BASS returns -1 for streams with finished
                // playback, even without automatic freeing flag. Weird...
                if (selectedBeatmap != null && length == 0) {
                    allowAutomaticPlaybackRestart = false;
                    playMusic(selectedBeatmap.getAudioPath(), selectedBeatmap.getPreviewTime());
                }
            }
        }

        float oy = -camY;
        for (final BeatmapSetItem item : items) {
            final float cy = oy + Config.getRES_HEIGHT() / 2f + item.getHeight()
                    / 2;
            float ox = Config.getRES_WIDTH() / 1.85f + 200 * (float) Math.abs(Math.cos(cy * Math.PI
                    / (Config.getRES_HEIGHT() * 2)));
            ox = Utils.toRes(ox);
            item.setPos(ox, oy);
            oy += item.getHeight();
        }
        oy += camY;
        camY += velocityY * pSecondsElapsed;
        maxY = oy - Config.getRES_HEIGHT() / 2f;
        if (camY <= -Config.getRES_HEIGHT() / 2f && velocityY < 0
                || camY >= maxY && velocityY > 0) {
            camY -= velocityY * pSecondsElapsed;
            velocityY = 0;
        }
        if (Math.abs(velocityY) > Utils.toRes(1000) * pSecondsElapsed) {
            velocityY -= Utils.toRes(1000) * pSecondsElapsed
                    * Math.signum(velocityY);
        } else {
            velocityY = 0;
        }

        expandSelectedItem(pSecondsElapsed);

        updateScrollbar(camY + Config.getRES_HEIGHT() / 2f, oy);
    }

    public void increaseBackgroundLuminance(final float pSecondsElapsed) {
        if (bg != null && bgLuminance < 1) {
            bgLuminance = Math.min(1, bgLuminance + pSecondsElapsed);
            ComponentExtensions.setColor(bg, bgLuminance, bgLuminance, bgLuminance, 1);
        }
    }

    public void expandSelectedItem(float pSecondsElapsed) {
        if (selectedItem != null) {
            if (selectedItem.percentAppeared < 1) {
                selectedItem.percentAppeared += 2 * pSecondsElapsed;
            } else {
                selectedItem.percentAppeared = 1;
            }
            selectedItem.update(pSecondsElapsed);
        }
    }

    public void updateScrollbar(final float vy, final float maxy) {
        scrollbar.setPosition(vy, maxy);
        scrollbar.setVisible(Math.abs(velocityY) > Utils.toRes(500));
    }

    public void reset() {
    }

    public void select(final BeatmapSetItem item) {
        if (selectedItem != null) {
            selectedItem.deselect();

            if (!previousSelectionPerformed) {
                while (previousSelectedItems.size() >= 10) {
                    previousSelectedItems.pollFirst();
                }
                previousSelectedItems.addLast(selectedItem);
            }
        }

        selectedItem = item;
        velocityY = 0;
        selectedBeatmap = null;
        float height = 0;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) == selectedItem) {
                break;
            }
            height += items.get(i).getInitialHeight();
        }
        camY = height - Config.getRES_HEIGHT() / 2f;
        camY += item.getTotalHeight() / 2;
    }

    @SuppressLint("SimpleDateFormat")
    public synchronized void changeDimensionInfo(BeatmapInfo beatmapInfo) {
        // The texts do not exist until the menu has been loaded with a non-empty beatmap library.
        // This can be called before that, as the mod menu is also accessible from multiplayer.
        if (beatmapInfo == null || beatmapDifficultyText == null) {
            return;
        }

        var mods = ModMenu.INSTANCE.getEnabledMods();
        boolean isPreciseMod = mods.contains(ModPrecise.class);
        float totalSpeedMultiplier = ModUtils.calculateRate(mods.values(), Double.POSITIVE_INFINITY);

        var difficulty = beatmapInfo.getBeatmapDifficulty().clone();
        ModUtils.applyModsToBeatmapDifficulty(difficulty, GameMode.Droid, mods.values(), true);

        // Round to 2 decimal places.
        difficulty.gameplayCS = GameHelper.Round(difficulty.gameplayCS, 2);
        difficulty.setAR(GameHelper.Round(difficulty.getAR(), 2));
        difficulty.od = GameHelper.Round(difficulty.od, 2);
        difficulty.hp = GameHelper.Round(difficulty.hp, 2);

        // Update texts
        float originalCS = beatmapInfo.getCircleSize();
        float originalAR = beatmapInfo.getApproachRate();
        float originalOD = beatmapInfo.getOverallDifficulty();
        float originalHP = beatmapInfo.getHpDrainRate();

        beatmapDifficultyText.setTextColor(1, 1, 1);
        beatmapLengthText.setTextColor(1, 1, 1);

        if (mods.contains(ModDifficultyAdjust.class)) {
            if (isPreciseMod) {
                beatmapDifficultyText.setTextColor(1, 120 / 255f, 0);
            } else {
                beatmapDifficultyText.setTextColor(1, 180 / 255f, 0);
            }
        } else if (
            (!Precision.almostEquals(originalCS, difficulty.gameplayCS) && originalCS < difficulty.gameplayCS) ||
            (!Precision.almostEquals(originalAR, difficulty.getAR()) && originalAR < difficulty.getAR()) ||
            (!Precision.almostEquals(originalOD, difficulty.od) && originalOD < difficulty.od) ||
            (!Precision.almostEquals(originalOD, difficulty.hp) && originalHP < difficulty.hp)
        ) {
            if (isPreciseMod) {
                beatmapDifficultyText.setTextColor(214 / 255f, 45 / 255f, 45 / 255f);
            } else {
                beatmapDifficultyText.setTextColor(205 / 255f, 85 / 255f, 85 / 255f);
            }
        } else if (
            (!Precision.almostEquals(originalCS, difficulty.gameplayCS) && originalCS > difficulty.gameplayCS) ||
            (!Precision.almostEquals(originalAR, difficulty.getAR()) && originalAR > difficulty.getAR()) ||
            (!Precision.almostEquals(originalOD, difficulty.od) && originalOD > difficulty.od) ||
            (!Precision.almostEquals(originalOD, difficulty.hp) && originalHP > difficulty.hp)
        ) {
            if (isPreciseMod) {
                beatmapDifficultyText.setTextColor(158 / 255f, 108 / 255f, 65 / 255f);
            } else {
                beatmapDifficultyText.setTextColor(46 / 255f, 139 / 255f, 87 / 255f);
            }
        } else if (isPreciseMod) {
            beatmapDifficultyText.setTextColor(205 / 255f, 85 / 255f, 85 / 255f);
        }

        if (totalSpeedMultiplier > 1) {
            beatmapLengthText.setTextColor(205 / 255f, 85 / 255f, 85 / 255f);
        } else if (totalSpeedMultiplier < 1) {
            beatmapLengthText.setTextColor(46 / 255f, 139 / 255f, 87 / 255f);
        }

        int minBpm = Math.round(beatmapInfo.getBpmMin() * totalSpeedMultiplier);
        int maxBpm = Math.round(beatmapInfo.getBpmMax() * totalSpeedMultiplier);
        int commonBpm = Math.round(beatmapInfo.getMostCommonBPM() * totalSpeedMultiplier);
        long length = (long) (beatmapInfo.getLength() / totalSpeedMultiplier);

        @SuppressLint("SimpleDateFormat")
        SimpleDateFormat sdf = new SimpleDateFormat(length > 3600 * 1000 ? "HH:mm:ss" : "mm:ss");
        sdf.setTimeZone(TimeZone.getTimeZone("GMT+0"));
        String binfoStr = String.format(StringTable.get(com.osudroid.resources.R.string.binfoStr1), sdf.format(length),
                (minBpm == maxBpm ? commonBpm : minBpm + "-" + maxBpm + " (" + commonBpm + ")"),
                beatmapInfo.getMaxCombo());

        beatmapLengthText.setText(binfoStr);

        String str = beatmapDifficultyText.getText().toString();
        String[] strs = str.split("Stars: ");

        beatmapDifficultyText.setText(
            "AR: " + difficulty.getAR() + " " +
            "OD: " + difficulty.od + " " +
            "CS: " + difficulty.gameplayCS + " " +
            "HP: " + difficulty.hp + " " +
            "Stars: " + (strs.length == 2 ? strs[1] : GameHelper.Round(beatmapInfo.getStarRating(), 2))
        );
    }

    public void reloadCurrentSelection() {
        updateInfo(selectedBeatmap);

        if (selectedItem != null) {
            selectedItem.reloadBeatmaps();
        }
    }

    public synchronized void updateInfo(BeatmapInfo beatmapInfo) {
        if (beatmapInfo == null) {
            return;
        }

        String tinfoStr = beatmapInfo.getArtistText() + " - " + beatmapInfo.getTitleText() + " [" + beatmapInfo.getVersion() + "]";
        String mapperStr = "Beatmap by " + beatmapInfo.getCreator();
        String binfoStr2 = StringTable.format(com.osudroid.resources.R.string.binfoStr2,
                beatmapInfo.getHitCircleCount(),
                beatmapInfo.getSliderCount(),
                beatmapInfo.getSpinnerCount(),
                beatmapInfo.getSetId()
        );
        beatmapMetadataText.setText(tinfoStr);
        beatmapCreatorText.setText(mapperStr);
        beatmapHitObjectsText.setText(binfoStr2);
        changeDimensionInfo(beatmapInfo);
        setStarsDisplay(beatmapInfo.getStarRating());
        cancelCalculationJobs();

        calculationJob = Execution.async(scope -> {
            try {
                var mode = switch (Config.getDifficultyAlgorithm()) {
                    case droid -> GameMode.Droid;
                    case standard -> GameMode.Standard;
                };

                var beatmap = BeatmapCache.getBeatmap(beatmapInfo, true, mode, scope);

                // Do not update if the beatmap has been changed.
                if (selectedBeatmap != null && !beatmap.getMd5().equals(selectedBeatmap.getMD5())) {
                    return;
                }

                var newInfo = BeatmapInfo(beatmap, beatmapInfo.getDateImported(), true, scope);
                beatmapInfo.apply(newInfo);
                DatabaseManager.getBeatmapInfoTable().update(newInfo);

                changeDimensionInfo(beatmapInfo);

                // Copy the mods to avoid concurrent modification
                var mods = ModMenu.INSTANCE.getEnabledMods().deepCopy().values();

                var attributes = switch (Config.getDifficultyAlgorithm()) {
                    case droid -> BeatmapDifficultyCalculator.calculateDroidDifficulty(beatmap, mods, scope);
                    case standard -> BeatmapDifficultyCalculator.calculateStandardDifficulty(beatmap, mods, scope);
                };

                setStarsDisplay((float) attributes.starRating);
            } catch (IOException | IllegalArgumentException e) {
                Log.e("SongMenu", "Unable to calculate star rating", e);
                setStarsDisplay(0);
            }
        });
    }

    @Override
    public void selectBeatmap(final BeatmapInfo beatmapInfo, boolean reloadBG) {

        // Playing corresponding audio for the selected track.
        var selectedAudio = selectedBeatmap != null ? selectedBeatmap : GlobalManager.getInstance().getSelectedBeatmap();

        if (selectedAudio == null || !Objects.equals(selectedAudio.getAudioPath(), beatmapInfo.getAudioPath())) {
            playMusic(beatmapInfo.getAudioPath(), beatmapInfo.getPreviewTime());
        }

        if (selectedBeatmap != null && selectedBeatmap.getFilename().equals(beatmapInfo.getFilename())) {
            // Do not initiate gameplay if the player is still holding one of the menu buttons.
            if (currentPressedButton != null) {
                return;
            }

            ResourceManager.getInstance().getSound("menuhit").play();
            cancelCalculationJobs();
            cancelMapStatusLoadingJob();

            if (Multiplayer.isMultiplayer)
            {
                setMultiplayerRoomBeatmap(selectedBeatmap);
                back(false);
                return;
            }
            stopMusic();

            Execution.mainThread(() -> {
                ModMenu.INSTANCE.back();
                if (searchBar != null) {
                    searchBar.dismiss();
                }
            });

            game.startGame(beatmapInfo, null, ModMenu.INSTANCE.getEnabledMods());
            return;
        }
        selectedBeatmap = beatmapInfo;
        GlobalManager.getInstance().setSelectedBeatmap(beatmapInfo);
        cancelCalculationJobs();
        cancelMapStatusLoadingJob();
        updateInfo(beatmapInfo);
        updateScoringSwitcherStatus(false);
        board.init(beatmapInfo);

        if (!reloadBG && (beatmapInfo.getBackgroundFilename() == null || backgroundPath.equals(beatmapInfo.getBackgroundPath()))) {
            return;
        }
        backgroundPath = beatmapInfo.getBackgroundPath();
        bg = null;
        scene.setBackground(new Background.Color(new Color3(0, 0, 0).alpha(1f)));

        if (backgroundLoadingJob != null) {
            backgroundLoadingJob.cancel(new CancellationException("Background loading has been cancelled."));
        }

        backgroundLoadingJob = Execution.async(scope -> {
            JobKt.ensureActive(scope.getCoroutineContext());

            Texture.Region tex = Config.isSafeBeatmapBg() || beatmapInfo.getBackgroundFilename() == null?
                    ResourceManager.getInstance().getTexture("menu-background") :
                    ResourceManager.getInstance().loadBackground(backgroundPath);

            Sprite newBg = null;

            if (tex != null) {
                newBg = createBackgroundSprite(tex);
                ComponentExtensions.setColor(newBg, 0, 0, 0, 1);
                bgLuminance = 0;
            }

            JobKt.ensureActive(scope.getCoroutineContext());

            if (newBg == null) {
                final Texture.Region tex1 = ResourceManager
                        .getInstance().getTexture("menu-background");
                newBg = createBackgroundSprite(tex1);
                bgLuminance = 1;
                backgroundPath = "";
            }

            bg = newBg;

            JobKt.ensureActive(scope.getCoroutineContext());

            Execution.updateThread(() -> {
                if (selectedBeatmap != null && !selectedBeatmap.getFilename().equals(beatmapInfo.getFilename())) {
                    return;
                }

                setSpriteBackground(bg);
            });
        });
    }

    public void stopScroll(final float y) {
        velocityY = 0;
        touchY = y;
        initalY = -1;
    }

    public void updateScore() {
        board.init(selectedBeatmap);
        if (selectedItem != null) {
            selectedItem.updateMarks();
        }
    }

    public void openScore(final int id, boolean showOnline, final String playerName) {
        var difficulty = selectedBeatmap.getBeatmapDifficulty();

        if (showOnline) {
            Scenes.setScene(new LoadingScreen().getScene());
            ToastLogger.showText(com.osudroid.resources.R.string.online_loadrecord, false);

            cancelCalculationJobs();
            cancelMapStatusLoadingJob();

            Execution.async(() -> {
                try {
                    String scorePack = OnlineManager.getInstance().getScorePack(id);
                    String[] params = scorePack.split("\\s+");

                    if (params.length < 11) {
                        return;
                    }

                    boolean hasReplay = params[10].equals("1");
                    StatisticV2 stat = new StatisticV2(params, difficulty);

                    stat.setPlayerName(playerName);
                    scoreScene.load(stat, null, null, hasReplay ? OnlineManager.getReplayURL(id) : null, null, selectedBeatmap);
                    Scenes.setScene(scoreScene.getScene());
                } catch (Exception e) {
                    Debug.e("Cannot load play info: " + e.getMessage(), e);
                    Scenes.setScene(scene);
                }
            });
            return;
        }

        var score = DatabaseManager.getScoreInfoTable().getScore(id);

        if (score == null) {
            ToastLogger.showText("Could not open score", true);
            return;
        }

        StatisticV2 stat;

        try {
            stat = score.toStatisticV2(difficulty);
        } catch (IllegalArgumentException e1) {
            // When this happens, the mods are likely in the old format (that somehow was not converted during
            // migration). Convert them.
            var convertedMods = LegacyModConverter.convert(score.getMods());

            // Scores that are using the legacy mods format are guaranteed to use these mods.
            convertedMods.put(new ModReplayV6());

            score.setMods(convertedMods.serializeMods());
            DatabaseManager.getScoreInfoTable().updateScore(score);

            try {
                stat = score.toStatisticV2(difficulty);
            } catch (IllegalArgumentException e2) {
                Debug.e("Cannot not open score after mod conversion: " + e2.getMessage(), e2);
                ToastLogger.showText("Could not open score", true);
                return;
            }
        }

        // Since the statistics will be parsed in ScoringScene.load, we take the chance to update the score with its
        // complete statistics.
        boolean scoreNeedsUpdate =
            stat.getSliderHeadHits() == -1 ||
            stat.getSliderTickHits() == -1 ||
            stat.getSliderRepeatHits() == -1 ||
            stat.getSliderEndHits() == -1;

        var replayFile = new File(Config.getScorePath() + stat.getReplayFilename());

        scoreScene.load(stat, null, null, replayFile.exists() ? replayFile.getAbsolutePath() : null, null, selectedBeatmap);

        if (scoreNeedsUpdate) {
            score.setSliderHeadHits(stat.getSliderHeadHits() == -1 ? null : stat.getSliderHeadHits());
            score.setSliderTickHits(stat.getSliderTickHits() == -1 ? null : stat.getSliderTickHits());
            score.setSliderRepeatHits(stat.getSliderRepeatHits() == -1 ? null : stat.getSliderRepeatHits());
            score.setSliderEndHits(stat.getSliderEndHits() == -1 ? null : stat.getSliderEndHits());

            DatabaseManager.getScoreInfoTable().updateScore(score);
        }

        Scenes.setScene(scoreScene.getScene());
    }


    public void onScroll(final float where) {
        velocityY = 0;
        camY = where - Config.getRES_HEIGHT() / 2f;
    }

    public void back() {
        back(true);
    }

    private void back(boolean resetMultiplayerBeatmap) {

        if (Multiplayer.isMultiplayer) {
            if (resetMultiplayerBeatmap) {
                resetMultiplayerRoomBeatmap();
            }

            Multiplayer.roomScene.show();
            return;
        }

        resetMusicEffects();
        startMusicVolumeAnimation(0.5f);
        GlobalManager.getInstance().getMainScene().show();
    }

    private void resetMultiplayerRoomBeatmap() {
        if (!Multiplayer.isMultiplayer) {
            return;
        }

        // Locking host from change beatmap before the server responses to beatmapChange
        Multiplayer.roomScene.isWaitingForBeatmapChange.set(true);

        if (!Multiplayer.isConnected()) {
            return;
        }

        // Now we update the beatmap
        if (Multiplayer.room != null && Multiplayer.room.getPreviousBeatmap() != null) {
            var beatmap = Multiplayer.room.getPreviousBeatmap();

            RoomAPI.changeBeatmap(
                    beatmap.getMd5(),
                    beatmap.getTitle(),
                    beatmap.getArtist(),
                    beatmap.getVersion(),
                    beatmap.getCreator()
            );
        } else {
            RoomAPI.changeBeatmap();
        }
    }

    private void setMultiplayerRoomBeatmap(BeatmapInfo beatmapInfo) {
        if (!Multiplayer.isMultiplayer) {
            return;
        }

        // Locking host from change beatmap before the server responses to beatmapChange
        Multiplayer.roomScene.isWaitingForBeatmapChange.set(true);

        if (!Multiplayer.isConnected()) {
            return;
        }

        // Now we update the beatmap
        if (beatmapInfo != null) {
            RoomAPI.changeBeatmap(
                    beatmapInfo.getMD5(),
                    beatmapInfo.getTitle(),
                    beatmapInfo.getArtist(),
                    beatmapInfo.getVersion(),
                    beatmapInfo.getCreator()
            );
        } else {
            RoomAPI.changeBeatmap();
        }
    }

    public void reloadScoreboard() {
        if (Verktex.getScene() != scene) {
            return;
        }

        board.init(selectedBeatmap);
    }

    public void setY(final float y) {
        velocityY = 0;
        camY = y;
    }

    public void startMusicVolumeAnimation() {
        startMusicVolumeAnimation(0, 1);
    }

    public void startMusicVolumeAnimation(float initialVolume) {
        startMusicVolumeAnimation(initialVolume, 1);
    }

    public void startMusicVolumeAnimation(float initialVolume, float endVolume) {
        stopMusicVolumeAnimation();

        var songService = GlobalManager.getInstance().getSongService();
        if (songService == null || songService.getStatus() == Status.STOPPED) {
            return;
        }

        songService.setVolume(initialVolume * Config.getBgmVolume());

        if (initialVolume == endVolume) {
            return;
        }

        Execution.mainThread(() -> {
            musicVolumeAnimator = ValueAnimator.ofFloat(initialVolume, endVolume);
            // See https://github.com/ppy/osu/blob/790f863e0654fd563b57ab699d6be86895e756ab/osu.Game/Overlays/MusicController.cs#L529-L535
            // for the duration. Since SongService only supports one BASS channel at a time, we cannot apply part of the animation
            // to the previous song.
            musicVolumeAnimator.setDuration((long) (800 * Math.abs(endVolume - initialVolume)));
            musicVolumeAnimator.setInterpolator(input -> EasingKt.interpolate(Easing.Out, input));
            musicVolumeAnimator.addUpdateListener(animation -> {
                var animatorSongService = GlobalManager.getInstance().getSongService();
                if (animatorSongService == null) {
                    return;
                }

                if (animatorSongService.getStatus() == Status.STOPPED) {
                    musicVolumeAnimator.cancel();
                    return;
                }

                animatorSongService.setVolume(animation.getAnimatedFraction() * Config.getBgmVolume());
            });

            musicVolumeAnimator.start();
        });
    }

    public void stopMusicVolumeAnimation() {
        Execution.mainThread(() -> {
            if (musicVolumeAnimator != null) {
                musicVolumeAnimator.cancel();
            }
        });
    }

    public void stopMusic() {
        stopMusicVolumeAnimation();

        var songService = GlobalManager.getInstance().getSongService();

        if (songService != null) {
            GlobalManager.getInstance().getSongService().stop();
        }
    }

    public void playMusic(final String filePath, final int previewTime) {
        if (!Config.isPlayMusicPreview()) {
            return;
        }

        if (musicLoadingJob != null) {
            musicLoadingJob.cancel(new CancellationException("Music loading has been cancelled."));
        }

        stopMusicVolumeAnimation();
        allowAutomaticPlaybackRestart = false;
        musicLoadingJob = Execution.async(scope -> {
            var songService = GlobalManager.getInstance().getSongService();
            if (songService != null) {
                songService.stop();
            }

            try {
                JobKt.ensureActive(scope.getCoroutineContext());

                songService.preLoad(filePath);
                updateMusicEffects();

                JobKt.ensureActive(scope.getCoroutineContext());
                songService.play();
                startMusicVolumeAnimation();
                if (previewTime >= 0) {
                    songService.seekTo(previewTime);
                } else {
                    songService.seekTo((int) (songService.getLength() * 0.4f));
                }

                allowAutomaticPlaybackRestart = true;
            } catch (final Exception e) {
                if (e instanceof CancellationException) {
                    throw e;
                }

                Debug.e("LoadingMusic: " + e.getMessage(), e);
            }
        });
    }

    public void updateMusicEffects() {
        var songService = GlobalManager.getInstance().getSongService();
        if (songService == null) {
            return;
        }

        var enabledMods = ModMenu.INSTANCE.getEnabledMods();
        float speed = ModUtils.calculateRate(enabledMods.values(), Double.POSITIVE_INFINITY);
        boolean adjustPitch = Config.isShiftPitchInRateChange() || enabledMods.contains(ModNightCore.class);

        songService.setSpeed(speed);
        songService.setAdjustPitch(adjustPitch);
    }

    public void resetMusicEffects() {
        var songService = GlobalManager.getInstance().getSongService();
        if (songService == null) {
            return;
        }

        songService.setSpeed(1);
        songService.setAdjustPitch(false);
    }

    public boolean isSelectAllowed() {
        return true;
    }

    public void showPropertiesMenu(BeatmapSetItem item) {
        if (item == null) {
            if (selectedItem == null) {
                return;
            }
            item = selectedItem;
        }
        (new BeatmapPropertiesFragment()).show(SongMenu.this, item);
    }

    public void showDeleteScoreMenu(int scoreId) {
        (new ScoreMenuFragment()).show(selectedBeatmap, scoreId);
    }

    public void select() {
        // Selecting adds the difficulties of the beatmap set to the list, and it's done from other threads once the
        // scene is shown.
        Verktex.withTreeLock(() -> {
            selectCurrentBeatmap();
            return Unit.INSTANCE;
        });
    }

    private void selectCurrentBeatmap() {
        if (GlobalManager.getInstance().getSelectedBeatmap() != null) {
            BeatmapInfo beatmapInfo = GlobalManager.getInstance().getSelectedBeatmap();

            var i = items.size() - 1;
            while (i >= 0) {
                var item = items.get(i);
                if (item.getBeatmapSetInfo().getDirectory().equals(beatmapInfo.getSetDirectory())) {
                    item.select();
                    break;
                }
                --i;
            }
        }
    }

    public BeatmapInfo getSelectedBeatmap() {
        return selectedBeatmap;
    }

    private void tryReloadMenuItems(SortOrder order) {
        switch (order) {
            case Title:
            case Artist:
            case Creator:
            case Date:
            case Bpm:
                reloadMenuItems(GroupType.MapSet);
                break;
            case DroidStars:
            case StandardStars:
            case Length:
                reloadMenuItems(GroupType.SingleDiff);
                break;
        }
    }

    private void reloadMenuItems(GroupType type) {
        if (!groupType.equals(type)) {
            groupType = type;
//            float oy = 10;
            for (BeatmapSetItem item : items) {
                item.removeFromScene();
            }
            items.clear();
            switch (type) {
                case MapSet:
                    for (final BeatmapSetInfo i : LibraryManager.getLibrary()) {
                        final BeatmapSetItem item = new BeatmapSetItem(this, i);
                        items.add(item);
                        item.attachToScene(scene, backLayer);
//                        oy += item.getHeight();
                    }
                    break;
                case SingleDiff:
                    for (final BeatmapSetInfo i : LibraryManager.getLibrary()) {
                        for (int j = 0; j < i.getCount(); j++) {
                            final BeatmapSetItem item = new BeatmapSetItem(this, i, j);
                            items.add(item);
                            item.attachToScene(scene, backLayer);
//                            oy += item.getHeight();
                        }
                    }
                    break;
            }
            final String lowerFilter = searchBar.getFilter().toLowerCase();
            final boolean favsOnly = searchBar.isFavoritesOnly();

            var limit = DatabaseManager.getBeatmapCollectionsTable().getBeatmaps(searchBar.getFavoriteFolder());
            for (final BeatmapSetItem item : items) {
                item.applyFilter(lowerFilter, favsOnly, limit);
            }
        }
    }

    public void setStarsDisplay(float star) {
        if (beatmapDifficultyText == null) {
            return;
        }

        String str = beatmapDifficultyText.getText().toString();
        String[] strs = str.split("Stars: ");
        if (strs.length == 2) {
            beatmapDifficultyText.setText(strs[0] + "Stars: " + GameHelper.Round(star, 2));
        }
    }

    private void reSelectItem(String beatmapFilename) {
        if (!beatmapFilename.isEmpty()) {
            if (selectedBeatmap.getFilename().equals(beatmapFilename) && items.size() > 1 && selectedItem != null && selectedItem.isVisible()) {
                velocityY = 0;
                float height = 0;
                for (int i = 0; i < items.size(); i++) {
                    if (items.get(i) == selectedItem) {
                        break;
                    }
                    height += items.get(i).getInitialHeight();
                }
                camY = height - Config.getRES_HEIGHT() / 2f;
                camY += items.get(0).getTotalHeight() / 2;
                return;
            }
            for (int i = items.size() - 1; i >= 0; i--) {
                BeatmapSetItem item = items.get(i);
                if (item == null || !item.isVisible()) continue;
                int beatmapId = item.tryGetCorrespondingBeatmapId(beatmapFilename);
                if (beatmapId >= 0) {
                    item.select(false);
                    if (beatmapId != 0) {
                        item.selectBeatmap(item.getBeatmapSpritesById(beatmapId), false);
                    }
                    break;
                }
            }
        }
    }

    private void cancelCalculationJobs() {
        if (calculationJob != null) {
            calculationJob.cancel(new CancellationException("Difficulty calculation has been cancelled."));
        }

        ModMenu.INSTANCE.cancelCalculationJob();
    }

    private void cancelMapStatusLoadingJob() {
        if (mapStatusJob != null) {
            mapStatusJob.cancel(new CancellationException("Beatmap status check has been cancelled."));
        }
    }

    private void updateScoringSwitcherStatus(boolean forceUpdate) {
        if (scoringSwitcher == null) {
            return;
        }

        if (selectedBeatmap == null || !board.isShowOnlineScores()) {
            scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded("ranking_disabled"));
            return;
        }

        var md5 = selectedBeatmap.getMD5();
        var cachedStatus = mapStatuses.get(md5);

        if (!forceUpdate && cachedStatus != null) {
            scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded(
                "selection-" + switch (cachedStatus) {
                    case ranked, approved, loved -> cachedStatus.name().toLowerCase();
                    case qualified -> "approved";
                    default -> "question";
                }
            ));
            return;
        }

        var textureName = "ranking_enabled_" + switch (Config.getBeatmapLeaderboardScoringMode()) {
            case SCORE -> "score";
            case PP -> "pp";
        };

        scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTexture(textureName));

        cancelMapStatusLoadingJob();

        mapStatusJob = Execution.async(scope -> {
            try {
                JobKt.ensureActive(scope.getCoroutineContext());

                var status = OnlineManager.getInstance().getBeatmapStatus(md5);

                if (!board.isShowOnlineScores() || status == null || scoringSwitcher == null || selectedBeatmap == null || !selectedBeatmap.getMD5().equals(md5)) {
                    return;
                }

                mapStatuses.put(md5, status);

                JobKt.ensureActive(scope.getCoroutineContext());

                scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTextureIfLoaded(
                    "selection-" + switch (status) {
                        case ranked, approved, loved -> status.name().toLowerCase();
                        default -> "question";
                    }
                ));
            } catch (OnlineManagerException e) {
                Debug.e("Cannot get beatmap status: " + e.getMessage(), e);

                JobKt.ensureActive(scope.getCoroutineContext());

                if (scoringSwitcher != null) {
                    scoringSwitcher.setTextureRegion(ResourceManager.getInstance().getTexture(textureName));
                }
            }
        });
    }

    /**
     * Called when the beatmap table changes. Most commonly during difficulty calculation.
     */
    public void onDifficultyCalculationEnd() {

        if (Verktex.getScene() != scene) {
            return;
        }

        Execution.updateThread(() -> {

            // If the sort order is related to difficulty, we need to reload the menu items.
            if (sortOrder == SortOrder.DroidStars || sortOrder == SortOrder.StandardStars) {
                reload();
                show();
                select();
            } else {
                reloadCurrentSelection();
            }

        });
    }


    public enum SortOrder {
        Title,
        Artist,
        Creator,
        Date,
        Bpm,
        DroidStars,
        StandardStars,
        Length
    }

    public enum GroupType {
        MapSet, SingleDiff
    }

    /**
     * The old engine's sprite background: the sprite drawn under the scene at the position and size it was given.
     */
    private void setSpriteBackground(Sprite sprite) {
        sprite.removeSelf();
        var container = new Container();
        container.plusAssign(sprite);
        scene.setBackground(new Background.Component(container));
    }

    /**
     * A sprite of a background texture as wide as the screen, centered vertically.
     */
    private static Sprite createBackgroundSprite(Texture.Region tex) {
        float height = tex.getDisplayHeight();
        height *= Config.getRES_WIDTH() / tex.getDisplayWidth();

        var sprite = new Sprite(tex);
        sprite.setScaleType(ScaleType.Stretch);
        sprite.setPosition(0, (Config.getRES_HEIGHT() - height) / 2);
        Components.setExactSize(sprite, Config.getRES_WIDTH(), height);
        return sprite;
    }

    /**
     * A text of the beatmap's statistics that shows its attributes when tapped.
     */
    private class BeatmapStatisticToggleText extends TouchContainer {

        private final Text text;

        public BeatmapStatisticToggleText(float pX, float pY, String fontName, String pText) {
            text = ResourceManager.getInstance().getFont(fontName).createText(pText);
            ComponentExtensions.measureNow(text);
            plusAssign(text);
            setPosition(pX, pY);
        }

        public CharSequence getText() {
            return text.getText();
        }

        public void setText(String value) {
            text.setText(value);
        }

        public void setTextColor(float red, float green, float blue) {
            ComponentExtensions.setColor(text, red, green, blue, 1f);
        }

        /**
         * The bottom of the text as it was measured when made, for the texts placed under it.
         */
        public float getBottom() {
            return Components.getY(this) + Components.getHeight(text);
        }

        private boolean moved = false;
        private float dx = 0, dy = 0;

        @Override
        public boolean onAreaTouched(PointerEvent pSceneTouchEvent, float pTouchAreaLocalX, float pTouchAreaLocalY) {
            if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                if (currentPressedButton == null) {
                    currentPressedButton = this;
                    moved = false;
                    dx = pTouchAreaLocalX;
                    dy = pTouchAreaLocalY;
                }
                return true;
            }

            if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                if (currentPressedButton == this) {
                    currentPressedButton = null;
                    var selectedBeatmap = SongMenu.this.selectedBeatmap;

                    if (selectedBeatmap != null && !moved) {
                        var mods = ModMenu.INSTANCE.getEnabledMods();
                        new BeatmapAttributeDisplay(selectedBeatmap.getBeatmapDifficulty(), mods.values()).show();
                    }
                }
                return true;
            }

            if (AreaTouch.isActionMove(pSceneTouchEvent)
                    && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50 && currentPressedButton == this) {
                currentPressedButton = null;
                moved = true;
            }

            return false;
        }
    }
}
