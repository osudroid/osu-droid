package ru.nsu.ccfit.zuev.osu;

import com.reco1l.verktex.texture.TextureReference;
import static kotlin.collections.ArraysKt.any;
import static kotlin.collections.ArraysKt.filter;
import static kotlin.collections.ArraysKt.joinToString;

import android.content.Context;
import android.util.Log;

import com.osudroid.ui.skinning.StringSkinData;
import com.osudroid.ui.skinning.IniReader;
import com.osudroid.ui.skinning.SkinConverter;
import com.osudroid.ui.GameFont;
import com.osudroid.ui.SkinChanges;
import com.reco1l.verktex.BuiltIn;
import com.reco1l.verktex.Logger;
import com.reco1l.verktex.data.Color4;
import com.reco1l.verktex.data.Colors;
import com.reco1l.verktex.fonts.FontFamily;
import com.reco1l.verktex.fonts.Fonts;
import com.reco1l.verktex.graphics.PixelsSource;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.data.Lookup;
import com.reco1l.verktex.texture.TextureReferenceKt;
import com.reco1l.verktex.texture.TextureStore;
import com.reco1l.verktex.texture.Textures;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import kotlin.text.MatchResult;
import kotlin.text.Regex;
import ru.nsu.ccfit.zuev.audio.BassSoundProvider;
import ru.nsu.ccfit.zuev.osu.helper.FileUtils;
import ru.nsu.ccfit.zuev.osu.helper.MD5Calculator;
import ru.nsu.ccfit.zuev.osu.online.OnlineManager;
import ru.nsu.ccfit.zuev.osuplus.BuildConfig;
import ru.nsu.ccfit.zuev.skins.OsuSkin;
import ru.nsu.ccfit.zuev.skins.SkinJsonReader;
import ru.nsu.ccfit.zuev.skins.BeatmapSkinManager;

public class ResourceManager {
    private static final String TAG = "ResourceManager";

    /**
     * The textures that shouldn't fallback to the default skin if they're not present in the skin folder.
     */
    private static final String[] OPTIONAL_TEXTURES = {
        "scorebar-marker",
        "scorebar-ki",
        "scorebar-kidanger",
        "scorebar-kidanger2",
    };

    /**
     * The textures that can be animated.
     */
    private static final String[] ANIMATABLE_TEXTURES = {
        "followpoint-",
        "hit0-",
        "hit100-",
        "hit100k-",
        "hit300-",
        "hit300g-",
        "hit300k-",
        "hit50-",
        "menu-back-",
        "play-skip-",
        "scorebar-colour-",
        "sliderb",
        "sliderfollowcircle-"
    };

    /**
     * <h2>Explanation</h2>
     * <p>
     * The first capturing group will refer to the texture's base name. The name may contain one or more hyphens/dashes
     * in the name (e.g <code>menu-back</code>), but it should never end with a hyphen/dash.
     * </p>
     * <p>
     * The second capturing group will refer to the frame index. A hyphen/dash may be present before the frame index
     * (e.g., <code>menu-back-0</code> (with hyphen) or <code>sliderb0</code> (without hyphen)).
     * </p>
     */
    private static final Regex ANIMATABLE_TEXTURE_REGEX = new Regex("^(" + joinToString(ANIMATABLE_TEXTURES, "|", "", "", -1, "", null) + ")(\\d+)$");

    private final static ResourceManager mgr = new ResourceManager();

    // These caches are written from background loading threads (e.g. beatmap skin loading during
    // gameplay start, see BeatmapSkinManager) while being read concurrently from the update/GL thread
    // during rendering. Plain HashMaps corrupt under that access pattern, so these must stay synchronized.
    // (Collections.synchronizedMap rather than ConcurrentHashMap because "textures" intentionally stores
    // null values as tombstones, e.g. the "lighting" entry below.)
    private final Map<String, GameFont> fonts = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, Integer> frameCount = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, TextureReference> textures = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, BassSoundProvider> sounds = Collections.synchronizedMap(new HashMap<>());

