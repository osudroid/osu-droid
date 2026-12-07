package ru.nsu.ccfit.zuev.osu;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;


import android.Manifest;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.provider.OpenableColumns;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.os.StatFs;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import android.widget.RelativeLayout.LayoutParams;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.PermissionChecker;
import androidx.preference.PreferenceManager;

import com.edlplan.ui.ActivityOverlay;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.osudroid.BuildSettings;
import com.osudroid.FrameLimiterConfiguration;
import com.osudroid.FrameLimiterMode;
import com.osudroid.beatmaplisting.BeatmapLink;
import com.osudroid.beatmaplisting.BeatmapListing;
import com.osudroid.beatmaps.BeatmapCache;
import com.osudroid.data.DatabaseManager;
import com.osudroid.debug.DebugPlaygroundScene;
import com.osudroid.resources.R;
import com.osudroid.ui.FPSCounter;
import com.osudroid.ui.v2.GameLoaderScene;
import com.osudroid.utils.Execution;
import com.reco1l.andengine.UIEngine;
import com.osudroid.multiplayer.api.LobbyAPI;
import com.osudroid.multiplayer.api.RoomAPI;
import com.osudroid.utils.AccessibilityDetector;
import com.osudroid.beatmaps.DifficultyCalculationManager;
import com.osudroid.multiplayer.Multiplayer;
import com.osudroid.UpdateManager;
import com.osudroid.ui.v2.multi.LobbyScene;

import com.osudroid.ui.v2.modmenu.ModMenu;
import com.osudroid.ui.v2.songselect.SongSelect;
import com.reco1l.osu.ui.MessageDialog;
import com.osudroid.difficulty.BeatmapDifficultyCalculator;
import net.lingala.zip4j.ZipFile;

import org.andengine.engine.Engine;
import org.andengine.engine.camera.Camera;
import org.andengine.engine.camera.SmoothCamera;
import org.andengine.engine.options.ColorDepth;
import org.andengine.engine.options.EngineOptions;
import org.andengine.engine.options.ScreenOrientation;
import org.andengine.engine.options.WakeLockOptions;
import org.andengine.engine.options.resolutionpolicy.RatioResolutionPolicy;
import org.andengine.entity.scene.Scene;
import org.andengine.graphics.debug.RenderStatsOverlay;
import org.andengine.graphics.gles.GlesDebugOptions;
import org.andengine.input.touch.controller.MultiTouch;
import org.andengine.input.touch.controller.MultiTouchController;
import org.andengine.input.touch.TouchEvent;
import org.andengine.graphics.text.FontManager;
import org.andengine.graphics.view.RenderSurfaceView;
import org.andengine.input.sensor.acceleration.AccelerationData;
import org.andengine.input.sensor.acceleration.IAccelerationListener;
import org.andengine.ui.activity.BaseGameActivity;
import org.andengine.util.debug.Debug;

import java.io.File;
import java.io.IOException;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okio.Okio;
import ru.nsu.ccfit.zuev.audio.Status;
import ru.nsu.ccfit.zuev.audio.serviceAudio.SaveServiceObject;
import ru.nsu.ccfit.zuev.audio.serviceAudio.SongService;
import ru.nsu.ccfit.zuev.osu.helper.FileUtils;
import ru.nsu.ccfit.zuev.osu.helper.StringTable;
import ru.nsu.ccfit.zuev.osu.menu.LoadingScreen;
import ru.nsu.ccfit.zuev.osu.menu.SplashScene;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osuplus.BuildConfig;

