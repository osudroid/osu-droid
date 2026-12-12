package com.osudroid.resources

import android.content.Context
import org.andengine.util.debug.Debug
import ru.nsu.ccfit.zuev.audio.BassSoundProvider
import java.util.concurrent.ConcurrentHashMap

/**
 * A named cache of loaded sounds, safe to use from any thread. The caller layers the default and the
 * beatmap skin with two instances.
 */
class SoundStore {

    // Set in init(), the store is created before a Context exists.
    private lateinit var context: Context

    private val sounds = ConcurrentHashMap<String, BassSoundProvider>()

    fun init(context: Context) {
        this.context = context
    }

    //region Bookkeeping

    fun get(name: String): BassSoundProvider? = sounds[name]

    fun containsKey(name: String): Boolean = sounds.containsKey(name)

    fun put(name: String, sound: BassSoundProvider) {
        sounds[name] = sound
    }

    fun remove(name: String): BassSoundProvider? = sounds.remove(name)

    val keys: Set<String> get() = sounds.keys

    val values: Collection<BassSoundProvider> get() = sounds.values

    fun clear() = sounds.clear()

    //endregion

    /**
     * Loads a sound from a file or the bundled assets and stores it under [resname]. A file that cannot be
     * loaded falls back to the bundled sound of the same name. Returns `null` on failure.
     */
    fun load(resname: String, file: String, external: Boolean): BassSoundProvider? {
        val snd = BassSoundProvider()

        if (external) {
            try {
                if (!snd.prepare(file)) {
                    val shortName = file.substring(file.lastIndexOf("/") + 1)
                    if (!snd.prepare(context.assets, "sfx/$shortName")) {
                        return null
                    }
                }
            } catch (e: Exception) {
                Debug.e("SoundStore.load (external): " + e.message, e)
                return null
            }
        } else {
            try {
                if (!snd.prepare(context.assets, file)) {
                    return null
                }
            } catch (e: Exception) {
                Debug.e("SoundStore.load: " + e.message, e)
                return null
            }
        }

        sounds[resname] = snd
        return snd
    }
}
