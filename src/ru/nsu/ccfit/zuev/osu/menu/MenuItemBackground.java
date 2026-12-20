package ru.nsu.ccfit.zuev.osu.menu;

import com.osudroid.ui.AreaTouch;
import com.osudroid.ui.Components;
import com.osudroid.ui.TouchContainer;
import com.reco1l.framework.Color4;
import com.reco1l.verktex.data.Vec2;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.text.Text;

import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.skins.OsuSkin;
import ru.nsu.ccfit.zuev.osu.Utils;

public class MenuItemBackground extends TouchContainer {

    private static final Color4 DEFAULT_COLOR = new Color4(240 / 255f, 150 / 255f, 0 / 255f);
    private static final Color4 ON_TOUCH_COLOR = new Color4(1f, 1f, 1f);
    // The old engine's sprite tinted itself only, not the texts attached to it.
    private final Sprite backgroundSprite;
    private final Text title, author;
    private final Color4 defColor = OsuSkin.get().getColor("MenuItemDefaultColor", DEFAULT_COLOR);
    private final Color4 onTouchColor = OsuSkin.get().getColor("MenuItemOnTouchColor", ON_TOUCH_COLOR);
    private boolean moved = false;
    private float initialX = 0, initialY = 0;
    private BeatmapSetItem item;

    public MenuItemBackground() {
        Texture.Region texture = ResourceManager.getInstance().getTexture("menu-button-background");
        backgroundSprite = new Sprite(texture);
        backgroundSprite.setSize(texture.getDisplayWidth(), texture.getDisplayHeight());
        setSize(texture.getDisplayWidth(), texture.getDisplayHeight());

        title = ResourceManager.getInstance().getFont("font").createText("");
        title.setPosition(Utils.toRes(32), Utils.toRes(25));
        author = ResourceManager.getInstance().getFont("font").createText("");
        author.setPosition(Utils.toRes(150), Utils.toRes(60));

        Components.setColor4(backgroundSprite, defColor);
        backgroundSprite.setAlpha(0.8f);
        plusAssign(backgroundSprite);
        plusAssign(title);
        plusAssign(author);
    }


    public void reset() {
        Components.setColor4(backgroundSprite, defColor);
    }

    public void setItem(final BeatmapSetItem it) {
        item = it;
    }

    public void setTitle(final String newTitle) {
        title.setText(newTitle);
    }

    public void setAuthor(final String newAuthor) {
        author.setText(newAuthor);
    }


    @Override
    public boolean onAreaTouched(final PointerEvent pSceneTouchEvent,
                                 final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
        if (!isVisible()) {
            return false;
        }

        // Since this entity is "scrolling", the local Y coordinate may stay the same as the position of the card also
        // moves. Using local coordinates here would cause scrolling cancellation below to not work as expected since
        // the disposition stays the same regardless of scrolling distance.
        Vec2 coords = toSceneSpace(pTouchAreaLocalX, pTouchAreaLocalY);
        float x = coords.getX();
        float y = coords.getY();

        if (AreaTouch.isActionDown(pSceneTouchEvent)) {
            moved = false;
            Components.setColor4(backgroundSprite, onTouchColor);
            if (item != null) {
                item.stopScroll(Components.getY(this) + pTouchAreaLocalY);
            }
            initialX = x;
            initialY = y;
            return true;
        } else if (AreaTouch.isActionUp(pSceneTouchEvent) && !moved) {
            ResourceManager.getInstance().getSound("menuclick").play();
            Components.setColor4(backgroundSprite, defColor);
            if (item != null) {
                item.select();
            }
            return true;
        } else if (AreaTouch.isActionMove(pSceneTouchEvent) && !moved
                && Math.hypot(x - initialX, y - initialY) > 50) {
            Components.setColor4(backgroundSprite, defColor);
            moved = true;
        }
        return false;
    }
}
