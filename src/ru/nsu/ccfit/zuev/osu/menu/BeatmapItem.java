package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.texture.TextureReference;
import kotlin.Unit;
import com.reco1l.verktex.data.DimensionKt;
import com.reco1l.verktex.ui.container.ClickableContainer;
import com.osudroid.data.BeatmapInfo;
import com.osudroid.data.DatabaseManager;
import com.reco1l.framework.Color4;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.text.Text;

import java.lang.ref.WeakReference;
import java.math.BigDecimal;

import ru.nsu.ccfit.zuev.osu.*;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

public class BeatmapItem extends ClickableContainer {

    private static final Color4 DEFAULT_COLOR = new Color4(25 / 255f, 25 / 255f, 240 / 255f);
    private static final Color4 SELECTED_COLOR = new Color4(1f, 1f, 1f);

    private static final Color4 DEFAULT_TEXT_COLOR = new Color4(1f, 1f, 1f);
    private static final Color4 SELECTED_TEXT_COLOR = new Color4(0f, 0f, 0f);
    // The old engine's sprite tinted itself only, not what's attached to it.
    private final Sprite backgroundSprite;
    private final Text beatmapTitle, beatmapLeftText;
    private final Sprite[] stars;
    private final Sprite halfStar;
    private WeakReference<BeatmapSetItem> item;
    private BeatmapInfo beatmapInfo;
    private String currentMark = null;
    private Sprite mark;

    public BeatmapItem() {
        TextureReference texture = ResourceManager.getInstance().getTexture("menu-button-background");
        backgroundSprite = new Sprite(texture);
        backgroundSprite.setSize(texture.getRegion().getDisplayWidth(), texture.getRegion().getDisplayHeight());
        setSize(texture.getRegion().getDisplayWidth(), texture.getRegion().getDisplayHeight());
        plusAssign(backgroundSprite);

        beatmapTitle = ResourceManager.getInstance().getFont("font").createText("");
        beatmapTitle.setPosition(Utils.toRes(32), Utils.toRes(22));
        beatmapLeftText = ResourceManager.getInstance().getFont("font").createText("");
        beatmapLeftText.setPosition(Utils.toRes(350), Utils.toRes(22));


        var backgroundSpriteColor = OsuSkin.get().getColor("MenuItemVersionsDefaultColor", DEFAULT_COLOR);
        backgroundSprite.setColor(backgroundSpriteColor.toColor3());

        Color4 menuItemDefaultTextColor = OsuSkin.get().getColor("MenuItemDefaultTextColor", DEFAULT_TEXT_COLOR);
        beatmapTitle.setColor(menuItemDefaultTextColor.toColor3());
        beatmapTitle.setAlpha(menuItemDefaultTextColor.getAlpha());
        beatmapLeftText.setColor(menuItemDefaultTextColor.toColor3());
        beatmapLeftText.setAlpha(menuItemDefaultTextColor.getAlpha());

        backgroundSprite.setAlpha(0.8f);
        plusAssign(beatmapTitle);
//		attachChild(trackLeftText);

        stars = new Sprite[10];
        for (int i = 0; i < 10; i++) {
            stars[i] = new Sprite(ResourceManager.getInstance().getTexture("star"));
            stars[i].setPosition(Utils.toRes(60 + 52 * i), Utils.toRes(50));
            plusAssign(stars[i]);
        }
        final TextureReference starTex = ResourceManager.getInstance()
                .getTexture("star");
//		starTex.setWidth((starTex.getWidth() / 2));
        halfStar = new Sprite(starTex);
        plusAssign(halfStar);

        setActions();
    }

    private void setActions() {
        // Dragged farther, it scrolls the list.
        setDragTolerance(DimensionKt.getPx(50f));

        setOnActionDown(() -> {
            setSelectedColor();
            if (item != null) {
                item.get().stopScroll(getPosition().getY());
            }
            return Unit.INSTANCE;
        });
        setOnActionUp(() -> {
            if (item != null) {
                if (!item.get().isBeatmapSelected(this)) {
                    ResourceManager.getInstance().getSound("menuclick").play();
                    item.get().deselectBeatmap();
                }
                item.get().selectBeatmap(this, false);
            }
            return Unit.INSTANCE;
        });
        setOnActionCancel(() -> {
            setDeselectColor();
            return Unit.INSTANCE;
        });
        setOnActionLongPress(() -> {
            if (item != null) {
                item.get().showPropertiesMenu();
            }
            return Unit.INSTANCE;
        });
    }

