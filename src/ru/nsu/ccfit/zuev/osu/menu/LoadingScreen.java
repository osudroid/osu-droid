package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.data.Padding;
import com.osudroid.ui.Scenes;
import android.annotation.SuppressLint;

import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.data.Color3;
import com.reco1l.verktex.texture.TextureReference;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.data.Background;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.data.ScaleType;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.text.Text;

import java.util.ArrayList;

import ru.nsu.ccfit.zuev.osu.*;

public class LoadingScreen {
    private final LoadingScene scene;
    private final Text logText;
    private final Sprite circle;
    private float percentage;

    public LoadingScreen() {
        ArrayList<String> toastLoggerLog = ToastLogger.getLog();

        if (toastLoggerLog != null) {
            toastLoggerLog.clear();
        }

        scene = new LoadingScene(this);
        // The background is as wide as the screen and can be taller.
        scene.setLimitsChildren(false);

        final TextureReference tex = ResourceManager.getInstance().getTexture("menu-background");
        if (tex != null) {
            float height = tex.getRegion().getDisplayHeight();
            height *= Config.getRES_WIDTH()
                    / tex.getRegion().getDisplayWidth();
            final Sprite menuBg = new Sprite(tex);
            menuBg.setPosition(0, (Config.getRES_HEIGHT() - height) / 2);
            menuBg.setSize(Config.getRES_WIDTH(), height);
            menuBg.setScaleType(ScaleType.Stretch);
            scene.plusAssign(menuBg);
        } else {
            scene.setBackground(new Background.Color(new Color3(70 / 255f, 129 / 255f, 252 / 255f).alpha(1f)));
        }

        final TextureReference loadingTexture = ResourceManager.getInstance()
                .getTexture("loading-title");
        final Sprite loadingTitle = new Sprite(loadingTexture);
        loadingTitle.setSize(Config.getRES_WIDTH(), loadingTexture.getRegion().getDisplayHeight());
        loadingTitle.setScaleType(ScaleType.Stretch);
        scene.plusAssign(loadingTitle);

        logText = ResourceManager.getInstance().getFont("logFont").createText("");
        logText.setOrigin(Anchor.TopCenter);
        logText.setPosition(Config.getRES_WIDTH() / 2f, Config.getRES_HEIGHT() - Utils.toRes(100));
        scene.plusAssign(logText);
        ToastLogger.setPercentage(-1);
        percentage = -1;

        circle = new Sprite(ResourceManager.getInstance().getTexture("loading"));
        circle.setOrigin(Anchor.Center);
        circle.setPosition(Config.getRES_WIDTH() / 2f, Config.getRES_HEIGHT() / 2f);
        scene.plusAssign(circle);
    }

    public Scene getScene() {
        return scene;
    }

    public void show() {
        Scenes.setScene(scene);
    }

    @SuppressLint("DefaultLocale")
    public void onUpdate(final float pSecondsElapsed) {
        // A turn every 2 seconds.
        circle.setRotationZ((circle.getRotationZ() + 180f * pSecondsElapsed) % 360f);

        if (ToastLogger.getPercentage() != percentage) {
            percentage = ToastLogger.getPercentage();
            logText.setText(String.format("%d%%", (int) percentage));
        }
    }


    public void reset() {
        // TODO Auto-generated method stub
    }


    public static class LoadingScene extends Scene {
        private final LoadingScreen screen;

        public LoadingScene(LoadingScreen screen) {
            this.screen = screen;
            setPadding(Padding.Companion.getZero());
        }

        @Override
        protected void onUpdate(FrameClock clock) {
            super.onUpdate(clock);
            screen.onUpdate(clock.getElapsedFrameTime());
        }
    }
}
