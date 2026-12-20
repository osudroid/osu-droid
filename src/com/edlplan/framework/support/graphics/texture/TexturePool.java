package com.edlplan.framework.support.graphics.texture;

import android.graphics.Bitmap;

import com.edlplan.framework.utils.interfaces.Consumer;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.texture.TextureStore;
import com.reco1l.verktex.texture.Textures;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;

import ru.nsu.ccfit.zuev.osu.ResourceManager;

/**
 * The textures of a storyboard's folder, kept in a Verktex texture store of their own, which packs them into its
 * atlases as AndEngine's pool packed its pages.
 */
public class TexturePool {

    private final File dir;
    private final String storeName = "storyboard@" + System.identityHashCode(this);
    private final TextureStore store = Textures.INSTANCE.store(storeName);
    private final HashMap<String, Texture.Region> textures = new HashMap<>();

    public TexturePool(File dir) {
        this.dir = dir;
    }

    public void clear() {
        textures.clear();
        store.unloadAll();
    }

    public void add(String name) {
        Texture.Region region = store.load(name, new File(dir, name).getAbsolutePath(), false, null, 1f);

        // A texture that can't be read is drawn as nothing, as it was a blank pixel.
        if (region == null) {
            region = ResourceManager.getInstance().getBlankRegion();
        }
        directPut(name, region);
    }

    /**
     * Loads every texture of [collection]. The store packs them, so [onPackDrawDone] is never called.
     */
    public void packAll(Iterator<String> collection, Consumer<Bitmap> onPackDrawDone) {
        clear();

        while (collection.hasNext()) {
            add(collection.next());
        }
    }

    public void toNewPack() {
        // The store starts atlases when one is full.
    }

    protected void directPut(String name, Texture.Region region) {
        textures.put(name, region);
    }

    public Texture.Region get(String name) {
        Texture.Region region = textures.get(name);
        if (region == null) {
            add(name);
            region = textures.get(name);
        }
        return region;
    }
}