    private final Map<String, Integer> customFrameCount = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, TextureReference> customTextures = Collections.synchronizedMap(new HashMap<>());
    private final Map<String, BassSoundProvider> customSounds = Collections.synchronizedMap(new HashMap<>());

    /**
     * The store of the skin's textures and of the game's own.
     */
    private final TextureStore skinStore = Textures.INSTANCE.store("skin");

    /**
     * The store of the beatmap's skin textures, emptied with {@link #clearCustomResources()}.
     */
    private final TextureStore beatmapSkinStore = Textures.INSTANCE.store("beatmapSkin");

    /**
     * The references given for each name, which follow the texture it has now: the beatmap skin's while it's enabled, or
     * the skin's.
     */
    private final Map<String, TextureReference> followedTextures = Collections.synchronizedMap(new HashMap<>());

    /**
     * The frames given for each animation, see {@link #getFrames}.
     */
    private final Map<String, Lookup<List<TextureReference>>> followedFrames = Collections.synchronizedMap(new HashMap<>());

    /**
     * Goes up each time a name may have another texture, so the ones followed are looked up again.
     */
    private final AtomicInteger revision = new AtomicInteger();

    /**
     * Whether the background loaded last is the second of the two keys they alternate between: the previous one stays
     * while it's faded out.
     */
    private boolean isSecondBackground = false;

    /**
     * The asset each texture of the game's own was loaded from, by name.
     */
    private final Map<String, String> loadedAssets = Collections.synchronizedMap(new HashMap<>());

    private FontFamily defaultFontFamily;

    private Context context;

    private ResourceManager() {
    }

    public static ResourceManager getInstance() {
        return mgr;
    }

    public void Init(final Context context) {
        this.context = context;

        fonts.clear();
        textures.clear();
        loadedAssets.clear();
        sounds.clear();
        frameCount.clear();

        customSounds.clear();
        customTextures.clear();
        customFrameCount.clear();
    }

    public void loadSkin(String folder) {
        loadFont("smallFont", null, 21, Colors.INSTANCE.getWhite());
        loadFont("middleFont", null, 24, Colors.INSTANCE.getWhite());
        loadFont("bigFont", null, 36, Colors.INSTANCE.getWhite());
        loadFont("font", null, 28, Colors.INSTANCE.getWhite());
        loadStrokeFont("strokeFont", null, 36, Colors.INSTANCE.getBlack(), Colors.INSTANCE.getWhite());
        loadFont("CaptionFont", null, 35, Colors.INSTANCE.getWhite());

        if (!folder.endsWith("/"))
            folder = folder + "/";

        loadCustomSkin(folder);

        loadTexture("defaultapproachcircle", "gfx/approachcircle.png", false);
        loadTexture("ranking_enabled_score", "ranking_enabled_score.png", false);
        loadTexture("ranking_enabled_pp", "ranking_enabled_pp.png", false);
        loadTexture("ranking_disabled", "ranking_disabled.png", false);
        loadTexture("flashlight_cursor", "flashlight_cursor.png", false);

        if (!textures.containsKey("lighting"))
            textures.put("lighting", null);

        // The frame counts are known last.
        onTexturesChanged();
        SkinChanges.notifySkinChanged();
    }

