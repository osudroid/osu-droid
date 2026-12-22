package ru.nsu.ccfit.zuev.osu;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Intent;
import android.provider.OpenableColumns;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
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
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.PermissionChecker;
import androidx.preference.PreferenceManager;

import com.edlplan.ui.ActivityOverlay;
import com.google.firebase.analytics.FirebaseAnalytics;
import com.google.firebase.crashlytics.FirebaseCrashlytics;
import com.osudroid.BuildSettings;
import com.osudroid.FrameLimiterMode;
import com.osudroid.beatmaplisting.BeatmapArchiveImporter;
import com.osudroid.beatmaplisting.BeatmapLink;
import com.osudroid.beatmaplisting.BeatmapListing;
import com.osudroid.beatmaps.BeatmapCache;
import com.osudroid.data.DatabaseManager;
import com.osudroid.debug.DebugPlaygroundScene;
import com.osudroid.resources.R;
import com.osudroid.ui.ChildScenes;
import com.osudroid.ui.v2.GameLoaderScene;
import com.osudroid.utils.Execution;
import com.osudroid.multiplayer.api.LobbyAPI;
import com.osudroid.utils.AccessibilityDetector;
import com.osudroid.beatmaps.DifficultyCalculationManager;
import com.osudroid.multiplayer.Multiplayer;
import com.osudroid.UpdateManager;
import com.osudroid.ui.v2.multi.LobbyScene;

import com.osudroid.ui.v2.modmenu.ModMenu;
import com.reco1l.osu.ui.MessageDialog;
import com.osudroid.difficulty.BeatmapDifficultyCalculator;
import net.lingala.zip4j.ZipFile;

import com.reco1l.verktex.BuiltIn;
import com.reco1l.verktex.Logger;
import com.reco1l.verktex.Verktex;
import com.reco1l.verktex.VerktexOptions;
import com.reco1l.verktex.android.AndroidGameHost;
import com.reco1l.verktex.data.Vec2;
import com.reco1l.verktex.graphics.FrameSync;
import com.reco1l.verktex.input.KeyboardEvent;
import com.reco1l.verktex.settings.Settings;
import com.reco1l.verktex.settings.VerktexSettings;
import com.reco1l.verktex.ui.Scene;

import kotlin.jvm.functions.Function0;
import kotlin.Unit;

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

public class MainActivity extends AndroidGameHost {

    private static final String TAG = "MainActivity";

    /**
     * How many pixels of the reference resolution a density independent pixel is worth.
     */
    private static final float REFERENCE_PIXELS_PER_DIP = 1.75f;

    public static String versionName;
    public static SongService songService;
    public ServiceConnection connection;
    private String fileToAdd = null;
    private Uri contentUriToAdd = null;
    private SaveServiceObject saveServiceObject;
    private FirebaseAnalytics analytics;
    private FirebaseCrashlytics crashlytics;
    /** Held while an activity instance loads the game, see onLoadComplete. */
    private static final Object LOAD_LOCK = new Object();
    private boolean willReplay = false;
    private static boolean activityVisible = true;
    private static final ScheduledExecutorService scheduledExecutor = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> logFlushFuture;
    private Display display;
    private DisplayManager.DisplayListener displayListener;

    private float currentRefreshRate = 60;

    /**
     * Whether the game has the storage permissions it needs, checked as the activity is created. Without them the
     * activity finishes and the game isn't loaded.
     */
    private boolean permissionsGranted;

    private float maxRefreshRate = 60;
    private int maxRefreshRateModeId = 0;
    private MessageDialog multiWindowAlert;

    // Multiplayer
    private Uri roomInviteLink;

    private final AtomicReference<BeatmapLink> pendingBeatmapLink = new AtomicReference<>();
    private volatile boolean startupFinished;

