package ru.nsu.ccfit.zuev.osu;

import com.reco1l.verktex.data.Padding;
import com.osudroid.ui.Scenes;
import static com.acivev.ui.EffectKt.addFireworksWithPeriod;
import static com.acivev.ui.EffectKt.addSnowfallWithPeriod;

import android.content.Context;
import android.content.Intent;
import android.graphics.PointF;
import android.net.Uri;
import android.util.Log;

import com.acivev.VibratorManager;
import com.osudroid.beatmaps.BeatmapCache;
import com.osudroid.utils.Debug;
import com.osudroid.utils.Execution;
import com.reco1l.verktex.data.Anchor;
import com.osudroid.ui.BannerManager;
import com.osudroid.ui.BannerManager.BannerSprite;
import com.osudroid.data.BeatmapInfo;
import com.osudroid.ui.MainMenu;

import com.osudroid.beatmaplisting.BeatmapListing;
import com.reco1l.osu.ui.HorizontalMessageDialog;
import com.osudroid.beatmaps.timings.EffectControlPoint;
import com.osudroid.beatmaps.timings.TimingControlPoint;

import com.osudroid.ui.AreaTouch;
import com.osudroid.ui.ComponentExtensions;
import com.osudroid.ui.Components;
import com.osudroid.ui.GameTransforms;
import com.osudroid.ui.PositionTransforms;
import com.osudroid.ui.StarSpout;
import com.osudroid.ui.TouchContainer;
import com.osudroid.ui.TouchSprite;
import com.reco1l.verktex.data.Background;
import com.reco1l.verktex.data.Color3;
import com.reco1l.verktex.data.CornerRadius;
import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.data.Vec2;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.Component;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.TransformsKt;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.dialog.ConfirmDialog;
import com.reco1l.verktex.ui.shape.Box;
import com.reco1l.verktex.ui.text.Text;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.TimerTask;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import ru.nsu.ccfit.zuev.audio.BassSoundProvider;
import ru.nsu.ccfit.zuev.audio.Status;
import ru.nsu.ccfit.zuev.osu.game.LinearSongProgress;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osu.online.OnlinePanel;
import ru.nsu.ccfit.zuev.osu.online.OnlineScoring;
import ru.nsu.ccfit.zuev.osu.scoring.Replay;
import ru.nsu.ccfit.zuev.osu.scoring.ScoringScene;
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2;
import ru.nsu.ccfit.zuev.osuplus.BuildConfig;

/**
 * Created by Fuuko on 2015/4/24.
 */
public class MainScene {
    public LinearSongProgress progressBar;
    public BeatmapInfo beatmapInfo;
    private Context context;
    private Sprite logo, logoOverlay, background, lastBackground;
    private float logoWidth, logoHeight;
    private Sprite music_nowplay;
    private Scene scene;
    private Text musicInfoText;
    private final Box[] spectrum = new Box[120];
    private final float[] peakLevel = new float[120];
    private final float[] peakDownRate = new float[120];
    private final float[] peakAlpha = new float[120];
    private LinkedList<TimingControlPoint> timingControlPoints;
    private LinkedList<EffectControlPoint> effectControlPoints;
    private TimingControlPoint currentTimingPoint;
    private EffectControlPoint currentEffectPoint;

    private int particleBeginTime = 0;
    private boolean particleEnabled = false;
    private boolean isContinuousKiai = false;

    private final StarSpout[] particleSystem = new StarSpout[2];

    private boolean musicStarted;
    private BassSoundProvider hitsound;

    private double bpmLength = 1000;
    private double beatPassTime = 0;
    private boolean doChange = false;
    private boolean doStop = false;
    private long lastHit = 0;
    public boolean isOnExitAnim = false;

    private boolean isMenuShowed = false;
    private boolean doMenuShow = false;
    private float showPassTime = 0;
    private float menuBarX = 0;

    private MainMenu menu;

