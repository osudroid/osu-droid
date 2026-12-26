package ru.nsu.ccfit.zuev.osu.menu;

import androidx.annotation.NonNull;

import com.reco1l.verktex.Verktex;
import com.reco1l.verktex.input.InputEvent;
import com.reco1l.verktex.input.PointerEvent;
import com.reco1l.verktex.texture.TextureReference;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.data.Padding;

import java.util.ArrayList;

import ru.nsu.ccfit.zuev.audio.BassSoundProvider;
import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.ToastLogger;
import ru.nsu.ccfit.zuev.osu.game.GameScene;

/**
 * The pause and fail menus, shown over the game as an overlay. Its items are laid out and faded in as AndEngine's
 * menu scene did with its default animator: centered, one pixel apart, faded in over a second played 2.5 times
 * faster.
 */
public class PauseMenu {
    static final int ITEM_SAVE_REPLAY = 0;
    static final int ITEM_CONTINUE = 1;
    static final int ITEM_RETRY = 2;
    static final int ITEM_BACK = 3;

    private static final float ITEM_SPACING = 1f;
    private static final float FADE_IN_DURATION = 1f / 2.5f;

    private final MenuScene scene;
    private final GameScene game;
    private final boolean fail;
    private boolean replaySaved;

    // An item is only selected on touch down, and unselected once the pointer moved away from where it was pressed.
    private int selectedItem = -1;
    private int selectedPointerId = -1;
    private float initialSelectX, initialSelectY;

    // The menu is only removed on its next update.
    private boolean closed;

    private final ArrayList<Sprite> items = new ArrayList<>();
    private final ArrayList<Integer> itemIds = new ArrayList<>();

    public PauseMenu(final GameScene game, final boolean fail) {
        this.game = game;
        this.fail = fail;
        replaySaved = false;
        scene = new MenuScene();

        TextureReference tex;
        if (fail) {
            tex = ResourceManager.getInstance().getTexture("fail-background");
        } else {
            tex = ResourceManager.getInstance().getTexture("pause-overlay");
        }

        if (tex != null) {
            float height = tex.getRegion().getDisplayHeight();
            height *= Config.getRES_WIDTH() / tex.getRegion().getDisplayWidth();
            final Sprite bg = new Sprite(tex);
            bg.setScaleType(com.reco1l.verktex.data.ScaleType.Stretch);
            bg.setPosition(0, (Config.getRES_HEIGHT() - height) / 2);
            bg.setSize(Config.getRES_WIDTH(), height);
            scene.plusAssign(bg);
        }

        final Sprite saveFailedReplay = addMenuItem(ITEM_SAVE_REPLAY, "pause-save-replay");
        final Sprite itemContinue = addMenuItem(ITEM_CONTINUE, "pause-continue");
        addMenuItem(ITEM_RETRY, "pause-retry");
        addMenuItem(ITEM_BACK, "pause-back");

        if (fail) {
            itemContinue.setVisible(false);
            if (game.getReplaying()) {
                saveFailedReplay.setVisible(false);
            }
        } else {
            saveFailedReplay.setVisible(false);
        }

        layoutItems();
    }

    private Sprite addMenuItem(final int id, final String texture) {
        var reference = ResourceManager.getInstance().getTexture(texture);
        var item = new Sprite(reference);
        if (reference != null) {
            item.setSize(reference.getRegion().getDisplayWidth(), reference.getRegion().getDisplayHeight());
        }
        item.setAlpha(0);
        items.add(item);
        itemIds.add(id);
        scene.plusAssign(item);
        return item;
    }

    private void layoutItems() {
        float maximumWidth = Float.MIN_VALUE;
        float overallHeight = 0;

        for (var item : items) {
            var region = item.getTexture() != null ? item.getTexture().getRegion() : null;
            float width = region != null ? region.getDisplayWidth() : 0;
            float height = region != null ? region.getDisplayHeight() : 0;
            maximumWidth = Math.max(maximumWidth, width);
            overallHeight += height;
        }
        overallHeight += (items.size() - 1) * ITEM_SPACING;

        final float baseY = (Config.getRES_HEIGHT() - overallHeight) * 0.5f;
        float offsetY = 0;

        for (var item : items) {
            var region = item.getTexture() != null ? item.getTexture().getRegion() : null;
            float width = region != null ? region.getDisplayWidth() : 0;
            float height = region != null ? region.getDisplayHeight() : 0;

            item.setPosition((Config.getRES_WIDTH() - width) * 0.5f, baseY + offsetY);
            com.reco1l.verktex.ui.TransformsKt.fadeTo(item, 1f, FADE_IN_DURATION, com.reco1l.verktex.math.Easing.None);

            offsetY += height + ITEM_SPACING;
        }
    }