    /**
     * Prepares what the game needs before the engine is initialized: configuration, folders and online services.
     *
     * @return Whether the game can be loaded, false when the activity finishes to ask for permissions.
     */
    private boolean loadEngine() {
        if (!checkPermissions()) {
            return false;
        }
        analytics = FirebaseAnalytics.getInstance(this);
        crashlytics = FirebaseCrashlytics.getInstance();

        // Detect the device's maximum supported OpenGL ES version and report it to Firebase
        // so we can see the GLES capability distribution across users.
        reportGlesVersion();

        Config.loadConfig(this);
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

                    // Refresh-rate multiples of the frame limiter depend on the current refresh rate.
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

        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN_MULTITOUCH)) {
            // Warning player that they will have to single tap forever.
            ToastLogger.showText(StringTable.get(R.string.message_info_multitouch), false);
        }

        applyFrameLimiterSetting(Config.getFrameLimiter());
        return true;
    }

    /**
     * The game is laid out in the resolution {@link Config} computes from the screen's ratio, scaled to fit the
     * screen, as AndEngine's camera with its ratio resolution policy did.
     */
    @NonNull
    @Override
    public VerktexOptions getOptions() {
        return new VerktexOptions(
            true,
            com.reco1l.verktex.data.DimensionKt.getDip(64f),
            null,
            null,
            permissionsGranted ? new Vec2(Config.getRES_WIDTH(), Config.getRES_HEIGHT()) : null
        );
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
                Logger.e(TAG, "LibraryManager: " + e.getMessage(), e);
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
    public void onEngineInitialized() {
        if (!permissionsGranted) {
            return;
        }

        // The game's text is drawn in the platform's font, as AndEngine's fonts were made from the default typeface.
        BuiltIn.Fonts.INSTANCE.setDefault(BuiltIn.Fonts.INSTANCE.getSystem());

        // Verktex's controls are sized in density independent pixels, while everything of the game is in the pixels of
        // its reference resolution: a dip is worth the same number of those on every display, which gives the controls
        // the size upstream's had (a 40 dip button is 70 pixels tall).
        Verktex.INSTANCE.setUiScale(REFERENCE_PIXELS_PER_DIP / getResources().getDisplayMetrics().density);

        ResourceManager.getInstance().Init(this);
        ResourceManager.getInstance().loadHighQualityAsset("welcome", "gfx/welcome.png");
        ResourceManager.getInstance().loadHighQualityAsset("loading_start", "gfx/loading.png");

        ResourceManager.getInstance().loadSound("welcome", "sfx/welcome.ogg", false);
        ResourceManager.getInstance().loadSound("welcome_piano", "sfx/welcome_piano.ogg", false);

        // Setting the scene as fast as we can
        Verktex.resetScenes(BuildSettings.DEBUG_PLAYGROUND ? DebugPlaygroundScene.INSTANCE : SplashScene.INSTANCE.getScene());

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
        ResourceManager.getInstance().loadFont("font", null, 28, com.reco1l.verktex.data.Colors.INSTANCE.getWhite());
        ResourceManager.getInstance().loadFont("smallFont", null, 21, com.reco1l.verktex.data.Colors.INSTANCE.getWhite());
        ResourceManager.getInstance().loadFont("xs", null, 16, com.reco1l.verktex.data.Colors.INSTANCE.getWhite());
        ResourceManager.getInstance().loadStrokeFont("strokeFont", null, 36, com.reco1l.verktex.data.Colors.INSTANCE.getBlack(), com.reco1l.verktex.data.Colors.INSTANCE.getWhite());

        ResourceManager.getInstance().loadSound("heartbeat", "sfx/heartbeat.ogg", false);
    }

    @Override
    public void onEngineStarted() {
        if (!permissionsGranted) {
            return;
        }

        Execution.async(() -> {
            // The loads of two activity instances (e.g. one recreated while the other still loads) would run on
            // the same singletons at once, so they run one after the other. One whose activity is already gone is
            // skipped, the newer instance loads anyway.
            synchronized (LOAD_LOCK) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                GlobalManager.getInstance().init();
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
                    ResourceManager.getInstance().loadFont("font", null, 28, com.reco1l.verktex.data.Colors.INSTANCE.getWhite());

                    if (!BuildSettings.DEBUG_PLAYGROUND) {
                        Verktex.replaceScene(GlobalManager.getInstance().getMainScene().getScene());
                    }

                    GlobalManager.getInstance().getMainScene().loadBeatmap();
                    initPreferences();
                    availableInternalMemory();
                    applyRefreshRateSetting(Config.isForceMaxRefreshRate());

                    AccessibilityDetector.register(MainActivity.this);

                    logFlushFuture = scheduledExecutor.scheduleAtFixedRate(Multiplayer::flushLog, 0, 5, TimeUnit.SECONDS);

                    if (roomInviteLink != null) {
                        final Uri inviteLink = roomInviteLink;
                        roomInviteLink = null;
                        Multiplayer.connectFromLink(inviteLink);
                    } else if (willReplay) {
                        GlobalManager.getInstance().getMainScene().watchReplay(fileToAdd);
                        fileToAdd = null;
                        willReplay = false;
                    }

                    startupFinished = true;
                    openPendingBeatmapLink();

                    GlobalManager.getInstance().getMainScene().loadBannerSprite();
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
        Logger.i(TAG, "Free Space: " + df.format(availableMemory / minMem));
    }

    /**
     * Adds the container of the fragments over the engine's view, see {@link ActivityOverlay}.
     */
    private void addFragmentContainer() {
        FrameLayout frameLayout = new FrameLayout(this);
        frameLayout.setId(View.generateViewId());

        addContentView(frameLayout, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));

        // Adding a dummy View somehow fixes an issue with Android layout system where the layouts
        // in the frame layout (where fragments are attached, see ActivityOverlay) are not properly
        // displayed on the screen.
        addContentView(new View(this), new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));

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

                BeatmapArchiveImporter.extract(file, Config.getBeatmapPath());
                forceImportedBeatmaps.add(BeatmapArchiveImporter.getFolderName(file));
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
                            forceImportedBeatmaps.add(BeatmapArchiveImporter.getFolderName(file));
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
                            forceImportedBeatmaps.add(BeatmapArchiveImporter.getFolderName(file));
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
                    BeatmapArchiveImporter.extract(new File(beatmap), Config.getBeatmapPath());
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

            Logger.i(TAG, "Device max GLES version: " + glesVersionStr
                    + " (raw=0x" + Integer.toHexString(reqGlEsVersion) + ")");
        } catch (Exception e) {
            Logger.e(TAG, "Failed to detect GLES version: " + e.getMessage(), e);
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
        // Some components may already start using this class when onCreate is called. An example
        // is when the game is restoring after being killed by system due to low system memory.
        GlobalManager.getInstance().setMainActivity(this);

        // The configuration is loaded before the engine starts, which reads the game's resolution from it.
        permissionsGranted = loadEngine();

        super.onCreate(pSavedInstanceState);

        try {
            versionName = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_ACTIVITIES).versionName;
        } catch (Exception ignored) {
        }

        if (!permissionsGranted) {
            return;
        }

        addFragmentContainer();

        if (BuildConfig.DEBUG) {
            //Toast.makeText(this,"this is debug version",Toast.LENGTH_LONG).show();
            try {
                File d = new File(Environment.getExternalStorageDirectory(), "osu!droid/Log");
                if (!d.exists()) d.mkdirs();
                File f = new File(d, "rawlog.txt");
                if (!f.exists()) f.createNewFile();
                Runtime.getRuntime().exec("logcat -f " + (f.getAbsolutePath()));
            } catch (IOException ignored) {
            }
        }
        onBeginBindService();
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
            Logger.e(TAG, "copyContentUriToCache: cannot query display name: " + e.getMessage(), e);
        }

        if (displayName != null && !displayName.isEmpty()) {
            // Strip any directory components a malicious provider might include.
            fileName = new File(displayName).getName();
        } else {
            String mimeType = null;

            try {
                mimeType = getContentResolver().getType(uri);
            } catch (SecurityException e) {
                Logger.e(TAG, "copyContentUriToCache: cannot query MIME type: " + e.getMessage(), e);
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
                Logger.e(TAG, "copyContentUriToCache: rejected unsafe display name: " + displayName);
                return null;
            }
        } catch (IOException e) {
            Logger.e(TAG, "copyContentUriToCache: " + e.getMessage(), e);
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
            Logger.e(TAG, "copyContentUriToCache: " + e.getMessage(), e);
            ToastLogger.showText(StringTable.get(R.string.import_failed_open_file), false);
            return null;
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);

        // Determined before parsing, as parsing consumes the intent.
        boolean isBeatmapLink = isBeatmapLinkIntent(intent);

        if (parseIntent(intent)) {
            var globalManager = GlobalManager.getInstance();

            if (roomInviteLink != null) {
                Execution.updateThread(() -> {
                    if (permissionsGranted) {
                        var scene = Verktex.getScene();
                        var gameScene = globalManager.getGameScene();

                        // Ensure gameplay is cleaned up before joining the lobby to prevent any potential issues with
                        // lingering game state.
                        if (scene != null && gameScene != null && scene == gameScene.getScene()) {
                            gameScene.quit();
                        }
                    }

                    Multiplayer.connectFromLink(roomInviteLink);
                    roomInviteLink = null;
                });

                return;
            }

            if (isBeatmapLink) {
                // Before startup has finished, the link stays pending for the startup operation to consume.
                if (startupFinished) {
                    openPendingBeatmapLink();
                }

                return;
            }

            Execution.async(() -> {
                loadBeatmapLibrary();

                var roomScene = Multiplayer.roomScene;

                if (roomScene != null) {
                    roomScene.onBeatmapLibraryChange();
                }

                if (willReplay && fileToAdd != null) {
                    final String replayFile = fileToAdd;

                    Execution.updateThread(() -> {
                        globalManager.getMainScene().watchReplay(replayFile);
                        fileToAdd = null;
                        willReplay = false;
                    });
                }
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        activityVisible = true;

        logFlushFuture = scheduledExecutor.scheduleAtFixedRate(Multiplayer::flushLog, 0, 5, TimeUnit.SECONDS);

        if (!permissionsGranted) {
            return;
        }

        if (isInMultiWindowMode()) {
            showMultiModeWindowAlert();
            return;
        }

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene == null || Verktex.getScene() != gameScene.getScene()) {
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

        if (!permissionsGranted) {
            return;
        }

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene != null && Verktex.getScene() == gameScene.getScene()) {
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

        Multiplayer.flushLog();
        AccessibilityDetector.unregister(this);

        var listener = displayListener;

        if (listener != null) {
            ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(listener);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!permissionsGranted) {
            return;
        }

        if (!hasFocus) {
            Execution.updateThread(() -> {
                var scene = Verktex.getScene();
                var gameScene = GlobalManager.getInstance().getGameScene();

                if (gameScene != null && scene == gameScene.getScene() && !gameScene.isPaused() && !Multiplayer.isMultiplayer) {
                    gameScene.pause();
                }

                if (Multiplayer.isConnected()
                        && (scene == Multiplayer.roomScene
                        || scene == GlobalManager.getInstance().getSongMenu().getScene())) {
                    Execution.async(() -> Execution.runSafe(Multiplayer.roomScene::invalidateStatus));
                }
            });
        }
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
    public boolean onKeyDown(final int keyCode, final KeyEvent event) {
        if (!permissionsGranted) {
            return false;
        }

        if (AccessibilityDetector.isIllegalServiceDetected())
            return false;

        // The fragments are shown over the game, so they get the back press first.
        if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK && ActivityOverlay.onBackPress()) {
            return true;
        }

        // The engine gives the key to its components first (as UIEngine.onKeyPress did), and what none of them
        // consumes to unconsumedKeyAction.
        return super.onKeyDown(keyCode, event);
    }

    /**
     * What a key does when no component of the engine consumed it, run on the update thread.
     */
    @Override
    protected Function0<Unit> unconsumedKeyAction(@NonNull KeyboardEvent.Action action, int keyCode) {
        if (action != KeyboardEvent.Action.Down) {
            return null;
        }

        return () -> {
            onUnconsumedKeyDown(keyCode);
            return Unit.INSTANCE;
        };
    }

    private void onUnconsumedKeyDown(final int keyCode) {
        Scene currentScene = Verktex.getScene();

        var gameScene = GlobalManager.getInstance().getGameScene();

        if (gameScene != null && currentScene == gameScene.getScene() &&
                (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_MENU)) {
            if (gameScene.isPaused()) {
                gameScene.resume();
            } else {
                gameScene.pause();
            }
            return;
        }

        var scoringScene = GlobalManager.getInstance().getScoring();

        if (scoringScene != null && keyCode == KeyEvent.KEYCODE_BACK && currentScene == scoringScene.getScene()) {
            scoringScene.back();
            return;
        }

        var songMenu = GlobalManager.getInstance().getSongMenu();

        if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ENTER)
                && songMenu != null && currentScene == songMenu.getScene() && ChildScenes.hasChildScene(songMenu.getScene())) {
            var searchBar = songMenu.getSearchBar();
            var childScene = ChildScenes.getChildScene(songMenu.getScene());

            if (searchBar != null && childScene == searchBar.getScene()) {
                runOnUiThread(searchBar::hideMenu);
            }

            if (childScene == ModMenu.INSTANCE) {
                ModMenu.INSTANCE.back();
            }

            return;
        }

        if (songMenu != null && keyCode == KeyEvent.KEYCODE_MENU
                && currentScene == songMenu.getScene() && !ChildScenes.hasChildScene(songMenu.getScene())) {
            songMenu.stopScroll(0);
            songMenu.showPropertiesMenu(null);
            return;
        }

        if (keyCode == KeyEvent.KEYCODE_BACK && songMenu != null) {
            if (currentScene == songMenu.getScene()) {
                //SongMenu 界面按返回按钮（系统按钮）
                songMenu.back();
            } else {
                if (currentScene instanceof LoadingScreen.LoadingScene) {
                    return;
                }

                if (Multiplayer.isMultiplayer) {
                    if (currentScene instanceof LobbyScene lobbyScene) {
                        lobbyScene.back();
                        return;
                    }

                    if (currentScene == Multiplayer.roomScene) {

                        if (ChildScenes.getChildScene(Multiplayer.roomScene) == ModMenu.INSTANCE) {
                            ModMenu.INSTANCE.back();
                            return;
                        }
                        runOnUiThread(Multiplayer.roomScene.getLeaveDialog()::show);
                        return;
                    }
                }

                if (currentScene instanceof GameLoaderScene loaderScene) {
                    loaderScene.cancel();
                    return;
                }

                GlobalManager.getInstance().getMainScene().showExitDialog();
            }
            return;
        }

        // Other keys (volume, media...) aren't the game's: the system already handled them.
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);

        if (level >= TRIM_MEMORY_BACKGROUND) {
            Logger.i(TAG, "onTrimMemory: Clearing resources (level=" + level + ")");

            Execution.async(() -> {
                BeatmapDifficultyCalculator.clearCache();
                BeatmapCache.clear();
            });
        }
    }

    public void forcedExit() {
        if (Verktex.getScene() == GlobalManager.getInstance().getGameScene().getScene()) {
            GlobalManager.getInstance().getGameScene().quit();
        }
        Verktex.replaceScene(GlobalManager.getInstance().getMainScene().getScene());
        GlobalManager.getInstance().getMainScene().exit();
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
            Logger.e(TAG, "PackageManager: " + e.getMessage(), e);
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
     * Stops updating, rendering and all audio until the process ends. The last frame stays on the screen.
     * <p>
     * This method is thread-safe.
     */
    public void freeze() {
        Verktex.freeze();

        // Pausing only the music leaves looping samples such as the slider slide playing.
        SongService.pauseOutput();
    }

    /**
     * Applies a frame limiter setting to the engine, which paces its frames and updates with the matching
     * {@link FrameSync}.
     *
     * @param mode The frame limiter mode to apply.
     */
    public void applyFrameLimiterSetting(FrameLimiterMode mode) {
        FrameSync frameSync = switch (mode) {
            case VSync -> FrameSync.VSync;
            case VSyncLowLatency -> FrameSync.LowLatencyVSync;
            case RefreshRate2x -> FrameSync.Limit2x;
            case RefreshRate4x -> FrameSync.Limit4x;
            case RefreshRate8x -> FrameSync.Limit8x;
            case Unlimited -> FrameSync.Unlimited;
        };

        Settings.set(VerktexSettings.FrameSync, frameSync.name());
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

            {
                var scene = Verktex.getScene();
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
