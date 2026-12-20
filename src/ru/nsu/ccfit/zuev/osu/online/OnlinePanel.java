package ru.nsu.ccfit.zuev.osu.online;

import com.edlplan.ui.fragment.WebViewFragment;
import com.osudroid.ui.AreaTouch;
import com.osudroid.ui.ComponentExtensions;
import com.osudroid.ui.Components;
import com.osudroid.ui.TouchContainer;
import com.reco1l.osu.ui.MessageDialog;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.input.PointerEvent;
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

    public TouchContainer rect;

    private final Text rankText, nameText, ppText, accText;
    private final Text messageText, submessageText;
    private Sprite profileBanner = null;
    private Sprite avatar = null;

    public OnlinePanel() {
        // The old engine's rectangle drew itself in its color: a box under a touchable container here, as a
        // container's color would tint what's over it too.
        final Box rectBox = createBox(410, 110);

        rect = new TouchContainer() {
            boolean moved = false;
            float dx = 0, dy = 0;

            @Override
            public boolean onAreaTouched(final PointerEvent pSceneTouchEvent, final float pTouchAreaLocalX, final float pTouchAreaLocalY) {
                if (AreaTouch.isActionDown(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(rectBox, 0.3f, 0.3f, 0.3f, 0.9f);
                    moved = false;
                    dx = pTouchAreaLocalX;
                    dy = pTouchAreaLocalY;
                    return true;
                }
                if (AreaTouch.isActionUp(pSceneTouchEvent)) {
                    ComponentExtensions.setColor(rectBox, 0.2f, 0.2f, 0.2f, 0.5f);
                    if (!moved && OnlineManager.getInstance().isStayOnline()) {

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
                    return true;
                }
                if (AreaTouch.isActionMove(pSceneTouchEvent)
                        && Math.hypot(pTouchAreaLocalX - dx, pTouchAreaLocalY - dy) > 50) {
                    moved = true;
                    ComponentExtensions.setColor(rectBox, 0.2f, 0.2f, 0.2f, 0.5f);
                }
                return false;
            }
        };
        rect.setSize(410, 110);
        ComponentExtensions.setColor(rectBox, 0.2f, 0.2f, 0.2f, 0.5f);
        rect.plusAssign(rectBox);
        plusAssign(rect);

        Box avatarFooter = createBox(110, 110);
        ComponentExtensions.setColor(avatarFooter, 0.2f, 0.2f, 0.2f, 0.8f);
        plusAssign(avatarFooter);

        rankText = ResourceManager.getInstance().getFont("CaptionFont").createText("#1");
        rankText.setAlignment(Anchor.TopRight);
        ComponentExtensions.setColor(rankText, 0.6f, 0.6f, 0.6f, 0.9f);
        rankText.setScaleOrigin(Anchor.CenterLeft);
        rankText.setScale(1.7f);
        ComponentExtensions.measureNow(rankText);
        rankText.setPosition(390 + 10 - Components.getWidthScaled(rankText), 55);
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
        ComponentExtensions.measureNow(rankText);
        rankText.setPosition(390 + 10 - Components.getWidth(rankText) * 1.7f, 55);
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
