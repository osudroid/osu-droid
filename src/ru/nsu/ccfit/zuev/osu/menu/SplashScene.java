package ru.nsu.ccfit.zuev.osu.menu;

import com.reco1l.verktex.data.Padding;
import static com.reco1l.verktex.ui.TransformsKt.fadeIn;
import static com.reco1l.verktex.ui.TransformsKt.fadeOut;
import static com.reco1l.verktex.ui.TransformsKt.scaleYTo;

import com.osudroid.ui.Components;
import com.osudroid.utils.Execution;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.math.Easing;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.Scene;
import com.reco1l.verktex.ui.Sprite;
import com.reco1l.verktex.ui.text.Text;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;

/**
 * Created by Fuuko on 2015/4/25.
 */
public class SplashScene {

    public static final SplashScene INSTANCE = new SplashScene();
    private final Scene scene;
    private Text infoText;
    private Text progressText;
    private Sprite mLoading;
    private boolean mStarting = true;

    public SplashScene() {
        scene = new Scene() {
            @Override
            protected void onUpdate(FrameClock clock) {
                super.onUpdate(clock);
                SplashScene.this.onUpdate(clock.getElapsedFrameTime());
            }
        };
        // Drawn under the display's cutouts, as the old engine's scenes were.
        scene.setPadding(Padding.Companion.getZero());
        initializeLoading();
        initializeProgress();
        initializeInfo();
    }

    private void initializeLoading() {
        var loadTex = ResourceManager.getInstance().getTexture("loading_start");

        mLoading = new Sprite(loadTex);
        mLoading.setPosition((Config.getRES_WIDTH() - loadTex.getDisplayWidth()) / 2f, (Config.getRES_HEIGHT() - loadTex.getDisplayHeight()) / 2f);
        mLoading.setRotationOrigin(Anchor.Center);
        mLoading.setScale(0.4f);
        mLoading.setAlpha(0);

        scene.plusAssign(mLoading);
    }

    private void initializeInfo() {
        infoText = ResourceManager.getInstance().getFont("font").createText("");
        infoText.setAlignment(Anchor.TopCenter);
        infoText.setPosition((Config.getRES_WIDTH() - Components.getWidth(infoText)) / 2, Config.getRES_HEIGHT() - Components.getHeight(infoText) - 20);
        infoText.setAlpha(0);
        infoText.setScale(0.6f);
        scene.plusAssign(infoText);
    }

    public Scene getScene() { return scene; }

    public void playWelcomeAnimation()
    {
        mStarting = false;

        Execution.updateThread(() -> fadeOut(mLoading, 0.2f));

        // ChangeableText isn't compatible with animations unfortunately
        Execution.updateThread(() -> {
            infoText.removeSelf();
            progressText.removeSelf();
        });

        try
        {
            Thread.sleep(220);
        }
        catch (InterruptedException ignored)
        {
        }

        var welcomeTex = ResourceManager.getInstance().getTexture("welcome");
        var welcomeSprite = new Sprite(welcomeTex);

        var welcomeSound = ResourceManager.getInstance().getSound("welcome");
        var welcomePiano = ResourceManager.getInstance().getSound("welcome_piano");

        welcomeSprite.setPosition((Config.getRES_WIDTH() - welcomeTex.getDisplayWidth()) / 2f, (Config.getRES_HEIGHT() - welcomeTex.getDisplayHeight()) / 2f);
        welcomeSprite.setAlpha(0);
        welcomeSprite.setScaleY(0);

        Execution.updateThread(() -> {
            scene.plusAssign(welcomeSprite);

            fadeIn(welcomeSprite, 2.5f);
            scaleYTo(welcomeSprite, 1f, 0.25f)
                    .then()
                    .scaleTo(1.1f, 2.25f, Easing.None);
        });

        welcomeSound.play();
        welcomePiano.play();
    }

    private void initializeProgress() {
        progressText = ResourceManager.getInstance().getFont("font").createText("0 %");
        progressText.setAlignment(Anchor.TopCenter);
        progressText.setPosition((Config.getRES_WIDTH() - Components.getWidth(progressText)) / 2f, (Config.getRES_HEIGHT() + Components.getHeight(mLoading)) / 2f - Components.getHeight(mLoading) / 4f);
        progressText.setAlpha(0);
        progressText.setScale(0.5f);
        scene.plusAssign(progressText);
    }

    public void onUpdate(float pSecondsElapsed) {
        // A turn every 2 seconds.
        mLoading.setRotationZ((mLoading.getRotationZ() + 180f * pSecondsElapsed) % 360f);

        float progress = GlobalManager.getInstance().getLoadingProgress();
        if (mStarting)
        {
            mLoading.setAlpha(Math.min(1f, mLoading.getAlpha() + 0.1f));
        }

        progressText.setText(String.format("%.0f %%", progress));
        progressText.setPosition((Config.getRES_WIDTH() - Components.getWidth(progressText)) / 2f, (Config.getRES_HEIGHT() + Components.getHeight(mLoading)) / 2f - Components.getHeight(mLoading) / 4f);

        if (GlobalManager.getInstance().getInfo() != null) {
            infoText.setText(GlobalManager.getInstance().getInfo());
            infoText.setPosition((Config.getRES_WIDTH() - Components.getWidth(infoText)) / 2, Config.getRES_HEIGHT() - Components.getHeight(infoText) - 20);
        }
    }
}
