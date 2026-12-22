package ru.nsu.ccfit.zuev.skins;

import com.reco1l.verktex.ui.Component;
import androidx.annotation.NonNull;

import com.reco1l.verktex.data.LayoutConstraints;
import com.reco1l.verktex.data.DimensionKt;
import org.json.JSONObject;

import ru.nsu.ccfit.zuev.osu.Config;

public class SkinLayout {

    public JSONObject property;

    public float width, height, xPosition, yPosition;

    public float scale = 1;

    @NonNull
    public static SkinLayout load(@NonNull JSONObject object) {
        SkinLayout layout = new SkinLayout();
        layout.property = object;
        layout.width = (float) object.optDouble("w", -1);
        layout.height = (float) object.optDouble("h", -1);
        layout.xPosition = (float) object.optDouble("x");
        layout.yPosition = (float) object.optDouble("y");
        layout.scale = (float) object.optDouble("scale", -1);
        return layout;
    }

    public void apply(@NonNull Component component) {
        apply(component, null);
    }

    public void apply(@NonNull Component component, Component previousComponent) {
        apply(component, previousComponent, 0);
    }

    /** @param bottomInset The height to keep free at the bottom of the screen. */
    public void apply(@NonNull Component component, Component previousComponent, float bottomInset) {
        if (scale != -1) {
            component.setScale(scale);
        }
        if (width != -1) {
            component.setWidth(DimensionKt.getPx(width));
        }
        if (height != -1) {
            component.setHeight(DimensionKt.getPx(height));
        }

        // Its texture's size, unless the skin set another.
        float scaledHeight = component.measure(LayoutConstraints.Unbounded).getY() * component.getScaleY();

        // The origin of the sprite that is using this class is in bottom left, but without its
        // origin being set explicitly in ExtendedSprite to bottom left as touch area does not account for
        // different origins yet. To work around this, we need to flip the position in the Y axis.
        // TODO: When ExtendedSprite supports touch area properly, this should be changed to use bottom-left origin
        float x = xPosition;
        float y = Config.getRES_HEIGHT() - scaledHeight - yPosition - bottomInset;

        if (Float.isNaN(x)) {
            x = previousComponent != null ? previousComponent.getPosition().getX() + previousComponent.measure(LayoutConstraints.Unbounded).getX() * previousComponent.getScaleX() : 0;
        }

        if (Float.isNaN(y)) {
            y = Config.getRES_HEIGHT() - scaledHeight - bottomInset;
        }

        component.setPosition(x, y);
    }
}