    /**
     * Shows the menu over the game.
     */
    public void show() {
        Verktex.addOverlay(scene);
    }

    /**
     * Removes the menu.
     */
    public void back() {
        Verktex.removeOverlay(scene);
    }

    public Scene getScene() {
        return scene;
    }

    private int findItemAt(float x, float y) {
        for (int i = items.size() - 1; i >= 0; i--) {
            var item = items.get(i);
            if (item.isVisible() && item.containsScenePoint(x, y)) {
                return i;
            }
        }
        return -1;
    }

    private void onMenuItemClicked(final int id) {
        if (closed) {
            return;
        }

        BassSoundProvider playSnd;
        switch (id) {
            case ITEM_SAVE_REPLAY:
                if (fail && !replaySaved && !game.getReplaying() && game.saveFailedReplay()) {
                    ToastLogger.showText(com.osudroid.resources.R.string.message_save_replay_successful, true);
                    replaySaved = true;
                }
                break;

            case ITEM_CONTINUE:
                if (fail) {
                    return;
                }
                playSnd = ResourceManager.getInstance().getSound("menuback");
                if (playSnd != null) {
                    playSnd.play();
                }
                game.resume();
                break;

            case ITEM_BACK:
                closed = true;
                GlobalManager.getInstance().getScoring().setReplayID(-1);
                playSnd = ResourceManager.getInstance().getSound("menuback");
                if (playSnd != null) {
                    playSnd.play();
                }
                game.quit();
                break;

            case ITEM_RETRY:
                closed = true;
                ResourceManager.getInstance().getSound("failsound").stop();
                playSnd = ResourceManager.getInstance().getSound("menuhit");
                if (playSnd != null) {
                    playSnd.play();
                }
                game.restartGame();
                break;
        }
    }

    private class MenuScene extends Scene {

        MenuScene() {
            // Drawn under the display's cutouts, which the engine keeps its overlays out of.
            setPadding(Padding.Companion.getZero().coverParentPadding());
            setInterceptingInput(true);
            // The background is as wide as the screen and can be taller.
            setLimitsChildren(false);
        }

        @Override
        public void onUpdate(@NonNull FrameClock clock) {
            super.onUpdate(clock);

            if (Verktex.getScene() != game.getScene()) {
                back();
            }
        }

        @Override
        public boolean onInputEvent(@NonNull InputEvent event) {
            // Touches never pass through to the game while it's paused.
            if (!(event instanceof PointerEvent pointer)) {
                return super.onInputEvent(event);
            }

            switch (pointer.getAction()) {
                case Down -> {
                    selectedItem = findItemAt(pointer.getX(), pointer.getY());
                    selectedPointerId = pointer.getPointerId();
                    var local = toLocalSpaceFromScene(pointer.getX(), pointer.getY());
                    initialSelectX = local.getX();
                    initialSelectY = local.getY();
                }
                case Move -> {
                    if (selectedItem >= 0 && pointer.getPointerId() == selectedPointerId) {
                        var local = toLocalSpaceFromScene(pointer.getX(), pointer.getY());
                        float dx = local.getX() - initialSelectX;
                        float dy = local.getY() - initialSelectY;
                        if (Math.sqrt(dx * dx + dy * dy) > 50) {
                            selectedItem = -1;
                        }
                    }
                }
                case Up -> {
                    if (selectedItem >= 0 && pointer.getPointerId() == selectedPointerId
                            && findItemAt(pointer.getX(), pointer.getY()) == selectedItem) {
                        int id = itemIds.get(selectedItem);
                        selectedItem = -1;
                        onMenuItemClicked(id);
                    } else if (pointer.getPointerId() == selectedPointerId) {
                        selectedItem = -1;
                    }
                }
                case Cancel -> selectedItem = -1;
                default -> {}
            }
            return true;
        }
    }
}