    public void loadCustomSkin(String folder) {

        if (!folder.endsWith("/")) folder += "/";

        File[] skinFiles = null;
        File skinFolder = new File(folder);
        if (!skinFolder.exists()) {
            skinFolder = null;
        } else {
            skinFiles = FileUtils.listFiles(skinFolder);
        }
        if (skinFiles != null) {
            JSONObject skinjson = null;
            File jsonFile = new File(folder, "skin.json");
            if (jsonFile.exists()) {
                try {
                    skinjson = new JSONObject(OsuSkin.readFull(jsonFile));

                    // Backfill any skin.ini derived keys missing
                    var iniFile = new File(folder, "skin.ini");

                    if (iniFile.exists()) {
                        try (var ini = new IniReader(iniFile)) {
                            SkinConverter.mergeMissing(skinjson, SkinConverter.convertToJson(ini));
                        }
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } else {
                var iniFile = new File(folder, "skin.ini");

                if (iniFile.exists()) {
                    GlobalManager.getInstance().setInfo("Reading skin.ini...");

                    try (var ini = new IniReader(iniFile)) {
                        skinjson = SkinConverter.convertToJson(ini);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                    SkinConverter.ensureOptionalTexture(new File(folder, "sliderendcircle.png"));
                    SkinConverter.ensureOptionalTexture(new File(folder, "sliderendcircleoverlay.png"));

                    SkinConverter.ensureTexture(new File(folder, "selection-mods.png"));
                    SkinConverter.ensureTexture(new File(folder, "selection-random.png"));
                    SkinConverter.ensureTexture(new File(folder, "selection-options.png"));

                    skinFiles = FileUtils.listFiles(skinFolder);
                }
            }
            if (skinjson == null) skinjson = new JSONObject();
            SkinJsonReader.getReader().supplyJson(skinjson);
        }
        final Map<String, File> availableFiles = new HashMap<>();
        if (skinFiles != null) {
            for (final File f : skinFiles) {
                if (f.isFile()) {
                    if (f.getName().startsWith("comboburst")
                            && (f.getName().endsWith(".wav") || f.getName().endsWith(".mp3"))) {
                        continue;
                    }
                    if (f.getName().length() < 5) {
                        continue;
                    }
                    if (f.length() == 0) {
                        continue;
                    }
                    final String filename = f.getName().substring(0, f.getName().length() - 4);
                    availableFiles.put(filename, f);
                    //if ((filename.startsWith("hit0") || filename.startsWith("hit50") || filename.startsWith("hit100") || filename.startsWith("hit300"))){
                    //    availableFiles.put(filename + "-0", f);
                    //}

                    if (filename.equals("hitcircle")) {
                        if (!availableFiles.containsKey("sliderstartcircle")) {
                            availableFiles.put("sliderstartcircle", f);
                        }
                        if (!availableFiles.containsKey("sliderendcircle")) {
                            availableFiles.put("sliderendcircle", f);
                        }
                    }
                    if (filename.equals("hitcircleoverlay")) {
                        if (!availableFiles.containsKey("sliderstartcircleoverlay")) {
                            availableFiles.put("sliderstartcircleoverlay", f);
                        }
                        if (!availableFiles.containsKey("sliderendcircleoverlay")) {
                            availableFiles.put("sliderendcircleoverlay", f);
                        }
                    }
                }
            }
        }

        // Removing loaded animatable textures from the previous skin. Usage of toArray() is necessary to avoid ConcurrentModificationException.
        for (var key : textures.keySet().toArray(new String[0])) {
            if (any(ANIMATABLE_TEXTURES, key::startsWith)) {
                unloadTexture(key);
            }
        }

        frameCount.clear();
        customFrameCount.clear();

        try {

            String[] availableAnimatableFilenames = filter(availableFiles.keySet().toArray(new String[0]), f -> any(ANIMATABLE_TEXTURES, f::startsWith)).toArray(new String[0]);

            boolean isDefaultSkin = Objects.equals(folder, Config.getSkinTopPath());

            for (var assetName : Objects.requireNonNull(context.getAssets().list("gfx"))) {

                var textureName = assetName.substring(0, assetName.length() - 4);

                // Animatable textures are managed separately unless they're not present in the skin folder.
                var skip = false;
                for (var animatableTexture : ANIMATABLE_TEXTURES) {
                    if (textureName.startsWith(animatableTexture) && any(availableAnimatableFilenames, f -> f.startsWith(animatableTexture))) {
                        skip = true;
                        break;
                    }
                }
                if (skip) {
                    continue;
                }

                if (availableFiles.containsKey(textureName)) {
                    loadTexture(textureName, Objects.requireNonNull(availableFiles.get(textureName)).getPath(), true);
                } else {
                    if (!isDefaultSkin && any(OPTIONAL_TEXTURES, textureName::startsWith)) {
                        unloadTexture(textureName);
                    } else {
                        loadTexture(textureName, "gfx/" + assetName, false);
                        parseFrameIndex(textureName, false, false);
                    }
                }
            }

            if (availableFiles.containsKey("scorebar-kidanger")) {
                loadTexture("scorebar-kidanger", Objects.requireNonNull(availableFiles.get("scorebar-kidanger")).getPath(), true);
                loadTexture("scorebar-kidanger2", Objects.requireNonNull(availableFiles.get(availableFiles.containsKey("scorebar-kidanger2") ? "scorebar-kidanger2" : "scorebar-kidanger")).getPath(), true);
            } else {
                unloadTexture("scorebar-kidanger");
                unloadTexture("scorebar-kidanger2");
            }

            if (availableFiles.containsKey("comboburst")) {
                loadTexture("comboburst", Objects.requireNonNull(availableFiles.get("comboburst")).getPath(), true);
            } else {
                unloadTexture("comboburst");
            }

            for (int i = 0; i < 10; i++) {
                String textureName = "comboburst-" + i;
                if (availableFiles.containsKey(textureName)) {
                    File file = availableFiles.get(textureName);
                    if (file != null) {
                        loadTexture(textureName, file.getPath(), true);
                    } else {
                        unloadTexture(textureName);
                    }
                } else {
                    unloadTexture(textureName);
                }
            }

            for (var filename : availableAnimatableFilenames) {

                var file = availableFiles.get(filename);
                if (file != null) {
                    loadTexture(filename, file.getPath(), true);
                    parseFrameIndex(filename, false, false);
                } else {
                    unloadTexture(filename);
                }
            }

        } catch (final IOException e) {
            Logger.e(TAG, "Resources: " + e.getMessage(), e);
        }

        try {
            // TODO: buggy?
            for (final String s : Objects.requireNonNull(context.getAssets().list("sfx"))) {
                final String name = s.substring(0, s.length() - 4);
                if (availableFiles.containsKey(name)) {
                    loadSound(name, Objects.requireNonNull(availableFiles.get(name)).getPath(), true);
                } else {
                    loadSound(name, "sfx/" + s, false);
                }
            }
            if (skinFolder != null) {
                loadSound("comboburst", folder + "comboburst.wav", true);
                for (int i = 0; i < 10; i++) {
                    loadSound("comboburst-" + i, folder + "comboburst-" + i + ".wav", true);
                }
            }
        } catch (final IOException e) {
            Logger.e(TAG, "Resources: " + e.getMessage(), e);
        }

        loadTexture("ranking_button", "ranking_button.png", false);
        loadTexture("ranking_enabled_score", "ranking_enabled_score.png", false);
        loadTexture("ranking_enabled_pp", "ranking_enabled_pp.png", false);
        loadTexture("ranking_disabled", "ranking_disabled.png", false);
        loadTexture("selection-approved", "selection-approved.png", false);
        loadTexture("selection-loved", "selection-loved.png", false);
        loadTexture("selection-question", "selection-question.png", false);
        loadTexture("selection-ranked", "selection-ranked.png", false);
        if (!textures.containsKey("lighting"))
            textures.put("lighting", null);
    }

    /**
     * Parses the frame count from the filename and updates the customFrameCount map.
     *
     * @param filename The filename, this shouldn't contain the file extension.
     * @param checkFirstFrameExists Whether to check if the first frame is loaded or not,
     *                              if this is set to true and the first frame is not
     *                              loaded, the frame count will not be parsed.
     * @param isBeatmapSkin Whether the frame is from a beatmap skin or not.
     *
     * @return The frame index parsed from the filename, or -1 if the frame count could not be parsed.
     */
    private int parseFrameIndex(String filename, boolean checkFirstFrameExists, boolean isBeatmapSkin) {

        String textureName = filename;
        int frameIndex = 0;

        MatchResult result = ANIMATABLE_TEXTURE_REGEX.matchEntire(filename);

        // If result is null, the filename does not match the regex pattern.
        if (result != null) {
            List<String> values = result.getGroupValues();

            textureName = values.get(1);
            if (textureName.endsWith("-")) {
                textureName = textureName.substring(0, textureName.length() - 1);
            }

            frameIndex = Integer.parseInt(values.get(2));
        }

        var skinTextures = isBeatmapSkin ? customTextures : textures;
        var skinFrameCount = isBeatmapSkin ? customFrameCount : frameCount;

        if (result == null || checkFirstFrameExists
                && !skinTextures.containsKey(textureName)
                && !skinTextures.containsKey(textureName + "-0")
                && !skinTextures.containsKey(textureName + "0")) {
            skinFrameCount.remove(textureName);
            return -1;
        }

        //noinspection DataFlowIssue
        if (!skinFrameCount.containsKey(textureName) || skinFrameCount.get(textureName) < frameIndex + 1) {
            skinFrameCount.put(textureName, frameIndex + 1);
        }

        if (BuildConfig.DEBUG) {
            Log.v(TAG, "Parsed frame index: " + frameIndex + " from " + filename);
        }

        return frameIndex;
    }

    private FontFamily getDefaultFontFamily() {
        if (defaultFontFamily == null) {
            defaultFontFamily = BuiltIn.Fonts.INSTANCE.getSystem();
        }
        return defaultFontFamily;
    }

    private FontFamily getFontFamily(final String file) {
        if (file == null) {
            return getDefaultFontFamily();
        }
        var family = Fonts.INSTANCE.load(file, "fonts/" + file, true);
        return family != null ? family : getDefaultFontFamily();
    }

    public GameFont loadFont(final String resname, final String file, int size,
                             final com.reco1l.verktex.data.Color3 color) {
        size /= Config.getTextureQuality();
        var font = new GameFont(getFontFamily(file), size, color, null);
        fonts.put(resname, font);
        return font;
    }

    public GameFont loadStrokeFont(final String resname, final String file,
                                   int size, final com.reco1l.verktex.data.Color3 color1,
                                   final com.reco1l.verktex.data.Color3 color2) {
        size /= Config.getTextureQuality();
        float strokeWidth = file == null
                ? (Config.getTextureQuality() == 1 ? 2 : 0.75f)
                : (float) 2 / Config.getTextureQuality();
        var font = new GameFont(getFontFamily(file), size, color1, GameFont.outline(color2.alpha(1f), strokeWidth));
        fonts.put(resname, font);
        return font;
    }

    public GameFont getFont(final String resname) {
        if (!fonts.containsKey(resname)) {
            loadFont(resname, null, 35, Colors.INSTANCE.getWhite());
        }
        return fonts.get(resname);
    }

    /**
     * An opaque black pixel, which the storyboard dims its background with.
     */
    public TextureReference getBlackTexture() {
        var reference = skinStore.get("::black");
        return reference != null ? reference : skinStore.load("::black", new PixelsSource(1, 1, new byte[]{0, 0, 0, (byte) 255}), false, null, 1f);
    }

    public TextureReference loadTexture(final String resname, final String file,
                                      final boolean external) {
        return loadTexture(skinStore, textures, resname, file, external);
    }

    /**
     * Loads the background of a beatmap, or gives the skin's without a file or if it can't be loaded. The one loaded
     * before is kept until the next one is, so it can be faded out.
     */
    public TextureReference loadBackground(final String file) {
        TextureReference reference = null;

        if (file != null) {
            isSecondBackground = !isSecondBackground;
            reference = skinStore.load(isSecondBackground ? "::background2" : "::background1", file, false, null, 1f);
        }

        if (reference != null) {
            textures.put("::background", reference);
        } else if (file != null) {
            textures.put("::background", textures.get("menu-background"));
        } else {
            textures.remove("::background");
        }
        onTexturesChanged();

        return reference != null ? reference : getTexture("menu-background");
    }

    private TextureReference loadTexture(final TextureStore store, final Map<String, TextureReference> map,
                                       final String resname, final String file, final boolean external) {
        TextureReference reference;
        if (external) {
            var texFile = new File(file);
            var isHDTexture = false;

            if (!texFile.exists()) {

                var dotIndex = file.lastIndexOf('.');

                texFile = new File(file.substring(0, dotIndex) + "@2x" + file.substring(dotIndex));
                isHDTexture = texFile.exists();

                if (!isHDTexture) {
                    return null;
                }
            }

            reference = store.load(resname, texFile.getPath(), false, null, isHDTexture ? 2f : 1f);
        } else {
            // The same asset again, e.g. one the last skin didn't have either, isn't read again.
            var loaded = map.get(resname);
            if (loaded != null && loaded.getRegion() != null && file.equals(loadedAssets.get(resname))) {
                return loaded;
            }

            reference = store.load(resname, file, true, null, 1f);
        }

        if (reference == null) {
            forgetIfEmpty(map, resname);
            return null;
        }

        if (map == textures) {
            if (external) {
                loadedAssets.remove(resname);
            } else {
                loadedAssets.put(resname, file);
            }
        }

        map.put(resname, reference);
        onTexturesChanged();
        return reference;
    }

    /**
     * An image too large for the device leaves the reference of its name empty: the name is forgotten, so it gets the
     * game's own texture the next time it's asked for.
     */
    private void forgetIfEmpty(Map<String, TextureReference> map, String name) {
        var reference = map.get(name);

        if (reference != null && reference.getRegion() == null) {
            map.remove(name);
            if (map == textures) {
                loadedAssets.remove(name);
            }
            onTexturesChanged();
        }
    }

    public TextureReference loadHighQualityAsset(final String resname,
                                               final String file) {
        return loadTexture(skinStore, textures, resname, file, false);
    }

    public TextureReference loadHighQualityFile(final String resname, final File file) {
        var reference = skinStore.load(resname, file.getPath(), false, null, 1f);
        if (reference == null) {
            forgetIfEmpty(textures, resname);
            return null;
        }
        loadedAssets.remove(resname);
        textures.put(resname, reference);
        onTexturesChanged();
        return reference;
    }

    public void loadHighQualityFileUnderFolder(File folder) {
        File[] files = FileUtils.listFiles(folder, new String[]{
            ".png", ".jpg", ".bmp"});
        for (File file : files) {
            if (file.isDirectory()) {
                loadHighQualityFileUnderFolder(file);
            } else {
                Log.i("texture", "load: " + file.getPath());
                loadHighQualityFile(file.getPath(), file);
            }
        }
    }

    /**
     * Gets the texture of a font of the skin, see {@link #getTexture}: the font's prefix may change with the skin.
     */
    public TextureReference getTextureWithPrefix(StringSkinData prefix, String name)
    {
        if (findTextureWithPrefix(prefix, name) == null) {
            return null;
        }
        return TextureReferenceKt.lookupTexture(revision::get, () -> findTextureWithPrefix(prefix, name));
    }

    private TextureReference findTextureWithPrefix(StringSkinData prefix, String name) {
        var defaultName = prefix.getDefaultValue() + "-" + name;
        if (BeatmapSkinManager.isSkinEnabled() && customTextures.containsKey(defaultName)) {
            return customTextures.get(defaultName);
        }

        var customName = prefix.getCurrentValue() + "-" + name;

        if (!textures.containsKey(customName)) {
            loadTexture(customName, Config.getSkinPath() + customName.replace("\\", "") + ".png", true);
        }

        if (textures.get(customName) != null) {
            return textures.get(customName);
        }
        return textures.get(defaultName);
    }

    /**
     * Gets a texture by name, or null if there's none. It follows the name: as another skin is loaded, or the beatmap's
     * is enabled or disabled, it's the texture the name has then, or an empty one if it has none.
     */
    public TextureReference getTexture(final String resname) {
        if (findTexture(resname) == null) {
            if (textures.containsKey(resname)) {
                return null;
            }
            Logger.i(TAG, "Loading texture: " + resname);

            if (loadTexture(resname, "gfx/" + resname + ".png", false) == null) {
                return null;
            }
        }
        return followTexture(resname);
    }

    /**
     * The texture a name has now, without loading it: the beatmap skin's while it's enabled, or the skin's.
     */
    private TextureReference findTexture(String name) {
        if (BeatmapSkinManager.isSkinEnabled() && customTextures.containsKey(name)) {
            return customTextures.get(name);
        }
        return textures.get(name);
    }

    private TextureReference followTexture(String name) {
        return followedTextures.computeIfAbsent(name, key -> TextureReferenceKt.lookupTexture(revision::get, () -> findTexture(key)));
    }

    /**
     * To be called when a name may have another texture than before.
     */
    public void onTexturesChanged() {
        revision.incrementAndGet();
    }

    /**
     * Gets the frames of an animation, which follow the skin as {@link #getTexture} does, how many there are included:
     * the textures named {@code name} followed by the frame number (after a hyphen when {@code withHyphen}), or the one
     * named so itself when it isn't animated.
     */
    public Lookup<List<TextureReference>> getFrames(final String name, final boolean withHyphen) {
        return followedFrames.computeIfAbsent(withHyphen ? name + "-" : name, prefix -> new Lookup<>(revision::get, () -> {
            var frames = new ArrayList<TextureReference>();

            for (int i = 0, count = getFrameCount(name); i < count; i++) {
                if (findTexture(prefix + i) != null) {
                    frames.add(followTexture(prefix + i));
                }
            }

            if (frames.isEmpty()) {
                var texture = getTexture(name);
                if (texture != null) {
                    frames.add(texture);
                }
            }
            return frames;
        }));
    }

    public TextureReference getAvatarTextureIfLoaded(final String avatarURL) {
        var reference = getTextureIfLoaded(MD5Calculator.getStringMD5(avatarURL));

        if (reference == null) {
            reference = getTextureIfLoaded(MD5Calculator.getStringMD5(OnlineManager.defaultAvatarURL));
        }

        return reference;
    }

    public TextureReference getProfileBannerTextureIfLoaded(final String bannerURL) {
        if (bannerURL == null || bannerURL.length() == 0) {
            return null;
        }

        return getTextureIfLoaded(MD5Calculator.getStringMD5(bannerURL));
    }

    /**
     * Gets a texture as {@link #getTexture} does, but only if it was loaded already.
     */
    public TextureReference getTextureIfLoaded(final String resname) {
        return textures.get(resname) != null ? followTexture(resname) : null;
    }

    public boolean isTextureLoaded(final String resname) {
        return textures.containsKey(resname);
    }

    public BassSoundProvider loadSound(final String resname, final String file,
                                       final boolean external) {
        BassSoundProvider snd = new BassSoundProvider();
        if (external) {
            //若是来自储存文件
            try {
                if (!snd.prepare(file)) {
                    // 外部文件加载失败尝试自带皮肤
                    String shortName = file.substring(file.lastIndexOf("/") + 1);
                    if (!snd.prepare(context.getAssets(), "sfx/" + shortName)) {
                        return null;
                    }
                }
            } catch (final Exception e) {
                Logger.e(TAG, "loadSoundFromExternal: " + e.getMessage(), e);
                return null;
            }
        } else {
            //若是没有自定义音效，则使用自带音效
            try {
                if (!snd.prepare(context.getAssets(), file)) {
                    return null;
                }
            } catch (final Exception e) {
                Logger.e(TAG, "loadSound: " + e.getMessage(), e);
                return null;
            }
        }

        sounds.put(resname, snd);

        return snd;
    }

    public BassSoundProvider getSound(final String name) {
        return getSound(name, true);
    }

    public BassSoundProvider getSound(final String name, final boolean defaultToEmpty) {
        var sound = sounds.get(name);

        if (sound == null && defaultToEmpty) {
            return BassSoundProvider.EMPTY;
        }

        return sound;
    }

    public void loadCustomSound(final File file) {
        BassSoundProvider snd = new BassSoundProvider();
        String resName = file.getName();
        resName = resName.substring(0, resName.length() - 4);
        if (resName.length() == 0) {
            return;
        }
        Pattern pattern = Pattern.compile("([^\\d.]+)");
        Matcher matcher = pattern.matcher(resName);
        if (matcher.find()) {
            String setName = matcher.group(1);
            if (!sounds.containsKey(setName)) {
                // 剔除未知的音频文件
                return;
            }
        }
        try {
            if (!snd.prepare(file.getPath())) {
                return;
            }
        } catch (final Exception e) {
            Logger.e(TAG, "loadCustomSound: " + e.getMessage(), e);
            return;
        }

        customSounds.put(resName, snd);
    }

    public BassSoundProvider getCustomSound(final String name, final boolean defaultToEmpty) {
        if (BeatmapSkinManager.isSkinEnabled() && customSounds.containsKey(name)) {
            return customSounds.get(name);
        }

        return getSound(name, defaultToEmpty);
    }

    public BassSoundProvider getCustomSound(final String resname, final int set) {
        if (!BeatmapSkinManager.isSkinEnabled()) {
            return getSound(resname);
        }
        if (set >= 2) {
            String fullName = resname + set;
            if (customSounds.containsKey(fullName)) {
                return customSounds.get(fullName);
            } else {
                return sounds.get(resname);
            }
        }
        if (customSounds.containsKey(resname)) {
            return customSounds.get(resname);
        }

        return sounds.get(resname);
    }

    public void loadCustomTexture(final File file) {
        String resname = file.getName();
        resname = resname.substring(0, resname.length() - 4).toLowerCase();
        boolean multiframe = false;

        String delimiter = "-";

        if (parseFrameIndex(resname, true, true) < 0 && !textures.containsKey(resname)) {
            if (textures.containsKey(resname + "-0") || textures.containsKey(resname + "0")) {
                if (textures.containsKey(resname + "0")) {
                    delimiter = "";
                }
                multiframe = true;
            } else {
                return;
            }
        }
        TextureReference reference = beatmapSkinStore.load(resname, file.getPath(), false, null, 1f);

        if (reference == null) {
            return;
        }
        if (multiframe) {
            int i = 0;
            while (textures.containsKey(resname + delimiter + i)) {
                customTextures.put(resname + delimiter + i, reference);
                i++;
            }
        } else {
            customTextures.put(resname, reference);

            if (resname.equals("hitcircle")) {
                if (!customTextures.containsKey("sliderstartcircle")) {
                    customTextures.put("sliderstartcircle", reference);
                }

                if (!customTextures.containsKey("sliderendcircle")) {
                    customTextures.put("sliderendcircle", reference);
                }
            }

            if (resname.equals("hitcircleoverlay")) {
                if (!customTextures.containsKey("sliderstartcircleoverlay")) {
                    customTextures.put("sliderstartcircleoverlay", reference);
                }

                if (!customTextures.containsKey("sliderendcircleoverlay")) {
                    customTextures.put("sliderendcircleoverlay", reference);
                }
            }
        }
        onTexturesChanged();
    }

    public void unloadTexture(final String name) {
        if (textures.get(name) == null) {
            return;
        }

        textures.remove(name);
        loadedAssets.remove(name);
        skinStore.unload(name);
        onTexturesChanged();
        Logger.i(TAG, "Texture \"" + name + "\"unloaded");
    }

    /**
     * Unloads the avatar loaded from a URL, if it was.
     */
    public void unloadAvatarTexture(final String avatarURL) {
        unloadTexture(MD5Calculator.getStringMD5(avatarURL));
    }

    public void clearCustomResources() {
        synchronized (customSounds) {
            for (final BassSoundProvider s : customSounds.values()) {
                s.free();
            }
        }

        beatmapSkinStore.unloadAll();

        customTextures.clear();
        customSounds.clear();
        customFrameCount.clear();
        onTexturesChanged();
    }

    public int getFrameCount(final String texname) {

        boolean isCustom = BeatmapSkinManager.isSkinEnabled() && customFrameCount.containsKey(texname);

        if (isCustom) {
            //noinspection DataFlowIssue
            return customFrameCount.get(texname);
        }

        if (!frameCount.containsKey(texname)) {
            return -1;
        }

        //noinspection DataFlowIssue
        return frameCount.get(texname);
    }

    public void checkSpinnerTextures() {
        // Verktex keeps textures uploaded, nothing to reload.
    }

    public void checkEvoSpinnerTextures() {
        // Verktex keeps textures uploaded, nothing to reload.
    }

}
