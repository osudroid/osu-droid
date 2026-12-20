package com.osudroid.resources

import android.content.Context
import com.reco1l.andengine.texture.BlankTextureRegion
import org.andengine.engine.Engine
import org.andengine.graphics.atlas.TextureAtlasPages
import org.andengine.opengl.texture.TextureManager
import org.andengine.opengl.texture.TextureOptions
import org.andengine.opengl.texture.atlas.bitmap.BitmapTextureAtlas
import org.andengine.opengl.texture.atlas.bitmap.source.IBitmapTextureAtlasSource
import org.andengine.opengl.texture.region.TextureRegion
import org.andengine.opengl.texture.region.TextureRegionFactory
import ru.nsu.ccfit.zuev.osu.helper.QualityAssetBitmapSource
import ru.nsu.ccfit.zuev.osu.helper.QualityFileBitmapSource
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * A named cache of loaded textures and their animation frame counts, safe to use from any thread: skins
 * load on background threads while the update and render threads read. The caller layers the default,
 * user and beatmap skin with two instances.
 */
class TextureStore {

    // Set in init() so that tests can create a store without an Engine or a Context.
    private lateinit var textureManager: TextureManager
    private lateinit var context: Context
    private var atlasPages: TextureAtlasPages? = null

    private val textures = ConcurrentHashMap<String, TextureRegion>()
    private val frameCounts = ConcurrentHashMap<String, Int>()

    /** [atlasPages], if given, receives small images loaded while one of its sessions is open. */
    @JvmOverloads
    fun init(engine: Engine, context: Context, atlasPages: TextureAtlasPages? = null) {
        this.textureManager = engine.textureManager
        this.context = context
        this.atlasPages = atlasPages
    }

    /** Sets up everything except the asset-backed loads, which need a [Context]. Tests use this. */
    fun init(textureManager: TextureManager, atlasPages: TextureAtlasPages?) {
        this.textureManager = textureManager
        this.atlasPages = atlasPages
    }

    /** Stands in for `null`, which a [ConcurrentHashMap] cannot hold, for a name that has no texture. */
    private val absentTexture: TextureRegion = BlankTextureRegion()

    /**
     * The asset file each name was loaded from by [loadHighQualityAsset], as long as nothing else was stored
     * under the name since.
     */
    private val highQualityAssetFiles = HashMap<String, String>()

    //region Bookkeeping

    /** Returns the cached region for [name], or `null` if absent or explicitly marked absent via [markAbsent]. */
    fun get(name: String): TextureRegion? = textures[name]?.takeIf { it !== absentTexture }

    fun containsKey(name: String): Boolean = textures.containsKey(name)

    /** Stores [region] under [name]. A `null` region marks the name as absent. */
    fun put(name: String, region: TextureRegion?) {
        textures[name] = region ?: absentTexture
    }

    /** Marks [name] as checked and absent, unless a region is stored: [containsKey] is true, [get] is `null`. */
    fun markAbsent(name: String) {
        textures.putIfAbsent(name, absentTexture)
    }

    fun remove(name: String): TextureRegion? = textures.remove(name)?.takeIf { it !== absentTexture }

    val keys: Set<String> get() = textures.keys

    fun getFrameCount(name: String): Int = frameCounts[name] ?: -1

    /** Raises the frame count of [name] to [atLeast], it never shrinks. */
    fun growFrameCount(name: String, atLeast: Int) {
        frameCounts.merge(name, atLeast) { existing, candidate -> maxOf(existing, candidate) }
    }

    fun removeFrameCount(name: String) {
        frameCounts.remove(name)
    }

    fun clearFrameCounts() = frameCounts.clear()

    /**
     * Forgets every entry. Atlas regions give back their page reference. Textures of their own are
     * left loaded.
     */
    fun clear() {
        val pages = atlasPages
        if (pages != null) {
            for (region in textures.values) {
                if (region !== absentTexture) pages.release(region)
            }
        }
        textures.clear()
        frameCounts.clear()
    }

    /** Whether [region] shares an atlas page with other images, so its texture must not be unloaded directly. */
    fun isAtlasRegion(region: TextureRegion): Boolean = atlasPages?.isAtlasRegion(region) == true