public class MainActivity extends BaseGameActivity implements
        IAccelerationListener {

    public static String versionName;
    public static SongService songService;
    public ServiceConnection connection;
    private String fileToAdd = null;
    private Uri contentUriToAdd = null;
    private SaveServiceObject saveServiceObject;
    private FirebaseAnalytics analytics;
    private FirebaseCrashlytics crashlytics;
    private boolean willReplay = false;
    private static boolean activityVisible = true;
    private static final ScheduledExecutorService scheduledExecutor = Executors.newSingleThreadScheduledExecutor();
    /**
     * Longest wait for pending texture loads before the splash screen hands over to the menu, and
     * before the game loader starts the game once everything else is ready.
     */
    public static final long TEXTURE_WAIT_TIMEOUT_MS = 5000L;
    private ScheduledFuture<?> logFlushFuture;
    private Display display;
    private DisplayManager.DisplayListener displayListener;
    private float currentRefreshRate = 60;

    /**
     * The frame limiter mode that was last applied to the render surface, or <code>null</code> if none was yet.
     */
    private FrameLimiterMode appliedFrameLimiterMode;

    private float maxRefreshRate = 60;
    private int maxRefreshRateModeId = 0;
    private MessageDialog multiWindowAlert;

    // Multiplayer
    private Uri roomInviteLink;

    // Set to true by MainScene.exit() before calling finish(), so that onDestroy() kills the
    // process after the full Activity lifecycle has run (Firebase, SongService, SharedPrefs, etc.).
    public volatile boolean killOnDestroy = false;

    /** Broadcast action of the GL debug receiver (debug builds only), see {@link #registerDebugGlReceiver()}. */
    private static final String ACTION_DEBUG_GL = "ru.nsu.ccfit.zuev.osuplus.DEBUG_GL";

    private BroadcastReceiver debugGlReceiver;
    /** Held while an activity instance loads the game, see onLoadComplete. */
    private static final Object LOAD_LOCK = new Object();

    static {
        // Once per process, before the engine creates its first GL context.
        GlesDebugOptions.debugOutput = BuildConfig.DEBUG;
    }

    /** Set once an instance of this activity started the game in this process. */
    private static boolean gameStartedInProcess;

    private final AtomicReference<BeatmapLink> pendingBeatmapLink = new AtomicReference<>();
    private volatile boolean startupFinished;

    @Override
    public EngineOptions onCreateEngineOptions() {
        if (!checkPermissions()) {
            // Activity is finishing (redirected to PermissionActivity).
            // Return a minimal valid EngineOptions so BaseGameActivity does not NPE
            // before the Activity is destroyed — the engine will be torn down with the Activity.
            Camera stubCamera = new SmoothCamera(0, 0, 1, 1, 0, 0, 1);
            return new EngineOptions(false, ScreenOrientation.LANDSCAPE_SENSOR,
                    new RatioResolutionPolicy(1, 1), stubCamera);
        }
        gameStartedInProcess = true;

        analytics = FirebaseAnalytics.getInstance(this);
        crashlytics = FirebaseCrashlytics.getInstance();

        // Detect the device's maximum supported OpenGL ES version and report it to Firebase
        // so we can see the GLES capability distribution across users.
        reportGlesVersion();

        Config.loadConfig(this);
        // Fonts rasterize in physical pixels; Config measured the real display width in the same call.
        FontManager.setRasterScale(Config.getRealDisplayWidth() / (float) Math.max(1, Config.getRES_WIDTH()));
        StringTable.setContext(this);
        ToastLogger.init(this);
        initialGameDirectory();
        Multiplayer.initLog();
        //Debug.setDebugLevel(Debug.DebugLevel.NONE);
        OnlineManager.getInstance().init();
        crashlytics.setUserId(Config.getOnlineDeviceID());

        final DisplayMetrics dm = new DisplayMetrics();
        display = getWindowManager().getDefaultDisplay();
        display.getMetrics(dm);
        currentRefreshRate = display.getRefreshRate();

        displayListener = new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {}

            @Override
            public void onDisplayRemoved(int displayId) {}

            @Override
            public void onDisplayChanged(int displayId) {
                if (displayId == display.getDisplayId()) {
                    currentRefreshRate = display.getRefreshRate();

                    // Refresh-rate multiples of the frame limiter and the rate the
                    // render loop runs at depend on the current refresh rate.
                    applyFrameLimiterSetting(Config.getFrameLimiter());
                }
            }
        };

        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(displayListener, null);

        for (var mode : display.getSupportedModes()) {
            if (mode.getRefreshRate() > maxRefreshRate) {
                maxRefreshRate = mode.getRefreshRate();
                maxRefreshRateModeId = mode.getModeId();
            }
        }

        Camera mCamera = new SmoothCamera(0, 0, Config.getRES_WIDTH(),
                Config.getRES_HEIGHT(), 0, 1800, 1);
        final EngineOptions opt = new EngineOptions(true,
                ScreenOrientation.LANDSCAPE_SENSOR, new RatioResolutionPolicy(
                Config.getRES_WIDTH(), Config.getRES_HEIGHT()),
                mCamera);
        opt.setWakeLockOptions(WakeLockOptions.SCREEN_DIM);
        final boolean fullColorDepth = Config.getBoolean("fullColorDepth", true);
        opt.getRenderOptions().setColorDepth(fullColorDepth ? ColorDepth.RGB888 : ColorDepth.RGB565);
        // Dithering hides the banding of 16-bit color; with full color depth there is none to hide.
        opt.getRenderOptions().setDithering(!fullColorDepth);

        GlobalManager.getInstance().setCamera(mCamera);
        return opt;
    }

    @Override
    public Engine onCreateEngine(final EngineOptions pEngineOptions) {
        UIEngine engine = new UIEngine(this, pEngineOptions);

        if (!MultiTouch.isSupported(this)) {
            // Warning player that they will have to single tap forever.
            ToastLogger.showText(StringTable.get(R.string.message_info_multitouch), false);
        }
        engine.setTouchController(new MultiTouchController());

        GlobalManager.getInstance().setEngine(engine);
        return GlobalManager.getInstance().getEngine();
    }

    private void initialGameDirectory() {
        File dir = new File(Config.getBeatmapPath());
        // Creating Osu directory if it doesn't exist
        if (!dir.exists()) {
            if (!dir.mkdirs()) {
                Config.setBeatmapPath(Config.getCorePath() + "Songs/");
                dir = new File(Config.getBeatmapPath());
                if (!(dir.exists() || dir.mkdirs())) {
                    ToastLogger.showText(StringTable.format(
                                    R.string.message_error_createdir, dir.getPath()),
                            true);
                } else {
                    final SharedPreferences prefs = PreferenceManager
                            .getDefaultSharedPreferences(this);
                    final SharedPreferences.Editor editor = prefs.edit();
                    editor.putString("directory", dir.getPath());
                    editor.commit();
                }

            }
            final File nomedia = new File(dir.getParentFile(), ".nomedia");
            try {
                nomedia.createNewFile();
            } catch (final IOException e) {
                Debug.e("LibraryManager: " + e.getMessage(), e);
            }
        }

        final File skinDir = new File(Config.getCorePath() + "/Skin");
        // Creating Osu/Skin directory if it doesn't exist
        if (!skinDir.exists()) {
            skinDir.mkdirs();
        }
    }

    private void initPreferences() {
        final SharedPreferences prefs = PreferenceManager
                .getDefaultSharedPreferences(this);

        if (!prefs.getBoolean("qualitySet", false)) {
            final SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean("qualitySet", true);
            final DisplayMetrics dm = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getMetrics(dm);

            if (dm.densityDpi > DisplayMetrics.DENSITY_MEDIUM) {
                editor.putBoolean("lowtextures", false);
            } else {
                editor.putBoolean("lowtextures", false);
            }
            editor.commit();
        }

        if (!prefs.getBoolean("onlineSet", false)) {

            Editor editor = prefs.edit();
            editor.putBoolean("onlineSet", true);
            editor.commit();
        }
    }

    @Override
    public void onCreateResources(final OnCreateResourcesCallback pOnCreateResourcesCallback) throws Exception {
        if (isFinishing()) {
            pOnCreateResourcesCallback.onCreateResourcesFinished();
            return;
        }
        onLoadResources();
        pOnCreateResourcesCallback.onCreateResourcesFinished();
    }

    private void onLoadResources() {
        ResourceManager.getInstance().Init(mEngine, this);
        ResourceManager.getInstance().loadHighQualityAsset("welcome", "gfx/welcome.png");
        ResourceManager.getInstance().loadHighQualityAsset("loading_start", "gfx/loading.png");

        ResourceManager.getInstance().loadSound("welcome", "sfx/welcome.ogg", false);
        ResourceManager.getInstance().loadSound("welcome_piano", "sfx/welcome_piano.ogg", false);

        // Fonts must be loaded before SplashScene.initialize() so that the Text entities
        // it creates get valid Font references bound to the current engine.
        // These are moved up from their original position later in this method; do NOT load
        // them a second time below.
        ResourceManager.getInstance().loadFont("font", null, 28, Color.WHITE);
        ResourceManager.getInstance().loadFont("smallFont", null, 21, Color.WHITE);
        ResourceManager.getInstance().loadFont("xs", null, 16, Color.WHITE);
        ResourceManager.getInstance().loadFont("torusBoldSmall", "torus-bold.otf", 16, Color.WHITE);
        ResourceManager.getInstance().loadFont("torusBoldSm", "torus-bold.otf", 18, Color.WHITE);
        ResourceManager.getInstance().loadFont("torusBold", "torus-bold.otf", 21, Color.WHITE);
        ResourceManager.getInstance().loadFont("torusBoldLarge", "torus-bold.otf", 28, Color.WHITE);
        ResourceManager.getInstance().loadStrokeFont("strokeFont", null, 36, Color.BLACK, Color.WHITE);

        // Re-initialize SplashScene so its Sprite/Text children are bound to the current
        // engine's VBO manager, TextureManager, and FontManager.  On the very first launch
        // this just creates the entities for the first time (the SplashScene constructor no
        // longer does so).  On subsequent launches within the same process this safely
        // replaces stale GL references with fresh ones.
        SplashScene.INSTANCE.initialize();

        // Setting the scene as fast as we can
        getEngine().setScene(SplashScene.INSTANCE.getScene());

        ResourceManager.getInstance().loadHighQualityAsset("logo", "logo.png");
        ResourceManager.getInstance().loadHighQualityAsset("play", "play.png");
        ResourceManager.getInstance().loadHighQualityAsset("solo", "solo.png");
        ResourceManager.getInstance().loadHighQualityAsset("multi", "multi.png");
        ResourceManager.getInstance().loadHighQualityAsset("back", "back.png");
        ResourceManager.getInstance().loadHighQualityAsset("exit", "exit.png");
        ResourceManager.getInstance().loadHighQualityAsset("beatmap_downloader", "beatmap_downloader.png");
        ResourceManager.getInstance().loadHighQualityAsset("options", "options.png");
        ResourceManager.getInstance().loadHighQualityAsset("offline-avatar", "offline-avatar.png");
        ResourceManager.getInstance().loadHighQualityAsset("star", "gfx/star.png");
        ResourceManager.getInstance().loadHighQualityAsset("fountain-star", "gfx/fountain-star.png");
        ResourceManager.getInstance().loadHighQualityAsset("chat", "chat.png");
        ResourceManager.getInstance().loadHighQualityAsset("team_vs", "team_vs.png");
        ResourceManager.getInstance().loadHighQualityAsset("head_head", "head_head.png");
        ResourceManager.getInstance().loadHighQualityAsset("crown", "crown.png");
        ResourceManager.getInstance().loadHighQualityAsset("missing", "missing.png");
        ResourceManager.getInstance().loadHighQualityAsset("lock", "lock.png");
        ResourceManager.getInstance().loadHighQualityAsset("unlock", "unlock.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_play", "music_play.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_pause", "music_pause.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_stop", "music_stop.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_next", "music_next.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_prev", "music_prev.png");
        ResourceManager.getInstance().loadHighQualityAsset("music_np", "music_np.png");
        ResourceManager.getInstance().loadHighQualityAsset("songselect-top", "songselect-top.png");
        ResourceManager.getInstance().loadHighQualityAsset("back-arrow", "back-arrow.png");
        ResourceManager.getInstance().loadHighQualityAsset("reset", "reset.png");
        ResourceManager.getInstance().loadHighQualityAsset("check", "check.png");
        ResourceManager.getInstance().loadHighQualityAsset("plus", "plus.png");
        ResourceManager.getInstance().loadHighQualityAsset("minus", "minus.png");

        File bg;
        if ((bg = new File(Config.getSkinPath() + "menu-background.png")).exists()
                || (bg = new File(Config.getSkinPath() + "menu-background.jpg")).exists()) {
            ResourceManager.getInstance().loadHighQualityFile("menu-background", bg);
        }
        // ResourceManager.getInstance().loadHighQualityAsset("exit", "exit.png");
        ResourceManager.getInstance().loadSound("heartbeat", "sfx/heartbeat.ogg", false);
        // Note: fonts ("font", "smallFont", "xs", "strokeFont") are loaded earlier in this
        // method, before SplashScene.initialize(), so they are NOT reloaded here.
    }

    @Override
    public void onCreateScene(final OnCreateSceneCallback pOnCreateSceneCallback) throws Exception {
        if (isFinishing()) {
            pOnCreateSceneCallback.onCreateSceneFinished(new Scene());
            return;
        }
        pOnCreateSceneCallback.onCreateSceneFinished(onLoadScene());
    }

    private Scene onLoadScene() {
        if (BuildSettings.DEBUG_PLAYGROUND) {
            return DebugPlaygroundScene.INSTANCE;
        }

        return SplashScene.INSTANCE.getScene();
    }

    @Override
    public void onPopulateScene(final Scene pScene, final OnPopulateSceneCallback pOnPopulateSceneCallback) throws Exception {
        if (isFinishing()) {
            pOnPopulateSceneCallback.onPopulateSceneFinished();
            return;
        }
        onLoadComplete();
        pOnPopulateSceneCallback.onPopulateSceneFinished();
    }

    private void onLoadComplete() {
        Execution.async(() -> {
            // The loads of two activity instances (e.g. one recreated while the other still loads) would run on
            // the same singletons at once, so they run one after the other. One whose activity is already gone is
            // skipped, the newer instance loads anyway.
            synchronized (LOAD_LOCK) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                GlobalManager.getInstance().init();
                com.acivev.VibratorManager.INSTANCE.init(this);
                Execution.updateThread(() -> UIEngine.getCurrent().getOverlay().attachChild(new FPSCounter()));
                analytics.logEvent(FirebaseAnalytics.Event.APP_OPEN, null);
                GlobalManager.getInstance().setLoadingProgress(50);
                checkNewSkins();
                Config.loadSkins();
                DifficultyCalculationManager.checkForOutdatedStarRatings();
                loadBeatmapLibrary();

                SplashScene.INSTANCE.playWelcomeAnimation();

                Execution.delayed(2500, () -> {
                    // Replaced by a newer activity instance in the meantime, which shows the menu itself.
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    UpdateManager.onActivityStart();
                    DatabaseManager.notifyIfResetDueToDowngrade();
                    GlobalManager.getInstance().setInfo("");
                    GlobalManager.getInstance().setLoadingProgress(100);
                    ResourceManager.getInstance().loadFont("font", null, 28, Color.WHITE);

                    // Skin textures prepare their pixels in the background; show the menu once they are on
                    // the GPU, but never let a stuck load keep the splash screen up.
                    try {
                        if (!GlobalManager.getInstance().getEngine().getTextureManager().awaitPendingTextureLoads(TEXTURE_WAIT_TIMEOUT_MS)) {
                            Debug.w("MainActivity: Texture loads still pending after " + TEXTURE_WAIT_TIMEOUT_MS + " ms, showing the menu anyway");
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }

                    // IMPORTANT: RunnableHandler processes queued runnable's in REVERSE (LIFO) order.
                    // Never enqueue a bare setScene() and a follow-up action as two separate
                    // Execution.updateThread() calls, the follow-up would run first (LIFO) and then
                    // setScene would overwrite whatever scene the follow-up set.
                    if (!BuildSettings.DEBUG_PLAYGROUND) {
                        if (willReplay) {
                            final String replayFile = fileToAdd;
                            fileToAdd = null;
                            willReplay = false;
                            Execution.updateThread(() -> {
                                GlobalManager.getInstance().getEngine().setScene(
                                        GlobalManager.getInstance().getMainMenuV2());
                                GlobalManager.getInstance().getMainMenuV2().watchReplay(replayFile);
                            });
                        } else {
                            Execution.updateThread(() -> {
                                GlobalManager.getInstance().getEngine().setScene(
                                        GlobalManager.getInstance().getMainMenuV2());
                                GlobalManager.getInstance().getMainMenuV2().loadBeatmap();
                            });
                        }
                    }
                    initPreferences();
                    availableInternalMemory();
                    applyRefreshRateSetting(Config.isForceMaxRefreshRate());

                    AccessibilityDetector.register(MainActivity.this);

                    logFlushFuture = scheduledExecutor.scheduleAtFixedRate(Multiplayer::flushLog, 0, 5, TimeUnit.SECONDS);

                    if (roomInviteLink != null) {
                        final Uri inviteLink = roomInviteLink;
                        roomInviteLink = null;
                        Multiplayer.connectFromLink(inviteLink);
                    }

                    SongSelect.INSTANCE.loadBeatmaps();
                    startupFinished = true;
                    openPendingBeatmapLink();

                    Execution.updateThread(() -> GlobalManager.getInstance().getMainMenuV2().loadBannerSprite());
                });
            }
        });
    }

    /*
    Accuracy isn't the best, but it's sufficient enough
    to determine whether storage is low or not
     */
    private void availableInternalMemory() {
        DecimalFormat df = new DecimalFormat("#.##");
        df.setRoundingMode(RoundingMode.HALF_EVEN);

        double availableMemory;
        double minMem = 1073741824D; //1 GiB = 1073741824 bytes
        File internal = Environment.getDataDirectory();
        StatFs stat = new StatFs(internal.getPath());
        availableMemory = (double) stat.getAvailableBytes();
        String toastMessage = String.format(StringTable.get(R.string.message_low_storage_space), df.format(availableMemory / minMem));
        if (availableMemory < 0.5 * minMem) { //I set 512MiB as a minimum
            Execution.mainThread(() -> Toast.makeText(this, toastMessage, Toast.LENGTH_LONG).show());
        }
        Debug.i("Free Space: " + df.format(availableMemory / minMem));
    }

    @SuppressLint("ResourceType")
    @Override
    protected void onSetContentView() {
        this.mRenderSurfaceView = new RenderSurfaceView(this);
        this.mRenderSurfaceView.getHolder().setFormat(PixelFormat.RGB_888);
        this.mRenderSurfaceView.setRenderer(this.mEngine, this);

        if (BuildConfig.DEBUG && BuildSettings.DEBUG_FRAME_DELAY_INTERVAL > 0) {
            this.mRenderSurfaceView.setDebugFrameDelay(
                BuildSettings.DEBUG_FRAME_DELAY_INTERVAL,
                BuildSettings.DEBUG_FRAME_DELAY_MS
            );
        }

        applyFrameLimiterSetting(Config.getFrameLimiter());

        RelativeLayout mainLayout = new RelativeLayout(this);
        mainLayout.setBackgroundColor(Color.BLACK);
        mainLayout.addView(mRenderSurfaceView, new LayoutParams(MATCH_PARENT, MATCH_PARENT));

        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setId(View.generateViewId());

        mainLayout.addView(frameLayout, new LayoutParams(MATCH_PARENT, MATCH_PARENT));

        // Adding a dummy View somehow fixes an issue with Android layout system where the layouts
        // in the frame layout (where fragments are attached, see ActivityOverlay) are not properly
        // displayed on the screen.
        mainLayout.addView(new View(this), new LayoutParams(MATCH_PARENT, MATCH_PARENT));

        //if (BuildConfig.DEBUG) {
        //    RenderStatsOverlay.attach(mainLayout);
        //}

        setContentView(mainLayout, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        ActivityOverlay.initial(this, frameLayout.getId());
    }

    public void loadBeatmapLibrary() {
        GlobalManager.getInstance().setInfo("Checking for new maps...");
        if (contentUriToAdd != null) {
            fileToAdd = copyContentUriToCache(contentUriToAdd);
            contentUriToAdd = null;
        }
        final File mainDir = new File(Config.getCorePath());
        final HashSet<String> forceImportedBeatmaps = new HashSet<>();
        if (fileToAdd != null) {
            File file = new File(fileToAdd);
            if (file.getName().toLowerCase().endsWith(".osz")) {
                ToastLogger.showText(
                        StringTable.get(R.string.library_importing),
                        false);

                FileUtils.extractBeatmapset(fileToAdd, Config.getBeatmapPath());
                forceImportedBeatmaps.add(file.getName().substring(0, file.getName().length() - 4)
                        .replaceAll("(?i) \\[no video]$", ""));
                // LibraryManager.INSTANCE.sort();
                fileToAdd = null;
            } else if (file.getName().toLowerCase().endsWith(".osk")) {
                ToastLogger.showText(StringTable.get(R.string.library_skin_importing), false);
                FileUtils.extractZip(fileToAdd, Config.getSkinTopPath());
                fileToAdd = null;
            } else if (file.getName().toLowerCase().endsWith(".odr")) {
                willReplay = true;
            } else {
                fileToAdd = null;
            }
        } else if (mainDir.exists() && mainDir.isDirectory()) {
            File[] filelist = FileUtils.listFiles(mainDir, ".osz");
            final ArrayList<String> beatmaps = new ArrayList<>();
            for (final File file : filelist) {
                try (var zip = new ZipFile(file)) {
                    if (zip.isValidZipFile()) {
                        beatmaps.add(file.getPath());
                    }
                } catch (IOException ignored) {
                }
            }

            File beatmapDir = new File(Config.getBeatmapPath());
            if (beatmapDir.exists()
                    && beatmapDir.isDirectory()) {
                filelist = FileUtils.listFiles(beatmapDir, ".osz");
                for (final File file : filelist) {
                    try (var zip = new ZipFile(file)) {
                        if (zip.isValidZipFile()) {
                            beatmaps.add(file.getPath());
                            forceImportedBeatmaps.add(file.getName().substring(0, file.getName().length() - 4)
                                    .replaceAll("(?i) \\[no video]$", ""));
                        }
                    } catch (IOException ignored) {
                    }
                }
            }

            File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (Config.isSCAN_DOWNLOAD()
                    && downloadDir.exists()
                    && downloadDir.isDirectory()) {
                filelist = FileUtils.listFiles(downloadDir, ".osz");
                for (final File file : filelist) {
                    try (var zip = new ZipFile(file)) {
                        if (zip.isValidZipFile()) {
                            beatmaps.add(file.getPath());
                            forceImportedBeatmaps.add(file.getName().substring(0, file.getName().length() - 4)
                                    .replaceAll("(?i) \\[no video]$", ""));
                        }
                    } catch (IOException ignored) {
                    }
                }
            }

            if (beatmaps.size() > 0) {
                // final boolean deleteOsz = Config.isDELETE_OSZ();
                // Config.setDELETE_OSZ(true);
                ToastLogger.showText(StringTable.format(
                        R.string.library_importing_several,
                        beatmaps.size()), false);
                for (final String beatmap : beatmaps) {
                    FileUtils.extractBeatmapset(beatmap, Config.getBeatmapPath());
                }
                // Config.setDELETE_OSZ(deleteOsz);

                // LibraryManager.INSTANCE.sort();
            }
        }

        LibraryManager.scanDirectory(forceImportedBeatmaps);
        LibraryManager.loadLibrary();
    }

    public void checkNewSkins() {
        GlobalManager.getInstance().setInfo("Checking new skins...");

        final ArrayList<String> skins = new ArrayList<>();

        // Scanning skin directory
        final File skinDir = new File(Config.getSkinTopPath());

        if (skinDir.exists() && skinDir.isDirectory()) {
            final File[] files = FileUtils.listFiles(skinDir, ".osk");

            for (final File file : files) {
                try (var zip = new ZipFile(file)) {
                    if (zip.isValidZipFile()) {
                        skins.add(file.getPath());
                    }
                } catch (IOException ignored) {
                }
            }
        }

        // Scanning download directory
        final File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);

        if (Config.isSCAN_DOWNLOAD()
                && downloadDir.exists()
                && downloadDir.isDirectory()) {
            final File[] files = FileUtils.listFiles(downloadDir, ".osk");

            for (final File file : files) {
                try (var zip = new ZipFile(file)) {
                    if (zip.isValidZipFile()) {
                        skins.add(file.getPath());
                    }
                } catch (IOException ignored) {
                }
            }
        }

        if (skins.size() > 0) {
            ToastLogger.showText(StringTable.format(
                    R.string.library_skin_importing_several,
                    skins.size()), false);

            for (final String skin : skins) {
                if (FileUtils.extractZip(skin, Config.getSkinTopPath())) {
                    String folderName = skin.substring(0, skin.length() - 4);
                    // We have imported the skin!
                    ToastLogger.showText(
                            StringTable.format(R.string.library_imported, folderName),
                            true);
                    Config.addSkin(folderName.substring(folderName.lastIndexOf("/") + 1), skin);
                }
            }
        }
    }

    /**
     * Detects the device's maximum supported OpenGL ES version via
     * {@link ActivityManager#getDeviceConfigurationInfo()} and reports it to Firebase Analytics
     * both as a persistent user property (for audience segmentation) and inside the APP_OPEN
     * event bundle (for per-session inspection).
     *
     * <p>The version string format is {@code "<major>.<minor>"}, e.g. {@code "3.2"} or
     * {@code "3.0"}.  Firebase user-property values are capped at 36 characters, so the short
     * string is well within limits.
     */
    private void reportGlesVersion() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            // Use var so we never need to name the inner class ActivityManager.DeviceConfigurationInfo.
            var configInfo = am.getDeviceConfigurationInfo();

            // reqGlEsVersion encodes the version as (major << 16 | minor).
            // Example: 0x00030002 → OpenGL ES 3.2
            int reqGlEsVersion = configInfo.reqGlEsVersion;
            int glesMajor = reqGlEsVersion >> 16;
            int glesMinor = reqGlEsVersion & 0xFFFF;
            String glesVersionStr = glesMajor + "." + glesMinor;

            // Persist as a user property so the Firebase console can segment audiences
            // by GLES version (e.g. "gles_version = 3.2" vs "3.0").
            analytics.setUserProperty("gles_version", glesVersionStr);

            // Also attach to Crashlytics so crash reports include the GLES capability.
            crashlytics.setCustomKey("gles_version", glesVersionStr);

            Debug.i("Device max GLES version: " + glesVersionStr
                    + " (raw=0x" + Integer.toHexString(reqGlEsVersion) + ")");
        } catch (Exception e) {
            Debug.e("Failed to detect GLES version: " + e.getMessage(), e);
        }
    }

    public FirebaseAnalytics getAnalytics() {
        return analytics;
    }

    public static boolean isActivityVisible() {
        return activityVisible;
    }

    @Override
    protected void onCreate(Bundle pSavedInstanceState) {
        if (gameStartedInProcess) {
            // Singleton scenes still hold resources of the previous instance's engine, so start in a new process.
            // A setting changed right before may not be written yet.
            PreferenceManager.getDefaultSharedPreferences(this).edit().commit();
            startActivity(Intent.makeRestartActivityTask(getComponentName()));
            android.os.Process.killProcess(android.os.Process.myPid());
        }

        // Some components may already start using this class when onCreate is called. An example
        // is when the game is restoring after being killed by system due to low system memory.
        GlobalManager.getInstance().setMainActivity(this);

        super.onCreate(pSavedInstanceState);

        try {
            versionName = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_ACTIVITIES).versionName;
        } catch (Exception ignored) {
        }

        if (this.mEngine == null) {
            return;
        }

        if (BuildConfig.DEBUG) {
            //Toast.makeText(this,"this is debug version",Toast.LENGTH_LONG).show();
            try {
                File d = new File(Environment.getExternalStorageDirectory(), "osu!droid/Log");
                if (!d.exists()) d.mkdirs();
                File f = new File(d, "rawlog.txt");
                if (!f.exists()) f.createNewFile();
                Runtime.getRuntime().exec(new String[]{"logcat", "-f", f.getAbsolutePath()});
            } catch (IOException ignored) {
            }
            registerDebugGlReceiver();
        }
        onBeginBindService();
    }

    /**
     * Debug builds only: lets adb destroy and recreate the GL context and switch the GL debug options,
     * e.g. {@code adb shell am broadcast -a ru.nsu.ccfit.zuev.osuplus.DEBUG_GL --ez recreate true -p <package>}.
     * Extras: {@code recreate}, {@code es30} (simulate ES 3.0) and {@code debugOutput}; changing an
     * option also recreates the context so that it takes effect.
     */
    private void registerDebugGlReceiver() {
        debugGlReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                boolean recreate = intent.getBooleanExtra("recreate", false);

                if (intent.hasExtra("es30")) {
                    GlesDebugOptions.simulateEs30 = intent.getBooleanExtra("es30", false);
                    recreate = true;
                }
                if (intent.hasExtra("debugOutput")) {
                    GlesDebugOptions.debugOutput = intent.getBooleanExtra("debugOutput", false);
                    recreate = true;
                }

                Debug.i("DEBUG_GL: recreate=" + recreate + " simulateEs30=" + GlesDebugOptions.simulateEs30
                        + " debugOutput=" + GlesDebugOptions.debugOutput);

                // Receivers run on the main thread, which is where the view must be paused and resumed.
                if (recreate && mRenderSurfaceView != null) {
                    mRenderSurfaceView.debugRecreateContext();
                }
            }
        };

        IntentFilter filter = new IntentFilter(ACTION_DEBUG_GL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(debugGlReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(debugGlReceiver, filter);
        }
    }

    public void onBeginBindService() {
        if (connection == null && songService == null) {
            connection = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder service) {
                    songService = ((SongService.ReturnBindObject) service).getObject();
                    saveServiceObject = (SaveServiceObject) getApplication();
                    saveServiceObject.setSongService(songService);
                    GlobalManager.getInstance().setSongService(songService);
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {

                }

            };

            bindService(new Intent(MainActivity.this, SongService.class), connection, BIND_AUTO_CREATE);
        }
        GlobalManager.getInstance().setSongService(songService);
        GlobalManager.getInstance().setSaveServiceObject(saveServiceObject);
    }

    @Override
    protected void onNewIntent(final Intent intent) {
        super.onNewIntent(intent);
        // Activity.onNewIntent() does NOT update getIntent() on its own - must be done explicitly,
        // otherwise onStart()'s parseIntent(getIntent()) below would keep seeing the stale intent.
        setIntent(intent);

        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return;
        }

        final Uri data = intent.getData();
        if (data == null) return;

        final var beatmapLink = BeatmapLink.parse(data.toString());

        if (beatmapLink != null || "osu".equalsIgnoreCase(data.getScheme())) {
            // Consume the action so that onStart() does not parse the link again.
            intent.setAction(Intent.ACTION_MAIN);

            // Malformed beatmap links are ignored.
            if (beatmapLink != null) {
                pendingBeatmapLink.set(beatmapLink);

                // Before startup has finished, the link stays pending for the startup operation to consume.
                if (startupFinished) {
                    openPendingBeatmapLink();
                }
            }
            return;
        }

        if (data.toString().startsWith(LobbyAPI.INVITE_HOST)) {
            final var globalManager = GlobalManager.getInstance();

            Execution.updateThread(() -> {
                if (mEngine != null) {
                    var scene = mEngine.getScene();
                    var gameScene = globalManager.getGameScene();

                    // Ensure gameplay is cleaned up before joining the lobby to prevent any potential issues with
                    // lingering game state.
                    if (scene != null && gameScene != null && scene == gameScene.getScene()) {
                        gameScene.quit();
                    }
                }

                Multiplayer.connectFromLink(data);
            });
            return;
        }

        // onNewIntent is only called on an ALREADY-RUNNING instance (warm start / foreground open).
        // The game is fully initialized here, so we can dispatch watchReplay directly without
        // going through the cold-start loadBeatmapLibrary → willReplay path.
        final String scheme = data.getScheme();

        if (ContentResolver.SCHEME_FILE.equals(scheme)) {
            final String path = data.getPath();
            if (path != null) dispatchIncomingFile(path);
        } else if (ContentResolver.SCHEME_CONTENT.equals(scheme)) {
            // Copy asynchronously, content resolver I/O must not block the main thread.
            Execution.async(() -> {
                final String path = copyContentUriToCache(data);
                if (path != null) dispatchIncomingFile(path);
            });
        }
    }

    /**
     * Dispatches an already-resolved local file path coming from an external intent (warm-start
     * path, i.e. onNewIntent). A replay is watched immediately via MainMenuV2, bypassing the
     * slower cold-start loadBeatmapLibrary → willReplay path. Beatmap/skin archives still need
     * that general library-reload flow (extraction, library rescan), so they're routed there.
     */
    private void dispatchIncomingFile(final String path) {
        final String lower = new File(path).getName().toLowerCase();

        if (lower.endsWith(".odr")) {
            final com.osudroid.ui.v2.menu.main.MainMenuV2 menu =
                    GlobalManager.getInstance().getMainMenuV2();
            if (menu != null) {
                Execution.updateThread(() -> menu.watchReplay(path));
            } else {
                // Extremely rare: onNewIntent fired before init() completed.
                // Store for the cold start path to pick up.
                fileToAdd = path;
                willReplay = true;
            }
        } else if (lower.endsWith(".osz") || lower.endsWith(".osk")) {
            fileToAdd = path;
            Execution.async(this::loadBeatmapLibrary);
        }
    }

    @Override
    protected void onStart() {
        parseIntent(getIntent());
        super.onStart();
    }

    private String copyContentUriToCache(Uri uri) {
        String displayName = null;
        String fileName;

        try (var cursor = getContentResolver().query(uri, new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                displayName = cursor.getString(0);
            }
        } catch (IllegalArgumentException | SecurityException e) {
            Debug.e("MainActivity.copyContentUriToCache: cannot query display name: " + e.getMessage(), e);
        }

        if (displayName != null && !displayName.isEmpty()) {
            // Strip any directory components a malicious provider might include.
            fileName = new File(displayName).getName();
        } else {
            String mimeType = null;

            try {
                mimeType = getContentResolver().getType(uri);
            } catch (SecurityException e) {
                Debug.e("MainActivity.copyContentUriToCache: cannot query MIME type: " + e.getMessage(), e);
            }

            String ext;

            if ("application/x-osu-beatmap-archive".equals(mimeType)) {
                ext = ".osz";
            } else if ("application/x-osu-skin-archive".equals(mimeType)) {
                ext = ".osk";
            } else {
                ext = ".zip";
            }

            fileName = "import_" + System.currentTimeMillis() + ext;
        }

        var tempFile = new File(getCacheDir(), fileName);

        try {
            if (!tempFile.getCanonicalPath().startsWith(getCacheDir().getCanonicalPath() + File.separator)) {
                Debug.e("MainActivity.copyContentUriToCache: rejected unsafe display name: " + displayName);
                return null;
            }
        } catch (IOException e) {
            Debug.e("MainActivity.copyContentUriToCache: " + e.getMessage(), e);
            return null;
        }

        try (var in = getContentResolver().openInputStream(uri);
             var sink = Okio.buffer(Okio.sink(tempFile))) {
            if (in == null) {
                ToastLogger.showText(StringTable.get(R.string.import_failed_open_file), false);
                return null;
            }

            sink.writeAll(Okio.source(in));
            return tempFile.getAbsolutePath();
        } catch (IOException | SecurityException e) {
            Debug.e("MainActivity.copyContentUriToCache: " + e.getMessage(), e);
            ToastLogger.showText(StringTable.get(R.string.import_failed_open_file), false);
            return null;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        activityVisible = true;

        // Cancel any previously scheduled flush task before scheduling a new one.
        // Without this, every resume stacks another periodic task that can no longer be cancelled.
        if (logFlushFuture != null && !logFlushFuture.isCancelled()) {
            logFlushFuture.cancel(false);
        }
        logFlushFuture = scheduledExecutor.scheduleAtFixedRate(Multiplayer::flushLog, 0, 5, TimeUnit.SECONDS);

        if (mEngine == null) {
            return;
        }

        if (isInMultiWindowMode()) {
            showMultiModeWindowAlert();
            return;
        }

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene != null && mEngine.getScene() == gameScene.getScene()) {
            mEngine.onReloadResources();
        } else {
            var songService = GlobalManager.getInstance().getSongService();

            if (songService != null && songService.getStatus() == Status.PAUSED) {
                songService.play();
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        activityVisible = false;

        if (logFlushFuture != null && !logFlushFuture.isCancelled()) {
            logFlushFuture.cancel(false);
        }

        Multiplayer.flushLog();

        if (mEngine == null) {
            return;
        }

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene != null && mEngine.getScene() == gameScene.getScene()) {
            if (Multiplayer.isMultiplayer) {
                ToastLogger.showText("You've left the match.", true);

                // The engine is stopped by now, so the quit below only runs once
                // the app is back in the foreground. Leave the round right away
                // so that the server is not left waiting for this player's score.
                gameScene.leaveMultiplayerRound();
                Execution.updateThread(gameScene::quit);
                Multiplayer.log("Player left the match.");
            } else {
                Execution.updateThread(gameScene::pause);
            }
        }

        if (songService != null) {
            songService.pause();
        }
    }

    @Override
    public void onStop() {
        super.onStop();

        if (logFlushFuture != null && !logFlushFuture.isCancelled()) {
            logFlushFuture.cancel(false);
        }

        Multiplayer.flushLog();

        activityVisible = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (debugGlReceiver != null) {
            unregisterReceiver(debugGlReceiver);
            debugGlReceiver = null;
        }

        // Safety net: if the Activity is destroyed while the user is still in a room (e.g.
        // swiped away from the task switcher, or system-killed), teardownSession() may never
        // have been called. Disconnect the socket here so the server knows the client is gone.
        // This is a no-op when the socket is already null (normal exit path).
        RoomAPI.INSTANCE.disconnect();

        Multiplayer.flushLog();

        // displayListener is only assigned when permissions are already granted.
        // Guard against null to avoid a NullPointerException on the very first launch
        // where the activity is finished before the listener is ever set up.
        var listener = displayListener;

        if (listener != null) {
            ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(listener);
        }
        AccessibilityDetector.unregister(this);

        if (killOnDestroy) {
            // The user explicitly exited via the Main Menu.  The full lifecycle has now run:
            // Firebase Analytics and Crashlytics have had a chance to flush/close their
            // sessions, SongService has been unbound, and SharedPreferences writes have been
            // committed.  Killing the process here ensures that all static singletons
            // (SplashScene.INSTANCE, ResourceManager, UIEngine.current, etc.) are fully reset
            // on the next launch, preventing stale GL resource references (black fonts,
            // broken textures) if the user re-launches from the task switcher.
            android.os.Process.killProcess(android.os.Process.myPid());
        }

    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (this.mEngine == null) {
            return;
        }

        if (getEngine() != null && !hasFocus) {
            var gameScene = GlobalManager.getInstance().getGameScene();

            if (gameScene != null && getEngine().getScene() == gameScene.getScene() && !gameScene.isPaused() && !Multiplayer.isMultiplayer) {
                Execution.updateThread(gameScene::pause);
            }

            if (Multiplayer.isConnected()
                    && (getEngine().getScene() == Multiplayer.roomScene
                    || getEngine().getScene() == GlobalManager.getInstance().getSongMenu().getScene())) {
                Execution.async(() -> Execution.runSafe(Multiplayer.roomScene::invalidateStatus));
            }
        }

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode, @NonNull Configuration newConfig) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig);

        if (isInMultiWindowMode) {
            showMultiModeWindowAlert();
        } else {
            hideMultiModeWindowAlert();
        }
    }

    @Override
    public void onAccelerationAccuracyChanged(final AccelerationData arg0) {
        // no-op
    }

    @Override
    public void onAccelerationChanged(final AccelerationData arg0) {
        if (this.mEngine == null) {
            return;
        }
        if (GlobalManager.getInstance().getCamera().getRotation() == 0 && arg0.getY() < -5) {
            GlobalManager.getInstance().getCamera().setRotation(180);
        } else if (GlobalManager.getInstance().getCamera().getRotation() == 180 && arg0.getY() > 5) {
            GlobalManager.getInstance().getCamera().setRotation(0);
        }
    }

    public void reapplyWakeLock() {
        releaseWakeLock();
        acquireWakeLock();
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
        if (this.mEngine == null) {
            return false;
        }

        if (AccessibilityDetector.isIllegalServiceDetected()) {
            return false;
        }

        if (GlobalManager.getInstance().getEngine() == null) {
            return super.onKeyMultiple(keyCode, repeatCount, event);
        }

        var action = event.getAction();

        // See:
        // - https://stackoverflow.com/a/7232186
        // - https://developer.android.com/reference/android/view/KeyEvent#ACTION_MULTIPLE
        // For now, we are only interested in using this for input to support characters that require multiple key
        // presses to be inputted.
        if (action == KeyEvent.ACTION_MULTIPLE && UIEngine.getCurrent().onKeyPress(keyCode, event)) {
            return true;
        }

        return super.onKeyMultiple(keyCode, repeatCount, event);
    }

    @Override
    public boolean onKeyDown(final int keyCode, final KeyEvent event) {
        if (this.mEngine == null) {
            return false;
        }

        if (AccessibilityDetector.isIllegalServiceDetected())
            return false;

        if (GlobalManager.getInstance().getEngine() == null) {
            return super.onKeyDown(keyCode, event);
        }

        if (UIEngine.getCurrent().onKeyPress(keyCode, event)) {
            return true;
        }

        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return super.onKeyDown(keyCode, event);
        }

        Scene currentScene = GlobalManager.getInstance().getEngine().getScene();

        // Back key / menu key handling reaches here only when action == ACTION_DOWN (guarded above).
        if (keyCode == KeyEvent.KEYCODE_BACK && ActivityOverlay.onBackPress()) {
            return true;
        }

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene != null && currentScene == gameScene.getScene() &&
                (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU)) {
            if (gameScene.isPaused()) {
                Execution.updateThread(gameScene::resume);
            } else {
                Execution.updateThread(gameScene::pause);
            }
            return true;
        }

        var scoringScene = GlobalManager.getInstance().getScoring();

        if (scoringScene != null && keyCode == KeyEvent.KEYCODE_BACK && currentScene == scoringScene.getScene()) {
            scoringScene.back();
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_BACK && currentScene == SongSelect.INSTANCE) {
            Execution.updateThread(SongSelect.INSTANCE::onBackPressed);
            return true;
        }

        var songMenu = GlobalManager.getInstance().getSongMenu();

        if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ENTER)
                && songMenu != null && currentScene == songMenu.getScene() && songMenu.getScene().hasChildScene()) {
            var searchBar = songMenu.getSearchBar();

            if (searchBar != null && songMenu.getScene().getChildScene() == searchBar.getScene()) {
                searchBar.hideMenu();
            }

            if (songMenu.getScene().getChildScene() == ModMenu.INSTANCE) {
                ModMenu.INSTANCE.back();
            }

            return true;
        }

        if (songMenu != null && keyCode == KeyEvent.KEYCODE_MENU
                && currentScene == songMenu.getScene() && !songMenu.getScene().hasChildScene()) {
            songMenu.stopScroll(0);
            songMenu.showPropertiesMenu(null);
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_BACK && songMenu != null) {
            if (currentScene == songMenu.getScene()) {
                //SongMenu 界面按返回按钮（系统按钮）
                songMenu.back();
            } else {
                if (currentScene instanceof LoadingScreen.LoadingScene) {
                    return true;
                }

                if (Multiplayer.isMultiplayer) {
                    if (currentScene instanceof LobbyScene lobbyScene) {
                        lobbyScene.back();
                        return true;
                    }

                    if (currentScene == Multiplayer.roomScene) {

                        if (Multiplayer.roomScene.hasChildScene() && Multiplayer.roomScene.getChildScene() == ModMenu.INSTANCE) {
                            ModMenu.INSTANCE.back();
                            return true;
                        }
                        runOnUiThread(Multiplayer.roomScene.getLeaveDialog()::show);
                        return true;
                    }
                }

                if (currentScene instanceof GameLoaderScene loaderScene) {
                    loaderScene.cancel();
                    return true;
                }

                GlobalManager.getInstance().getMainMenuV2().showExitDialog();
            }
            return true;
        }

        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);

        if (level >= TRIM_MEMORY_BACKGROUND) {
            Debug.i("onTrimMemory: Clearing resources (level=" + level + ")");

            Execution.async(() -> {
                BeatmapDifficultyCalculator.clearCache();
                BeatmapCache.clear();
            });
        }
    }

    public void forcedExit() {
        if (GlobalManager.getInstance().getEngine().getScene() == GlobalManager.getInstance().getGameScene().getScene()) {
            GlobalManager.getInstance().getGameScene().quit();
        }
        var mainMenuV2 = GlobalManager.getInstance().getMainMenuV2();
        if (mainMenuV2 != null) {
            mainMenuV2.exit();
        } else {
            finish();
        }
    }

    public long getVersionCode() {
        long versionCode = 0;
        try {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(
                    getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                versionCode = packageInfo.getLongVersionCode();
            } else {
                versionCode = packageInfo.versionCode;
            }
        } catch (PackageManager.NameNotFoundException e) {
            Debug.e("PackageManager: " + e.getMessage(), e);
        }
        return versionCode;
    }

    public float getRefreshRate() {
        return currentRefreshRate;
    }

    public void applyRefreshRateSetting(boolean enable) {
        runOnUiThread(() -> {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = enable ? maxRefreshRateModeId : 0;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lp.preferMinimalPostProcessing = enable && display.isMinimalPostProcessingSupported();
            }

            getWindow().setAttributes(lp);
        });
    }

    /**
     * Sets whether the render surface measures when frames are presented.
     * <p>
     * This method is thread-safe.
     */
    public void setPresentedFrameTrackingEnabled(boolean enabled) {
        if (mRenderSurfaceView != null) {
            mRenderSurfaceView.setPresentedFrameTrackingEnabled(enabled);
        }
    }

    /**
     * Applies a frame limiter setting to the render surface and the update clock.
     *
     * @param mode The frame limiter mode to apply.
     */
    public void applyFrameLimiterSetting(FrameLimiterMode mode) {
        FrameLimiterConfiguration configuration = FrameLimiterConfiguration.of(mode, currentRefreshRate);

        if (mRenderSurfaceView != null) {
            mRenderSurfaceView.setVSyncEnabled(configuration.getVsync());
            mRenderSurfaceView.setPresentationTimeEnabled(configuration.getPresentationTime());
            mRenderSurfaceView.setChoreographerPacingEnabled(configuration.getChoreographerPacing());
            mRenderSurfaceView.setTargetFrameRate(configuration.getFrameRate());
            mRenderSurfaceView.setPerformanceHintsEnabled(configuration.getPerformanceHints());

            // Only a change of mode invalidates the measurements, not a refresh rate change that re-applies the same one.
            if (appliedFrameLimiterMode != null && appliedFrameLimiterMode != mode) {
                mRenderSurfaceView.resetPresentedFrameTracking();
            }

            appliedFrameLimiterMode = mode;
        }

        if (mEngine != null) {
            mEngine.setReleaseUpdateAfterSwap(configuration.getReleaseUpdateAfterSwap());
        }

        if (mEngine instanceof UIEngine uiEngine) {
            float maximumUpdateHz = configuration.getMaximumUpdateHz();

            // The clock is read on the update thread, so change it there.
            uiEngine.runOnUpdateThread(() -> uiEngine.getClock().setMaximumUpdateHz(maximumUpdateHz));
        }
    }

    private boolean checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                Environment.isExternalStorageManager()) {
            return true;
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
                PermissionChecker.checkCallingOrSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        == PermissionChecker.PERMISSION_GRANTED) {
            return true;
        } else {
            Intent grantPermission = new Intent(this, PermissionActivity.class);
            startActivity(grantPermission);
            overridePendingTransition(ru.nsu.ccfit.zuev.osuplus.R.anim.fast_activity_swap, ru.nsu.ccfit.zuev.osuplus.R.anim.fast_activity_swap);
            finish();
            return false;
        }
    }

    private void showMultiModeWindowAlert() {
        if (multiWindowAlert == null) {
            multiWindowAlert = new MessageDialog()
                .setTitle(getString(R.string.multi_mode_window_alert_title))
                .setMessage(getString(R.string.multi_mode_window_alert_message))
                .setAllowDismiss(false)
                .addButton(getString(R.string.accessibility_detector_exit), (d) -> {
                    finish();
                    return null;
                });
        }

        multiWindowAlert.show();
    }

    private void hideMultiModeWindowAlert() {
        if (multiWindowAlert != null) {
            multiWindowAlert.dismiss();
        }
    }

    private void openPendingBeatmapLink() {
        Execution.updateThread(() -> {
            var link = pendingBeatmapLink.getAndSet(null);

            if (link == null) {
                return;
            }

            if (mEngine != null) {
                var scene = mEngine.getScene();
                var gameScene = GlobalManager.getInstance().getGameScene();

                if (scene instanceof GameLoaderScene
                        || (scene != null && gameScene != null && scene == gameScene.getScene())) {
                    ToastLogger.showText("Beatmap links cannot be opened during gameplay.", true);
                    return;
                }
            }

            new BeatmapListing(link).show();
        });
    }

    private boolean isBeatmapLinkIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return false;
        }

        Uri data = intent.getData();
        return data != null && BeatmapLink.parse(data.toString()) != null;
    }

    /**
     * Parses an incoming intent and stores whatever it carries (invite link,
     * beatmap link or file to import).
     *
     * @return Whether the intent carried something to handle. Malformed
     * {@code osu://} links carry nothing and are ignored.
     */
    private boolean parseIntent(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
            Uri data = intent.getData();

            if (data != null) {
                var beatmapLink = BeatmapLink.parse(data.toString());

                if (beatmapLink != null) {
                    pendingBeatmapLink.set(beatmapLink);
                } else if (data.toString().startsWith(LobbyAPI.INVITE_HOST)) {
                    roomInviteLink = data;
                } else if ("osu".equalsIgnoreCase(data.getScheme())) {
                    // Malformed beatmap link
                    // Ignore it, but consume the action so it isn't handled again.
                    intent.setAction(Intent.ACTION_MAIN);
                    return false;
                } else {
                    String scheme = data.getScheme();
                    if (ContentResolver.SCHEME_FILE.equals(scheme)) {
                        fileToAdd = data.getPath();
                    } else if (ContentResolver.SCHEME_CONTENT.equals(scheme)) {
                        contentUriToAdd = data;
                    }
                }

                // Consume the action so it doesn't get repeatedly processed
                // on subsequent onStart() or onResume() triggers.
                intent.setAction(Intent.ACTION_MAIN);
                return true;
            }
        }

        return false;
    }
}
