package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.texture.TextureReference;
import kotlin.Unit;
import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.ui.container.ClickableContainer;
import com.reco1l.framework.Color4;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.text.Text;

import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.skins.OsuSkin;
import ru.nsu.ccfit.zuev.osu.Utils;

public class MenuItemBackground extends ClickableContainer {

    private static final Color4 DEFAULT_COLOR = new Color4(240 / 255f, 150 / 255f, 0 / 255f);
    private static final Color4 ON_TOUCH_COLOR = new Color4(1f, 1f, 1f);
    // The old engine's sprite tinted itself only, not the texts attached to it.
    private final Sprite backgroundSprite;
    private final Text title, author;
    private final Color4 defColor = OsuSkin.get().getColor("MenuItemDefaultColor", DEFAULT_COLOR);
    private final Color4 onTouchColor = OsuSkin.get().getColor("MenuItemOnTouchColor", ON_TOUCH_COLOR);
    private BeatmapSetItem item;

    public MenuItemBackground() {
        TextureReference texture = ResourceManager.getInstance().getTexture("menu-button-background");
        backgroundSprite = new Sprite(texture);
        backgroundSprite.setSize(texture.getRegion().getDisplayWidth(), texture.getRegion().getDisplayHeight());
        setSize(texture.getRegion().getDisplayWidth(), texture.getRegion().getDisplayHeight());

        title = ResourceManager.getInstance().getFont("font").createText("");
        title.setPosition(Utils.toRes(32), Utils.toRes(25));
        author = ResourceManager.getInstance().getFont("font").createText("");
        author.setPosition(Utils.toRes(150), Utils.toRes(60));

        backgroundSprite.setColor(defColor.toColor3());
        backgroundSprite.setAlpha(0.8f);
        plusAssign(backgroundSprite);
        plusAssign(title);
        plusAssign(author);

        // Dragged farther, it scrolls the list.
        setDragTolerance(DimensionKt.getPx(50f));

        setOnActionDown(() -> {
            backgroundSprite.setColor(onTouchColor.toColor3());
            backgroundSprite.setAlpha(onTouchColor.getAlpha());
            if (item != null) {
                item.stopScroll(getPosition().getY());
            }
            return Unit.INSTANCE;
        });
        setOnActionUp(() -> {
            ResourceManager.getInstance().getSound("menuclick").play();
            reset();
            if (item != null) {
                item.select();
            }
            return Unit.INSTANCE;
        });
        setOnActionCancel(() -> {
            reset();
            return Unit.INSTANCE;
        });
    }

    /**
     * The height of the button, its texture's.
     */
    public float getBackgroundHeight() {
        return backgroundSprite.getTexture().getRegion().getDisplayHeight();
    }


    public void reset() {
        backgroundSprite.setColor(defColor.toColor3());
        backgroundSprite.setAlpha(defColor.getAlpha());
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
}
