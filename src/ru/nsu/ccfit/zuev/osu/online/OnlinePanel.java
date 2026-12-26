package ru.nsu.ccfit.zuev.osu.online;

import com.reco1l.verktex.data.DimensionKt;
import kotlin.Unit;
import androidx.annotation.NonNull;
import com.reco1l.verktex.input.InputEvent;
import com.reco1l.verktex.ui.container.ClickableContainer;
import com.edlplan.ui.fragment.WebViewFragment;
import com.reco1l.osu.ui.MessageDialog;
import com.reco1l.verktex.data.LayoutConstraints;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.container.Container;
import com.reco1l.verktex.ui.shape.Box;
import com.reco1l.verktex.ui.text.Text;

import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.helper.StringTable;

import java.util.Locale;

public class OnlinePanel extends Container {
    private final Container onlineLayer = new Container();
    private final Container messageLayer = new Container();
    private final Container frontLayer = new Container();

    private final ClickableContainer rect;
    private boolean isClickable = true;

    private final Text rankText, nameText, ppText, accText;
    private final Text messageText, submessageText;
    private Sprite profileBanner = null;
    private Sprite avatar = null;

    public OnlinePanel() {
        // The old engine's rectangle drew itself in its color: a box under a touchable container here, as a
        // container's color would tint what's over it too.
        final Box rectBox = createBox(410, 110);

        rect = new ClickableContainer() {
            @Override
            public boolean onInputEvent(@NonNull InputEvent event) {
                return isClickable && super.onInputEvent(event);
            }
        };
        rect.setDragTolerance(DimensionKt.getPx(50f));
        rect.setOnActionDown(() -> {
            rectBox.setColor(0.3f, 0.3f, 0.3f);
            rectBox.setAlpha(0.9f);
            return Unit.INSTANCE;
        });
        rect.setOnActionCancel(() -> {
            rectBox.setColor(0.2f, 0.2f, 0.2f);
            rectBox.setAlpha(0.5f);
            return Unit.INSTANCE;
        });
        rect.setOnActionUp(() -> {
            rectBox.setColor(0.2f, 0.2f, 0.2f);
            rectBox.setAlpha(0.5f);

            if (OnlineManager.getInstance().isStayOnline()) {
                new MessageDialog()
                    .setMessage(StringTable.get(com.osudroid.resources.R.string.dialog_visit_osudroid_profile_page))
                    .addButton("Yes", dialog -> {
                        new WebViewFragment().setURL(WebViewFragment.PROFILE_URL + OnlineManager.getInstance().getUserId()).show();
                        dialog.dismiss();
                        return null;
                    })
                    .addButton("No", dialog -> {
                        dialog.dismiss();
                        return null;
                    })
                    .show();
            }
            return Unit.INSTANCE;
        });
        rect.setSize(410, 110);
        rectBox.setColor(0.2f, 0.2f, 0.2f);
        rectBox.setAlpha(0.5f);
        rect.plusAssign(rectBox);
        plusAssign(rect);

        Box avatarFooter = createBox(110, 110);
        avatarFooter.setColor(0.2f, 0.2f, 0.2f);
        avatarFooter.setAlpha(0.8f);
        plusAssign(avatarFooter);

        rankText = ResourceManager.getInstance().getFont("CaptionFont").createText("#1");
        rankText.setAlignment(Anchor.TopRight);
        rankText.setColor(0.6f, 0.6f, 0.6f);
        rankText.setAlpha(0.9f);
        rankText.setScaleOrigin(Anchor.CenterLeft);
        rankText.setScale(1.7f);
        rankText.setPosition(390 + 10 - rankText.measure(LayoutConstraints.Unbounded).getX() * 1.7f, 55);
        onlineLayer.plusAssign(rankText);

        nameText = createText("CaptionFont", "Guest", 120, 5);
        onlineLayer.plusAssign(nameText);

        ppText = createText("smallFont", "Performance: 0pp", 120, 50);
        ppText.setColor(0.85f, 0.85f, 0.9f);
        onlineLayer.plusAssign(ppText);

        accText = createText("smallFont", "Accuracy: 0.00%", 120, 75);
        accText.setColor(0.85f, 0.85f, 0.9f);
        onlineLayer.plusAssign(accText);

        messageText = createText("CaptionFont", "Logging in...", 110, 5);
        messageLayer.plusAssign(messageText);

        submessageText = createText("smallFont", "Connecting to server...", 110, 60);
        messageLayer.plusAssign(submessageText);

        plusAssign(messageLayer);
        plusAssign(frontLayer);

    }

    /**
     * Sets whether the panel leads to the player's profile when it's pressed.
     */
    public void setClickable(boolean isClickable) {
        this.isClickable = isClickable;
    }

    private static Box createBox(float width, float height) {
        Box box = new Box();
        box.setSize(width, height);
        return box;
    }

    private static Text createText(String font, String text, float x, float y) {
        Text result = ResourceManager.getInstance().getFont(font).createText(text);
        result.setPosition(x, y);
        return result;
    }

    void setMessage(final String message, final String submessage) {
        messageText.setText(message);
        submessageText.setText(submessage);

        messageLayer.removeSelf();
        onlineLayer.removeSelf();
        plusAssign(messageLayer);
    }

    public void setInfo() {
        nameText.setText(OnlineManager.getInstance().getUsername());

        ppText.setText(String.format(Locale.US, "Performance: %,dpp", Math.round(OnlineManager.getInstance().getPP())));

        accText.setText(String.format("Accuracy: %.2f%%",
                OnlineManager.getInstance().getAccuracy() * 100f));
        rankText.setScale(1);
        rankText.setText(String.format("#%d", OnlineManager.getInstance().getRank()));
        rankText.setPosition(390 + 10 - rankText.measure(LayoutConstraints.Unbounded).getX() * 1.7f, 55);
        rankText.setScaleOrigin(Anchor.CenterLeft);
        rankText.setScale(1.7f);

        messageLayer.removeSelf();
        onlineLayer.removeSelf();
        plusAssign(onlineLayer);
    }

    public void setProfile(final String avatarTexName) {
        if (profileBanner != null) {
            profileBanner.removeSelf();
        }

        if (avatar != null) {
            avatar.removeSelf();
        }

        profileBanner = null;
        avatar = null;

        var profileBannerUrl = OnlineManager.getInstance().getProfileBannerURL();

        if (profileBannerUrl != null && !profileBannerUrl.isEmpty()) {
            var bannerTexture = ResourceManager.getInstance().getProfileBannerTextureIfLoaded(profileBannerUrl);

            if (bannerTexture != null) {
                profileBanner = new Sprite(bannerTexture);
                profileBanner.setSize(410, 110);
                profileBanner.setScaleType(ScaleType.Stretch);
                profileBanner.setColor(0.5f, 0.5f, 0.5f);
                frontLayer.plusAssign(profileBanner);
            }
        }

        if (avatarTexName == null) {
            return;
        }

        var avatarTexture = ResourceManager.getInstance().getAvatarTextureIfLoaded(avatarTexName);

        if (avatarTexture == null) {
            return;
        }

        avatar = new Sprite(avatarTexture);
        avatar.setSize(110, 110);
        avatar.setScaleType(ScaleType.Stretch);
        frontLayer.plusAssign(avatar);
    }
}