    public void load(Context context) {
        this.context = context;
        Debug.i("Load: mainMenuLoaded()");
        VibratorManager.INSTANCE.init(context);
        scene = new Scene() {
            @Override
            protected void onUpdate(FrameClock clock) {
                super.onUpdate(clock);
                MainScene.this.onUpdate(clock.getElapsedFrameTime());
            }
        };
        // Drawn under the display's cutouts, as the old engine's scenes were.
        scene.setPadding(Padding.Companion.getZero());

        final Texture.Region tex = ResourceManager.getInstance().getTexture("menu-background");

        if (tex != null) {
            float height = tex.getDisplayHeight();
            height *= Config.getRES_WIDTH()
                    / tex.getDisplayWidth();

            // The old engine's sprite background, drawn under the scene at the size it was given.
            final Container menuBg = new Container();
            menuBg.plusAssign(stretchedSprite(tex, 0, (Config.getRES_HEIGHT() - height) / 2, Config.getRES_WIDTH(), height));
            scene.setBackground(new Background.Component(menuBg));
        } else {
            scene.setBackground(new Background.Color(new Color3(70 / 255f, 129 / 255f, 252 / 255f).alpha(1f)));
        }
        lastBackground = stretchedSprite(ResourceManager.getInstance().getTexture("emptyavatar"), 0, 0, Config.getRES_WIDTH(), Config.getRES_HEIGHT());

        addSnowfallWithPeriod(scene, context);
        addFireworksWithPeriod(scene, context);

        final Texture.Region logotex = ResourceManager.getInstance().getTexture("logo");
        logoWidth = logotex.getDisplayWidth();
        logoHeight = logotex.getDisplayHeight();
        logo = new TouchSprite(logotex) {
            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    if (hitsound != null) {
                        hitsound.play();
                    }
                    Debug.i("logo down");
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    Debug.i("logo up");
                    Debug.i("doMenuShow " + doMenuShow + " isMenuShowed " + isMenuShowed + " showPassTime " + showPassTime);
                    if (doMenuShow && isMenuShowed) {
                        showPassTime = 20000;
                    }
                    if (!doMenuShow && !isMenuShowed && Components.getX(logo) == (Config.getRES_WIDTH() - logoWidth) / 2) {
                        doMenuShow = true;
                        showPassTime = 0;
                    }
                    Debug.i("doMenuShow " + doMenuShow + " isMenuShowed " + isMenuShowed + " showPassTime " + showPassTime);
                    return true;
                }
                return false;
            }
        };

        logoOverlay = new Sprite(logotex);
        logoOverlay.setScale(1.07f);
        logoOverlay.setAlpha(0.2f);

        menu = new MainMenu(this);

        TouchContainer box = new TouchContainer() {

            {
                Text versionText = ResourceManager.getInstance().getFont("smallFont").createText("osu!droid " + BuildConfig.VERSION_NAME);
                ComponentExtensions.measureNow(versionText);
                versionText.setPosition(10f, 2f);
                plusAssign(versionText);

                float height = Components.getHeight(versionText) + 4f;
                setSize(Components.getWidth(versionText) + 20f, height);
                setPosition(10f, Config.getRES_HEIGHT() - height - 10f);
                setBackground(new Background.Color(new Color3(0f, 0f, 0f).alpha(0.5f))); // Black
                setRadius(new CornerRadius(DimensionKt.getPx(12f)));
            }

            @Override
            public boolean onAreaTouched(PointerEvent event, float localX, float localY) {
                if (AreaTouch.isActionUp(event)) {
                    new HorizontalMessageDialog()
                        .setTitle("About")
                        .setMessage(
                                "<h1>osu!droid</h1>\n" +
                                "<h5>Version " + BuildConfig.VERSION_NAME + "</h5>\n" +
                                "<p>Made by osu!droid team<br>osu! is © peppy 2007-2026</p>\n" +
                                "<br>\n" +
                                "<a href=\"https://osu.ppy.sh\">Visit official osu! website ↗</a>\n" +
                                "<br>\n" +
                                "<br>\n" +
                                "<a href=\"https://osudroid.moe\">Visit official osu!droid website ↗</a>\n" +
                                "<br>\n" +
                                "<br>\n" +
                                "<a href=\"https://discord.gg/nyD92cE\">Join the official Discord server ↗</a>\n",
                            true
                        )
                        .addButton("Changelog", dialog -> {
                            dialog.dismiss();

                            try {
                                var intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://osudroid.moe/changelog/latest"));
                                context.startActivity(intent);
                            } catch (Exception e) {
                                android.util.Log.e("MainScene", "Failed to load changelog", e);
                            }

                            return null;
                        })
                        .addButton("Close", dialog -> {
                            dialog.dismiss();
                            return null;
                        })
                        .show();
                }
                return true;
            }
        };
        scene.plusAssign(box);

        final Sprite music_prev = new TouchSprite(ResourceManager.getInstance().getTexture("music_prev")) {
            {
                setPosition(Config.getRES_WIDTH() - 50 * 6 + 35, 47);
                setSize(40, 40);
                setScaleType(ScaleType.Stretch);
            }


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    doChange = true;
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    if (lastHit == 0) {
                        lastHit = System.currentTimeMillis();
                    } else {
                        if (System.currentTimeMillis() - lastHit <= 1000 && !isOnExitAnim) {
                            return true;
                        }
                    }
                    lastHit = System.currentTimeMillis();
                    musicControl(MusicOption.PREV);
                    return true;
                }
                return false;
            }
        };

        final Sprite music_play = new TouchSprite(ResourceManager.getInstance().getTexture("music_play")) {
            {
                setPosition(Config.getRES_WIDTH() - 50 * 5 + 35, 47);
                setSize(40, 40);
                setScaleType(ScaleType.Stretch);
            }


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    musicControl(MusicOption.PLAY);
                    return true;
                }
                return false;
            }
        };

        final Sprite music_pause = new TouchSprite(ResourceManager.getInstance().getTexture("music_pause")) {
            {
                setPosition(Config.getRES_WIDTH() - 50 * 4 + 35, 47);
                setSize(40, 40);
                setScaleType(ScaleType.Stretch);
            }


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    musicControl(MusicOption.PAUSE);
                    return true;
                }
                return false;
            }
        };

        final Sprite music_stop = new TouchSprite(ResourceManager.getInstance().getTexture("music_stop")) {
            {
                setPosition(Config.getRES_WIDTH() - 50 * 3 + 35, 47);
                setSize(40, 40);
                setScaleType(ScaleType.Stretch);
            }


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    doStop = true;
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    musicControl(MusicOption.STOP);
                    return true;
                }
                return false;
            }
        };

        final Sprite music_next = new TouchSprite(ResourceManager.getInstance().getTexture("music_next")) {
            {
                setPosition(Config.getRES_WIDTH() - 50 * 2 + 35, 47);
                setSize(40, 40);
                setScaleType(ScaleType.Stretch);
            }


            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                         final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    doChange = true;
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    if (lastHit == 0) {
                        lastHit = System.currentTimeMillis();
                    } else {
                        if (System.currentTimeMillis() - lastHit <= 1000 && !isOnExitAnim) {
                            return true;
                        }
                    }
                    lastHit = System.currentTimeMillis();
                    musicControl(MusicOption.NEXT);
                    return true;
                }
                return false;
            }
        };

        musicInfoText = ResourceManager.getInstance().getFont("font").createText("");
        musicInfoText.setAlignment(Anchor.TopRight);

        final Texture.Region nptex = ResourceManager.getInstance().getTexture("music_np");
        music_nowplay = stretchedSprite(nptex, Utils.toRes(Config.getRES_WIDTH() - 500), 0, 40 * nptex.getDisplayWidth() / nptex.getDisplayHeight(), 40);

        for (int i = 0; i < 120; i++) {
            final float pX = (float) Config.getRES_WIDTH() / 2;
            final float pY = (float) Config.getRES_HEIGHT() / 2;

            spectrum[i] = new Box();
            spectrum[i].setPosition(pX, pY);
            spectrum[i].setSize(260, 10);
            spectrum[i].setRotationOrigin(Anchor.CenterLeft);
            spectrum[i].setScaleOrigin(Anchor.CenterLeft);
            spectrum[i].setRotationZ(-220 + i * 3f);
            spectrum[i].setAlpha(0.0f);

            scene.plusAssign(spectrum[i]);
        }

        Texture.Region starRegion = ResourceManager.getInstance().getTexture("star");

        particleSystem[0] = new StarSpout(starRegion, -40, (float) (Config.getRES_HEIGHT() * 3) / 4, 150, 430, -480, -520, 10, 30, 32, 48);
        scene.plusAssign(particleSystem[0]);

        particleSystem[1] = new StarSpout(starRegion, Config.getRES_WIDTH(), (float) (Config.getRES_HEIGHT() * 3) / 4, -150, -430, -480, -520, -10, 30, 32, 48);
        scene.plusAssign(particleSystem[1]);

        Texture.Region beatmapDownloaderTex = ResourceManager.getInstance().getTexture("beatmap_downloader");
        Sprite beatmapDownloader = new TouchSprite(beatmapDownloaderTex) {
            {
                setPosition(Config.getRES_WIDTH() - beatmapDownloaderTex.getDisplayWidth(), (Config.getRES_HEIGHT() - beatmapDownloaderTex.getDisplayHeight()) / 2f);
            }

            @Override
            public boolean onAreaTouched(PointerEvent pSceneTouchEvent, float pTouchAreaLocalX, float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 0.7f, 0.7f, 0.7f, 1f);
                    doStop = true;
                    return true;
                }

                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(this, 1, 1, 1, 1);
                    new BeatmapListing().show();
                    return true;
                }

                return false;
            }
        };

        menu.getFirst().setAlpha(0f);
        menu.getSecond().setAlpha(0f);
        menu.getThird().setAlpha(0f);

        logo.setPosition((Config.getRES_WIDTH() - logoWidth) / 2, (Config.getRES_HEIGHT() - logoHeight) / 2);
        logoOverlay.setPosition((Config.getRES_WIDTH() - logoWidth) / 2, (Config.getRES_HEIGHT() - logoHeight) / 2);

        // The old engine's components scaled from their top left corner.
        for (var button : menu.getButtons()) {
            button.setScaleOrigin(Anchor.TopLeft);
        }

        menu.getSecond().setScale(Config.getRES_WIDTH() / 1024f);
        menu.getFirst().setScale(Config.getRES_WIDTH() / 1024f);
        menu.getThird().setScale(Config.getRES_WIDTH() / 1024f);

        final float logoX = (Config.getRES_WIDTH() - logoWidth) / 2;
        final float secondY = (Config.getRES_HEIGHT() - Components.getHeight(menu.getSecond())) / 2;
        menu.getSecond().setPosition(logoX + logoWidth - Config.getRES_WIDTH() / 2.5f, secondY);
        menu.getFirst().setPosition(logoX + logoWidth - Config.getRES_WIDTH() / 2.5f, secondY - Components.getHeight(menu.getFirst()) - 40 * Config.getRES_WIDTH() / 1024f);
        menu.getThird().setPosition(logoX + logoWidth - Config.getRES_WIDTH() / 2.5f, secondY + Components.getHeight(menu.getThird()) + 40 * Config.getRES_WIDTH() / 1024f);

        menuBarX = logoX + logoWidth - Config.getRES_WIDTH() / 2.5f;

        scene.add(0, lastBackground);
        scene.plusAssign(logo);
        scene.plusAssign(logoOverlay);
        scene.plusAssign(music_nowplay);
        scene.plusAssign(musicInfoText);
        scene.plusAssign(music_prev);
        scene.plusAssign(music_play);
        scene.plusAssign(music_pause);
        scene.plusAssign(music_stop);
        scene.plusAssign(music_next);
        scene.plusAssign(beatmapDownloader);

        if (BuildConfig.DEBUG) {
            ResourceManager.getInstance().loadHighQualityAsset("dev-build-overlay", "dev-build-overlay.png");

            Texture.Region debugOverlayTexture = ResourceManager.getInstance().getTexture("dev-build-overlay");
            Sprite debugOverlay = new Sprite(debugOverlayTexture);
            debugOverlay.setPosition(Config.getRES_WIDTH() / 2f, Config.getRES_HEIGHT());
            debugOverlay.setOrigin(Anchor.BottomCenter);
            scene.plusAssign(debugOverlay);

            Text debugText = ResourceManager.getInstance().getFont("smallFont").createText("DEVELOPMENT BUILD");
            ComponentExtensions.measureNow(debugText);
            float debugTextWidth = Components.getWidth(debugText), debugTextHeight = Components.getHeight(debugText);
            ComponentExtensions.setColor(debugText, 1f, 237f / 255f, 0f, 1f);
            debugText.setPosition((Config.getRES_WIDTH() - debugTextWidth) / 2f, Config.getRES_HEIGHT() - debugOverlayTexture.getDisplayHeight() - 1f - debugTextHeight);

            Text debugTextShadow = ResourceManager.getInstance().getFont("smallFont").createText("DEVELOPMENT BUILD");
            ComponentExtensions.setColor(debugTextShadow, 0f, 0f, 0f, 0.5f);
            debugTextShadow.setPosition((Config.getRES_WIDTH() - debugTextWidth) / 2f + 2f, Config.getRES_HEIGHT() - debugOverlayTexture.getDisplayHeight() - 1f - debugTextHeight + 2f);

            scene.plusAssign(debugTextShadow);
            scene.plusAssign(debugText);
        }

        progressBar = new LinearSongProgress(scene, 0, 0, new PointF(Utils.toRes(Config.getRES_WIDTH() - 320), Utils.toRes(100)));
        progressBar.setProgressRectColor(new Color3(0.9f, 0.9f, 0.9f));
        progressBar.setProgressRectAlpha(0.8f);

        createOnlinePanel(scene);

        hitsound = ResourceManager.getInstance().loadSound("menuhit", "sfx/menuhit.ogg", false);
    }

    public void loadBannerSprite() {

        if (!Config.isStayOnline()) {
            return;
        }

        BannerSprite sprite = BannerManager.loadBannerSprite();
        if (sprite != null) {
            sprite.setPosition(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
            sprite.setOrigin(Anchor.BottomRight);
            Execution.updateThread(() -> scene.plusAssign(sprite));
        }
    }

    private void createOnlinePanel(Scene scene) {
        Config.loadOnlineConfig(context);
        OnlineManager.getInstance().init();

        if (OnlineManager.getInstance().isStayOnline()) {
            Debug.i("Stay online, creating panel");
            OnlineScoring.getInstance().createPanel();
            final OnlinePanel panel = OnlineScoring.getInstance().getPanel();
            panel.setPosition(5, 5);
            scene.plusAssign(panel);
        }

        OnlineScoring.getInstance().login();
    }

    public void reloadOnlinePanel() {
        // IndexOutOfBoundsException 141 fix
        Execution.updateThread(() -> {
            // There's no panel while offline.
            var panel = OnlineScoring.getInstance().getPanel();
            if (panel != null) {
                scene.minusAssign(panel);
            }
            createOnlinePanel(scene);
        });
    }

    public void musicControl(MusicOption option) {
        if (GlobalManager.getInstance().getSongService() == null || beatmapInfo == null) {
            return;
        }
        switch (option) {
            case PREV: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING || GlobalManager.getInstance().getSongService().getStatus() == Status.PAUSED) {
                    GlobalManager.getInstance().getSongService().stop();
                }
                currentTimingPoint = null;
                LibraryManager.selectPreviousBeatmapSet();
                loadBeatmapInfo();
                loadTimingPoints(true);
                doChange = false;
                doStop = false;
            }
            break;
            case PLAY: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PAUSED || GlobalManager.getInstance().getSongService().getStatus() == Status.STOPPED) {
                    if (GlobalManager.getInstance().getSongService().getStatus() == Status.STOPPED) {
                        loadTimingPoints(false);
                        GlobalManager.getInstance().getSongService().preLoad(beatmapInfo.getAudioPath());

                        if (currentTimingPoint != null) {
                            bpmLength = currentTimingPoint.msPerBeat;
                            beatPassTime = 0;
                        }
                    }
                    if (GlobalManager.getInstance().getSongService().getStatus() == Status.PAUSED && currentTimingPoint != null) {
                        bpmLength = currentTimingPoint.msPerBeat;
                        int position = GlobalManager.getInstance().getSongService().getPosition();
                        beatPassTime = (position - currentTimingPoint.time) % bpmLength;
                    }

                    GlobalManager.getInstance().getSongService().play();
                    doStop = false;
                }
            }
            break;
            case PAUSE: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING) {
                    GlobalManager.getInstance().getSongService().pause();
                    bpmLength = 1000;
                    beatPassTime = 0;
                }
            }
            break;
            case STOP: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING || GlobalManager.getInstance().getSongService().getStatus() == Status.PAUSED) {
                    GlobalManager.getInstance().getSongService().stop();
                    bpmLength = 1000;
                    beatPassTime = 0;
                }
            }
            break;
            case NEXT: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING || GlobalManager.getInstance().getSongService().getStatus() == Status.PAUSED) {
                    GlobalManager.getInstance().getSongService().stop();
                }
                LibraryManager.selectNextBeatmapSet();
                currentTimingPoint = null;
                loadBeatmapInfo();
                loadTimingPoints(true);
                doChange = false;
                doStop = false;
            }
            break;
            case SYNC: {
                if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING && currentTimingPoint != null) {
                    int position = GlobalManager.getInstance().getSongService().getPosition();
                    beatPassTime = (position - currentTimingPoint.time) % bpmLength;
                }
            }
        }
    }

    private void onUpdate(final float pSecondsElapsed) {
        beatPassTime += pSecondsElapsed * 1000;
        if (isOnExitAnim) {
            for (Box specRectangle : spectrum) {
                Components.setWidth(specRectangle, 0);
                specRectangle.setAlpha(0);
            }
            return;
        }

        if (GlobalManager.getInstance().getSongService() == null || !musicStarted || GlobalManager.getInstance().getSongService().getStatus() == Status.STOPPED) {
            bpmLength = 1000;
        }

        if (doMenuShow && !isMenuShowed) {
            moveX(logo, 0.3f, (float) Config.getRES_WIDTH() / 2 - logoWidth / 2, (float) Config.getRES_WIDTH() / 3 - logoWidth / 2, Easing.OutExpo);
            moveX(logoOverlay, 0.3f, (float) Config.getRES_WIDTH() / 2 - logoWidth / 2, (float) Config.getRES_WIDTH() / 3 - logoWidth / 2, Easing.OutExpo);
            for (Box rectangle : spectrum) {
                moveX(rectangle, 0.3f, (float) Config.getRES_WIDTH() / 2, (float) Config.getRES_WIDTH() / 3, Easing.OutExpo);
            }

            menu.attachButtons();
            menu.showFirstMenu();

            for (var button : menu.getButtons()) {
                TransformsKt.clearTransforms(button);
                Components.setX(button, menuBarX - 100);
                button.setAlpha(0f);

                GameTransforms.beginSequence(button, sequence -> sequence
                        .animate(PositionTransforms.getPositionXProperty(button), menuBarX, 0.5f, Easing.OutElastic)
                        .fadeTo(0.9f, 0.5f, Easing.OutCubic));
            }

            isMenuShowed = true;
        }

        if (doMenuShow) {
            if (showPassTime > 10000f) {

                menu.showFirstMenu();

                for (var button : menu.getButtons()) {
                    // Do not allow the button to be pressed while it is disappearing.
                    button.setTouchEnabled(false);

                    TransformsKt.clearTransforms(button);
                    Components.setX(button, menuBarX);
                    button.setAlpha(0.9f);

                    GameTransforms.beginSequence(button, sequence -> sequence
                            .animate(PositionTransforms.getPositionXProperty(button), menuBarX - 50, 1f, Easing.OutExpo)
                            .fadeOut(1f, Easing.OutExpo)
                            .after(Component::removeSelf));
                }

                moveX(logo, 1f, (float) Config.getRES_WIDTH() / 3 - logoWidth / 2, (float) Config.getRES_WIDTH() / 2 - logoWidth / 2, Easing.OutBounce);
                moveX(logoOverlay, 1f, (float) Config.getRES_WIDTH() / 3 - logoWidth / 2, (float) Config.getRES_WIDTH() / 2 - logoWidth / 2, Easing.OutBounce);

                for (Box rectangle : spectrum) {
                    moveX(rectangle, 1f, (float) Config.getRES_WIDTH() / 3, (float) Config.getRES_WIDTH() / 2, Easing.OutBounce);
                }
                isMenuShowed = false;
                doMenuShow = false;
                showPassTime = 0;
            } else {
                showPassTime += pSecondsElapsed * 1000f;
            }
        }

        if (beatPassTime >= bpmLength) {
            beatPassTime %= bpmLength;

            if (logo != null) {
                final float beatLength = (float) (bpmLength / 1000);
                logo.setScale(1f);
                GameTransforms.beginSequence(logo, sequence -> sequence
                        .scaleTo(1.07f, beatLength * 0.9f)
                        .then()
                        .scaleTo(1f, beatLength * 0.07f));
            }
        }

        if (GlobalManager.getInstance().getSongService() != null) {
            if (!musicStarted) {
                if (currentTimingPoint == null) {
                    return;
                }

                bpmLength = currentTimingPoint.msPerBeat;
                beatPassTime = 0;
                progressBar.setStartTime(0);
                GlobalManager.getInstance().getSongService().play();
                GlobalManager.getInstance().getSongService().setVolume(Config.getBgmVolume());
//				ToastLogger.showText("BPM: " + 60 / bpmLength * 1000 + " Offset: " + offset, false);
                musicStarted = true;
            }

            if (GlobalManager.getInstance().getSongService().getStatus() == Status.PLAYING) {
//                syncPassedTime += pSecondsElapsed * 1000f;
                int position = GlobalManager.getInstance().getSongService().getPosition();
                progressBar.setTime(GlobalManager.getInstance().getSongService().getLength());
                progressBar.setPassedTime(position);
                progressBar.update(pSecondsElapsed * 1000);

                if (!timingControlPoints.isEmpty() && position > timingControlPoints.peek().time) {
                    while (!timingControlPoints.isEmpty() && position > timingControlPoints.peek().time) {
                        currentTimingPoint = timingControlPoints.pop();
                    }

                    bpmLength = currentTimingPoint.msPerBeat;
                    beatPassTime = (position - currentTimingPoint.time) % bpmLength;
                }

                if (!effectControlPoints.isEmpty() && position > effectControlPoints.peek().time) {
                    while (!effectControlPoints.isEmpty() && position > effectControlPoints.peek().time) {
                        currentEffectPoint = effectControlPoints.pop();
                    }

                    if (!isContinuousKiai && currentEffectPoint.isKiai) {
                        for (StarSpout particleSpout : particleSystem) {
                            particleSpout.setSpawnEnabled(true);
                        }
                        particleBeginTime = position;
                        particleEnabled = true;
                    }

                    isContinuousKiai = currentEffectPoint.isKiai;
                }

                if (particleEnabled && (position - particleBeginTime > 2000)) {
                    for (StarSpout particleSpout : particleSystem) {
                        particleSpout.setSpawnEnabled(false);
                    }
                    particleEnabled = false;
                }

                int windowSize = 240;
                int spectrumWidth = 120;
                float[] fft = GlobalManager.getInstance().getSongService().getSpectrum();
                if (fft == null) return;
                for (int i = 0, leftBound = 0; i < spectrumWidth; i++) {
                    float peak = 0;
                    int rightBound = (int) Math.pow(2., i * 9. / (windowSize - 1));
                    if (rightBound <= leftBound) rightBound = leftBound + 1;
                    if (rightBound > 511) rightBound = 511;

                    for (; leftBound < rightBound; leftBound++) {
                        if (peak < fft[1 + leftBound])
                            peak = fft[1 + leftBound];
                    }

                    float initialAlpha = 0.4f;
                    float gradient = 20;
                    float currPeakLevel = peak * 500;

                    if (currPeakLevel > peakLevel[i]) {
                        peakLevel[i] = currPeakLevel;
                        peakDownRate[i] = peakLevel[i] / gradient;
                        peakAlpha[i] = initialAlpha;

                    } else {
                        peakLevel[i] = Math.max(peakLevel[i] - peakDownRate[i], 0f);
                        peakAlpha[i] = Math.max(peakAlpha[i] - initialAlpha / gradient, 0f);
                    }

                    Components.setWidth(spectrum[i], 250f + peakLevel[i]);
                    spectrum[i].setAlpha(peakAlpha[i]);
                }
            } else {
                for (Box specRectangle : spectrum) {
                    Components.setWidth(specRectangle, 0);
                    specRectangle.setAlpha(0);
                }
                if (!doChange && !doStop && GlobalManager.getInstance().getSongService() != null && GlobalManager.getInstance().getSongService().getPosition() >= GlobalManager.getInstance().getSongService().getLength()) {
                    musicControl(MusicOption.NEXT);
                }
            }
        }
    }

    public void loadBeatmap() {
        LibraryManager.shuffleLibrary();
        loadBeatmapInfo();
        loadTimingPoints(true);
    }

    public void loadBeatmapInfo() {
        if (LibraryManager.getSizeOfBeatmaps() != 0) {

            beatmapInfo = LibraryManager.getCurrentBeatmapSet().getBeatmap(0);

            if (musicInfoText == null) {
                musicInfoText = ResourceManager.getInstance().getFont("font").createText("None...");
                musicInfoText.setPosition(Utils.toRes(Config.getRES_WIDTH() - 500), Utils.toRes(3));
                musicInfoText.setAlignment(Anchor.TopRight);
            }

            musicInfoText.setText(beatmapInfo.getArtistText() + " - " + beatmapInfo.getTitleText());

            try {
                ComponentExtensions.measureNow(musicInfoText);
                float musicInfoWidth = Components.getWidth(musicInfoText);
                musicInfoText.setPosition(Utils.toRes(Config.getRES_WIDTH() - 500 + 470 - musicInfoWidth), Components.getY(musicInfoText));
                music_nowplay.setPosition(Utils.toRes(Config.getRES_WIDTH() - 500 + 470 - musicInfoWidth - 130), 0);
            } catch (NullPointerException e) {
                musicInfoText.setPosition(Utils.toRes(Config.getRES_WIDTH() - 500 + 470 - 200), 5);
                music_nowplay.setPosition(Utils.toRes(Config.getRES_WIDTH() - 500 + 470 - 200 - 130), 0);
            }
        }
    }

    public void loadTimingPoints(boolean reloadMusic) {
        if (beatmapInfo == null) {
            return;
        }

        for (StarSpout particleSpout : particleSystem) {
            particleSpout.setSpawnEnabled(false);
        }
        particleEnabled = false;
        GlobalManager.getInstance().setSelectedBeatmap(beatmapInfo);
        if (beatmapInfo.getBackgroundFilename() != null) {
            try {
                final Texture.Region tex = Config.isSafeBeatmapBg() ?
                        ResourceManager.getInstance().getTexture("menu-background") :
                        ResourceManager.getInstance().loadBackground(beatmapInfo.getBackgroundPath());

                if (tex != null) {
                    float height = tex.getDisplayHeight();
                    height *= Config.getRES_WIDTH()
                            / tex.getDisplayWidth();
                    background = stretchedSprite(tex, 0,
                            (Config.getRES_HEIGHT() - height) / 2, Config
                            .getRES_WIDTH(), height);

                    final Sprite previousBackground = lastBackground;
                    final Sprite nextBackground = background;
                    Execution.updateThread(() -> {
                        scene.add(0, nextBackground);
                        previousBackground.setAlpha(1);
                        TransformsKt.fadeTo(previousBackground, 0, 1.5f).after(Component::removeSelf);
                    });
                    lastBackground = background;
                }
            } catch (Exception e) {
                Debug.e(e.toString());
                lastBackground.setAlpha(0);
            }
        } else {
            lastBackground.setAlpha(0);
        }

        if (reloadMusic) {
            if (GlobalManager.getInstance().getSongService() != null) {
                GlobalManager.getInstance().getSongService().preLoad(beatmapInfo.getAudioPath());
                musicStarted = false;
            } else {
                Log.w("nullpoint", "GlobalManager.getInstance().getSongService() is null while reload music (MainScene.loadTimeingPoints)");
            }
        }

        Arrays.fill(peakLevel, 0f);
        Arrays.fill(peakDownRate, 1f);
        Arrays.fill(peakAlpha, 0f);

        try {
            var beatmap = BeatmapCache.getBeatmap(beatmapInfo, false);

            var timingControlPoints = new LinkedList<>(beatmap.getControlPoints().timing.controlPoints);
            var effectControlPoints = new LinkedList<>(beatmap.getControlPoints().effect.controlPoints);

            // Getting the first timing point is not always accurate - case in point is when the music is not reloaded.
            int position = GlobalManager.getInstance().getSongService() != null ?
                    GlobalManager.getInstance().getSongService().getPosition() : 0;

            TimingControlPoint currentTimingPoint = null;
            EffectControlPoint currentEffectPoint = null;

            while (!timingControlPoints.isEmpty() && position > timingControlPoints.peek().time) {
                currentTimingPoint = timingControlPoints.pop();
            }

            while (!effectControlPoints.isEmpty() && position > effectControlPoints.peek().time) {
                currentEffectPoint = effectControlPoints.pop();
            }

            if (currentTimingPoint == null) {
                currentTimingPoint = beatmap.getControlPoints().timing.defaultControlPoint;
            }

            if (currentEffectPoint == null) {
                currentEffectPoint = beatmap.getControlPoints().effect.defaultControlPoint;
            }

            this.timingControlPoints = timingControlPoints;
            this.effectControlPoints = effectControlPoints;
            this.currentTimingPoint = currentTimingPoint;
            this.currentEffectPoint = currentEffectPoint;

            bpmLength = currentTimingPoint.msPerBeat;
            beatPassTime = (position - currentTimingPoint.time) % bpmLength;
        } catch (IOException | IllegalArgumentException e) {
            Debug.e("Failed to load beatmap for timing points: " + e);
        }
    }

    public void showExitDialog() {
        if (isOnExitAnim) {
            return;
        }

        var exitDialog = new ConfirmDialog();
        exitDialog.setTitle("Exit");
        exitDialog.setText(context.getString(com.osudroid.resources.R.string.dialog_exit_message));
        exitDialog.setOnConfirm(() -> {
            exit();
            return kotlin.Unit.INSTANCE;
        });
        exitDialog.show();
    }

    public void exit() {
        if (isOnExitAnim) {
            return;
        }
        isOnExitAnim = true;

        Execution.updateThread(menu::detachButtons);

        //ResourceManager.getInstance().loadSound("seeya", "sfx/seeya.wav", false).play();
        //Allow customize Seeya Sounds from Skins
        BassSoundProvider exitsound = ResourceManager.getInstance().getSound("seeya");
        if (exitsound != null) {
            exitsound.play();
        }

        Execution.updateThread(() -> {
            Box bg = new Box();
            bg.setSize(Config.getRES_WIDTH(), Config.getRES_HEIGHT());
            ComponentExtensions.setColor(bg, 0, 0, 0, 0);
            TransformsKt.fadeTo(bg, 1, 3.0f);
            scene.plusAssign(bg);

            for (Sprite sprite : new Sprite[]{logo, logoOverlay}) {
                TransformsKt.clearTransforms(sprite);
                sprite.setRotationZ(0f);
                sprite.setScale(1f);
                GameTransforms.beginSequence(sprite, sequence -> sequence
                        .rotateTo(-15, 3.0f)
                        .scaleTo(0.8f, 3.0f));
            }
        });

        if (GlobalManager.getInstance().getSongService() != null) {
            GlobalManager.getInstance().getSongService().stop();
        }

        ScheduledExecutorService taskPool = Executors.newScheduledThreadPool(1);
        taskPool.schedule(new TimerTask() {
            @Override
            public void run() {
                GlobalManager.getInstance().getMainActivity().finish();
            }
        }, 3000, TimeUnit.MILLISECONDS);
    }

    public Scene getScene() {
        return scene;
    }

    /**
     * Moves a component's X from one position to another, as the old engine's move modifier.
     */
    private static void moveX(Component component, float duration, float from, float to, Easing easing) {
        Components.setX(component, from);
        PositionTransforms.positionXTo(component, to, duration, easing);
    }

    private static Sprite stretchedSprite(Texture.Region texture, float x, float y, float width, float height) {
        var sprite = new Sprite(texture);
        sprite.setPosition(x, y);
        Components.setExactSize(sprite, width, height);
        sprite.setScaleType(ScaleType.Stretch);
        return sprite;
    }

    public BeatmapInfo getBeatmapInfo() {
        return beatmapInfo;
    }

    public void setBeatmap(BeatmapInfo beatmapInfo) {

        LibraryManager.findBeatmapSetIndex(beatmapInfo);
        this.beatmapInfo = beatmapInfo;

        loadBeatmapInfo();
        loadTimingPoints(false);
        musicControl(MusicOption.SYNC);
    }

    public void watchReplay(String replayFile) {
        Replay replay = new Replay();

        if (!replay.load(replayFile, false) || replay.replayVersion < 3) {
            return;
        }

        BeatmapInfo beatmap = LibraryManager.findBeatmapByMD5(replay.getMd5());

        if (beatmap == null) {
            return;
        }

        GlobalManager.getInstance().getMainScene().setBeatmap(beatmap);
        StatisticV2 stat = replay.getStat();
        stat.migrateLegacyMods(beatmap.getBeatmapDifficulty());
        stat.calculateModScoreMultiplier(beatmap.getBeatmapDifficulty());

        GlobalManager.getInstance().getSongMenu().select();
        ResourceManager.getInstance().loadBackground(beatmap.getBackgroundPath());
        GlobalManager.getInstance().getSongService().preLoad(beatmap.getAudioPath());
        GlobalManager.getInstance().getSongService().play();

        ScoringScene scorescene = GlobalManager.getInstance().getScoring();
        scorescene.load(stat, null, GlobalManager.getInstance().getSongService(), replayFile, null, beatmap);
        Scenes.setScene(scorescene.getScene());
    }

    public void show() {
        GlobalManager.getInstance().getSongService().setGaming(false);
        Scenes.setScene(getScene());
        if (GlobalManager.getInstance().getSelectedBeatmap() != null) {
            setBeatmap(GlobalManager.getInstance().getSelectedBeatmap());
        }
    }

    public enum MusicOption {PREV, PLAY, PAUSE, STOP, NEXT, SYNC}
}