    /**
     * The height of the button, its texture's.
     */
    public float getBackgroundHeight() {
        return backgroundSprite.getTexture().getRegion().getDisplayHeight();
    }

    public void setItem(final BeatmapSetItem it) {
        item = new WeakReference<>(it);
    }

    public void setBeatmapInfo(final BeatmapInfo beatmapInfo) {
        this.beatmapInfo = beatmapInfo;
        beatmapTitle.setText(beatmapInfo.getVersion() + " (" + beatmapInfo.getCreator() + ")");
        beatmapLeftText.setText("\n" + beatmapInfo.getTitleText());

        for (final Sprite s : stars) {
            s.setVisible(false);
        }
        halfStar.setVisible(false);

        final float diff = Math.min(beatmapInfo.getStarRating(), 10);

        int fInt = (int) (diff);
        BigDecimal b1 = new BigDecimal(Float.toString(diff));
        BigDecimal b2 = new BigDecimal(Integer.toString(fInt));
        float fPoint = b1.subtract(b2).floatValue();

        for (int j = 0; j < fInt; j++) {
            if (j < stars.length) {
                stars[j].setVisible(true);
            }
        }

        if (fPoint > 0 && fInt != 10) {
            halfStar.setVisible(true);
            halfStar.setPosition(Utils.toRes(60 + 52 * fInt),
                    Utils.toRes(50));
            halfStar.setScale(fPoint);
        }
        updateMark();
    }

    public void updateMark() {
        if (beatmapInfo == null) {
            return;
        }

        var table = DatabaseManager.getScoreInfoTable();
        table.migrateScores(beatmapInfo.getMD5(), beatmapInfo.getBeatmapDifficulty());
        var newmark = table.getBestMark(beatmapInfo.getMD5(), beatmapInfo.getBeatmapDifficulty());

        if (currentMark != null && currentMark.equals(newmark)) {
            return;
        }

        if (mark != null) {
            mark.removeSelf();
        }
        if (newmark != null) {
            mark = new Sprite(ResourceManager
                    .getInstance().getTexture("ranking-" + newmark + "-small"));
            mark.setPosition(Utils.toRes(25), Utils.toRes(55));
            plusAssign(mark);
        } else {
            mark = null;
        }
        currentMark = newmark;
    }

    public BeatmapInfo getBeatmapInfo() {
        return beatmapInfo;
    }

    public void setDeselectColor() {
        var backgroundSpriteColor = OsuSkin.get().getColor("MenuItemVersionsDefaultColor", DEFAULT_COLOR);
        backgroundSprite.setColor(backgroundSpriteColor.toColor3());
        backgroundSprite.setAlpha(backgroundSpriteColor.getAlpha());

        Color4 menuItemDefaultTextColor = OsuSkin.get().getColor("MenuItemDefaultTextColor", DEFAULT_TEXT_COLOR);

        beatmapTitle.setColor(menuItemDefaultTextColor.toColor3());
        beatmapTitle.setAlpha(menuItemDefaultTextColor.getAlpha());
        beatmapLeftText.setColor(menuItemDefaultTextColor.toColor3());
        beatmapLeftText.setAlpha(menuItemDefaultTextColor.getAlpha());
    }

    public void setSelectedColor() {

        var backgroundSpriteColor = OsuSkin.get().getColor("MenuItemVersionsSelectedColor", SELECTED_COLOR);
        backgroundSprite.setColor(backgroundSpriteColor.toColor3());
        backgroundSprite.setAlpha(backgroundSpriteColor.getAlpha());

        Color4 menuItemSelectedTextColor = OsuSkin.get().getColor("MenuItemSelectedTextColor", SELECTED_TEXT_COLOR);
        beatmapTitle.setColor(menuItemSelectedTextColor.toColor3());
        beatmapTitle.setAlpha(menuItemSelectedTextColor.getAlpha());
        beatmapLeftText.setColor(menuItemSelectedTextColor.toColor3());
        beatmapLeftText.setAlpha(menuItemSelectedTextColor.getAlpha());
    }
}
