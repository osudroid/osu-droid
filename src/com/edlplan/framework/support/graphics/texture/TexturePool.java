package com.edlplan.framework.support.graphics.texture;

import android.graphics.Bitmap;

import com.edlplan.framework.utils.interfaces.Consumer;
import com.reco1l.verktex.texture.TextureReference;
import com.reco1l.verktex.texture.TextureStore;
import com.reco1l.verktex.texture.Textures;

import java.io.File;
import java.util.HashMap;
import java.util.Iterator;


/**
 * The textures of a storyboard's folder, kept in a Verktex texture store of their own, which packs them into its
 * atlases as AndEngine's pool packed its pages.
 */
public class TexturePool {

    private final File dir;
    private final String storeName = "storyboard@" + System.identityHashCode(this);
    private final TextureStore store = Textures.INSTANCE.store(storeName);
    private final HashMap<String, TextureReference> textures = new HashMap<>();

    public TexturePool(File dir) {
        this.dir = dir;
    }

    public void clear() {
        textures.clear();
        store.unloadAll();
    }

    /**
     * Unloads the textures and forgets their store: the pool isn't used again.
     */
    public void release() {
        textures.clear();
        Textures.INSTANCE.remove(storeName);
    }

    public void add(String name) {
        store.load(name, new File(dir, name).getAbsolutePath(), false, null, 1f);

        // A texture that can't be read is an empty region, drawn as nothing.
        directPut(name, store.reference(name));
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

    protected void directPut(String name, TextureReference reference) {
        textures.put(name, reference);
    }

    public TextureReference get(String name) {
        TextureReference reference = textures.get(name);
        if (reference == null) {
            add(name);
            reference = textures.get(name);
        }
        return reference;
    }
}
