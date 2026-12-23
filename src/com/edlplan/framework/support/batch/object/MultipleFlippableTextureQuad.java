package com.edlplan.framework.support.batch.object;

import com.edlplan.framework.math.Vec2;


import com.reco1l.verktex.texture.TextureReference;
import java.util.List;

public class MultipleFlippableTextureQuad extends FlippableTextureQuad {

    public TextureEntry[] textureEntries;

    public TextureEntry currentEntry;

    public void switchTexture(int id) {
        if (textureEntries.length == 0) {
            throw new RuntimeException();
        }
        id = id % textureEntries.length;
        currentEntry = textureEntries[id];
        texture = currentEntry.texture;
        size.set(currentEntry.size);
    }

    public void initialWithTextureList(List<TextureReference> textures) {

        textureEntries = new TextureEntry[textures.size()];
        if (textureEntries.length == 0) {
            return;
        }

        for (int i = 0; i < textureEntries.length; i++) {
            TextureReference texture = textures.get(i);
            TextureEntry entry = new TextureEntry();
            entry.texture = texture;
            entry.size = sizeOf(texture, 1);
            textureEntries[i] = entry;
        }

        switchTexture(0);
    }

    public void initialWithTextureListWithScale(List<TextureReference> textures, float globalScale) {

        textureEntries = new TextureEntry[textures.size()];
        if (textureEntries.length == 0) {
            return;
        }

        for (int i = 0; i < textureEntries.length; i++) {
            TextureReference texture = textures.get(i);
            TextureEntry entry = new TextureEntry();
            entry.texture = texture;
            entry.size = sizeOf(texture, globalScale);
            textureEntries[i] = entry;
        }

        switchTexture(0);
    }

    // An image that couldn't be read has no size, it isn't drawn.
    private static Vec2 sizeOf(TextureReference texture, float scale) {
        var region = texture.getRegion();
        return region != null ? new Vec2(region.getWidth() * scale, region.getHeight() * scale) : new Vec2();
    }

    public static class TextureEntry {

        public Vec2 size = new Vec2();

        public TextureReference texture;

    }

}

