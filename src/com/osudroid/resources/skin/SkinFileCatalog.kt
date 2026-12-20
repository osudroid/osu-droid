@file:JvmName("SkinFileCatalog")

package com.osudroid.resources.skin

import java.io.File

/** How a texture name is resolved while a skin is loaded. */
sealed class TextureResolution {
    /** Load from this specific file found in the skin/beatmap folder. */
    data class FromFile(val file: File) : TextureResolution()

    /** Load the bundled asset "gfx/[assetFileName]". The caller also has to parse its frame index. */
    data class FromDefaultAsset(val assetFileName: String) : TextureResolution()

    /** Unload the texture if it was previously loaded. Nothing provides it anymore. */
    object Unload : TextureResolution()
}

/** How a single sound name should be resolved while (re)loading a skin. */
sealed class SoundResolution {
    /** Load from this specific file found in the skin/beatmap folder. */
    data class FromFile(val file: File) : SoundResolution()

    /** Load the bundled default-skin asset "sfx/[assetFileName]". */
    data class FromDefaultAsset(val assetFileName: String) : SoundResolution()
}

/**
 * Maps the names of the files in a skin folder to the files. Comboburst sounds are left out, see
 * [comboburstSoundPaths]. A `hitcircle` file also stands in for the slider start and end circles and a
 * `name@2x` file for `name`, unless the skin has those files itself.
 */
fun buildAvailableFiles(skinFiles: List<File>): Map<String, File> {
    val availableFiles = LinkedHashMap<String, File>()

    for (f in skinFiles) {
        if (!f.isFile) continue

        val name = f.name
        if (name.startsWith("comboburst") && (name.endsWith(".wav") || name.endsWith(".mp3"))) continue
        if (name.length < 5) continue
        if (f.length() == 0L) continue

        val filename = name.substring(0, name.length - 4)
        availableFiles[filename] = f

        if (filename == "hitcircle") {
            availableFiles.putIfAbsent("sliderstartcircle", f)
            availableFiles.putIfAbsent("sliderendcircle", f)
        }
        if (filename == "hitcircleoverlay") {
            availableFiles.putIfAbsent("sliderstartcircleoverlay", f)
            availableFiles.putIfAbsent("sliderendcircleoverlay", f)
        }
        if (filename.endsWith("@2x")) {
            val baseName = filename.removeSuffix("@2x")
            val extension = name.substring(name.length - 4)
            availableFiles.putIfAbsent(baseName, File(f.parentFile, baseName + extension))
        }
    }

    return availableFiles
}

/** The names in [availableFiles] that are frames of an animatable texture. */
fun animatableFilenames(availableFiles: Map<String, File>): List<String> =
    availableFiles.keys.filter { name -> ANIMATABLE_TEXTURES.any { name.startsWith(it) } }

/**
 * Resolves one bundled asset, such as "cursor.png", against the files of the skin. Returns `null` for a
 * frame of an animatable texture the skin has frames of, see [resolveAnimatableTextures].
 */
fun resolveGfxAsset(
    assetFileName: String,
    availableFiles: Map<String, File>,
    animatableFilenames: List<String>,
    isDefaultSkin: Boolean,
): Pair<String, TextureResolution>? {
    val textureName = assetFileName.substring(0, assetFileName.length - 4)

    val managedByAnimatableFrames = ANIMATABLE_TEXTURES.any { animatable ->
        textureName.startsWith(animatable) && animatableFilenames.any { it.startsWith(animatable) }
    }
    if (managedByAnimatableFrames) return null

    val file = availableFiles[textureName]
    val resolution = when {
        file != null -> TextureResolution.FromFile(file)
        !isDefaultSkin && OPTIONAL_TEXTURES.any { textureName.startsWith(it) } -> TextureResolution.Unload
        else -> TextureResolution.FromDefaultAsset(assetFileName)
    }

    return textureName to resolution
}

/** Resolves every bundled default-skin gfx asset via [resolveGfxAsset], in the given order. */
fun resolveDefaultTextures(
    gfxAssetFileNames: List<String>,
    availableFiles: Map<String, File>,
    animatableFilenames: List<String>,
    isDefaultSkin: Boolean,
): List<Pair<String, TextureResolution>> =
    gfxAssetFileNames.mapNotNull { resolveGfxAsset(it, availableFiles, animatableFilenames, isDefaultSkin) }

/** The danger markers have no default asset, so a skin without them has to unload them. */
fun resolveKidangerTextures(availableFiles: Map<String, File>): List<Pair<String, TextureResolution>> {
    val kidangerFile = availableFiles["scorebar-kidanger"]
        ?: return listOf(
            "scorebar-kidanger" to TextureResolution.Unload,
            "scorebar-kidanger2" to TextureResolution.Unload,
        )
    val kidanger2File = availableFiles["scorebar-kidanger2"] ?: kidangerFile

    return listOf(
        "scorebar-kidanger" to TextureResolution.FromFile(kidangerFile),
        "scorebar-kidanger2" to TextureResolution.FromFile(kidanger2File),
    )
}

/**
 * Resolves "comboburst" and "comboburst-0" to "comboburst-9". They have no default asset, so a missing
 * file unloads the texture.
 */
fun resolveComboburstTextures(availableFiles: Map<String, File>): List<Pair<String, TextureResolution>> {
    val result = ArrayList<Pair<String, TextureResolution>>(11)

    fun resolve(name: String) {
        val file = availableFiles[name]
        result += name to (if (file != null) TextureResolution.FromFile(file) else TextureResolution.Unload)
    }

    resolve("comboburst")
    for (i in 0 until 10) {
        resolve("comboburst-$i")
    }

    return result
}

/** Resolves every animatable texture frame of the skin. The caller also has to parse each frame index. */
fun resolveAnimatableTextures(
    availableFiles: Map<String, File>,
    animatableFilenames: List<String>,
): List<Pair<String, TextureResolution>> =
    animatableFilenames.map { filename ->
        val file = availableFiles[filename]
        filename to (if (file != null) TextureResolution.FromFile(file) else TextureResolution.Unload)
    }

/** Resolves one bundled default-skin sfx asset (e.g. "hitnormal.wav") against the skin folder's files. */
fun resolveSfxAsset(assetFileName: String, availableFiles: Map<String, File>): Pair<String, SoundResolution> {
    val name = assetFileName.substring(0, assetFileName.length - 4)
    val file = availableFiles[name]

    return name to (if (file != null) SoundResolution.FromFile(file) else SoundResolution.FromDefaultAsset(assetFileName))
}

/** Resolves every bundled default-skin sfx asset via [resolveSfxAsset], in the given order. */
fun resolveDefaultSounds(
    sfxAssetFileNames: List<String>,
    availableFiles: Map<String, File>,
): List<Pair<String, SoundResolution>> =
    sfxAssetFileNames.map { resolveSfxAsset(it, availableFiles) }

/**
 * The names and paths of the comboburst sounds in [skinFolderPath], whether the files exist or not.
 * Loading a missing one falls back to the bundled sound.
 */
fun comboburstSoundPaths(skinFolderPath: String): List<Pair<String, String>> {
    val folder = if (skinFolderPath.endsWith("/")) skinFolderPath else "$skinFolderPath/"

    val result = ArrayList<Pair<String, String>>(11)
    result += "comboburst" to "${folder}comboburst.wav"
    for (i in 0 until 10) {
        result += "comboburst-$i" to "${folder}comboburst-$i.wav"
    }

    return result
}