    //endregion

    //region GL-touching loads

    /**
     * Loads a texture from a file or the bundled assets and stores it under [resname]. A missing file falls
     * back to its `@2x` variant. Returns `null` if the image cannot be decoded and a [BlankTextureRegion]
     * if it does not exist.
     */
    fun load(resname: String, file: String, external: Boolean, opt: TextureOptions = TextureOptions.BILINEAR): TextureRegion? {
        val region: TextureRegion

        if (external) {
            var texFile = File(file)
            var isHDTexture = false

            if (!texFile.exists()) {
                val dotIndex = file.lastIndexOf('.')
                texFile = File(file.substring(0, dotIndex) + "@2x" + file.substring(dotIndex))
                isHDTexture = texFile.exists()

                if (!isHDTexture) {
                    return BlankTextureRegion()
                }
            }

            val source = QualityFileBitmapSource(texFile, if (isHDTexture) 2 else 1)
            if (source.width == 0 || source.height == 0 || !source.preload(opt.mPreMultiplyAlpha)) {
                return null
            }

            region = createRegion(source, source.width, source.height, opt)
        } else {
            val source = try {
                QualityAssetBitmapSource(context, file)
            } catch (e: NullPointerException) {
                return BlankTextureRegion()
            }

            if (source.width == 0 || source.height == 0 || !source.preload(opt.mPreMultiplyAlpha)) {
                return null
            }

            region = createRegion(source, source.width, source.height, opt)
        }

        replace(resname, region)
        return region
    }

    fun loadHighQualityAsset(resname: String, file: String): TextureRegion? {
        // Scenes load their icons whenever they are created. An asset does not change, and replacing the region
        // would unload the texture that the scenes created before still show.
        if (highQualityAssetFiles[resname] == file) {
            get(resname)?.let { return it }
        }

        val source = QualityAssetBitmapSource(context, file)
        if (source.width == 0 || source.height == 0) {
            return null
        }

        val region = createRegion(source, source.width, source.height, TextureOptions.BILINEAR)

        replace(resname, region)
        highQualityAssetFiles[resname] = file
        return region
    }

    fun loadHighQualityFile(resname: String, file: File): TextureRegion? {
        val source = QualityFileBitmapSource(file)
        if (source.width == 0 || source.height == 0 || !source.preload()) {
            return null
        }

        val region = createRegion(source, source.width, source.height, TextureOptions.BILINEAR)

        replace(resname, region)
        return region
    }

    /**
     * Returns a region for [source] ([width]x[height]): on an atlas page while a session of the
     * configured [TextureAtlasPages] is open and the image qualifies, otherwise on a texture of its own
     * that is queued for upload right away.
     */
    fun createRegion(source: IBitmapTextureAtlasSource, width: Int, height: Int, opt: TextureOptions): TextureRegion {
        atlasPages?.add(source, opt)?.let { return it }

        val tex = BitmapTextureAtlas(textureManager, width, height, opt)
        val region = TextureRegionFactory.createFromSource(tex, source, 0, 0, false)
        textureManager.loadTexture(tex)
        return region
    }

    /**
     * Stores [region] under [name] and releases the region stored there before, unless another name still
     * maps to it. Otherwise every reload, such as a skin change, would leak the old texture.
     */
    fun replace(name: String, region: TextureRegion) {
        highQualityAssetFiles.remove(name)

        val previous = textures.put(name, region) ?: return
        if (previous === absentTexture || previous === region || textures.containsValue(previous)) return
        releaseTexture(previous)
    }

    fun unload(name: String) {
        val region = get(name) ?: return
        releaseTexture(region)
        textures.remove(name)
    }

    fun unload(region: TextureRegion) {
        releaseTexture(region)
        textures.entries.removeAll { it.value === region }
    }

    /** Unloads [region]'s texture unless it lies on an atlas page, which is released by reference instead. */
    fun releaseTexture(region: TextureRegion) {
        if (atlasPages?.release(region) != true) {
            textureManager.unloadTexture(region.texture)
        }
    }

    //endregion
}
