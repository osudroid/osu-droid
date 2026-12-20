package ru.nsu.ccfit.zuev.osu.menu;

import com.osudroid.ui.Components;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.shape.Box;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.Utils;

public class ScrollBar {
    private final Box barRectangle;
    private boolean visible;

    public ScrollBar(final Container scene) {
        visible = false;

        barRectangle = new Box();
        barRectangle.setPosition(Config.getRES_WIDTH() - Utils.toRes(20), 0);
        barRectangle.setSize(Utils.toRes(20), Utils.toRes(50));
        barRectangle.setAlpha(0.8f);
        barRectangle.setColor(1, 1, 1);

        scene.plusAssign(barRectangle);
        barRectangle.setVisible(false);
    }

    public void setPosition(final float vy, final float maxy) {
        if (!visible) {
            return;
        }

        barRectangle
                .setPosition(Components.getX(barRectangle),
                        (Config.getRES_HEIGHT() - Components.getHeight(barRectangle))
                                * vy / maxy);
    }

    public void setVisible(final boolean vis) {
        barRectangle.setVisible(vis);
        if (vis && !visible) {
            final Container parent = barRectangle.getParent();
            parent.minusAssign(barRectangle);
            parent.plusAssign(barRectangle);
        }
        visible = vis;
    }
}
