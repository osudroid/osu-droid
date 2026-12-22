package ru.nsu.ccfit.zuev.osu.game.cursor.main;

import com.osudroid.ui.Components;
import com.reco1l.verktex.data.Anchor;
import com.reco1l.verktex.graphics.Texture;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.container.Container;

import ru.nsu.ccfit.zuev.osu.Config;
import ru.nsu.ccfit.zuev.osu.GlobalManager;
import ru.nsu.ccfit.zuev.osu.ResourceManager;
import ru.nsu.ccfit.zuev.osu.game.cursor.trail.CursorTrail;

public class CursorEntity extends Container {
    protected final CursorSprite cursorSprite;
    private CursorTrail trail = null;
    private boolean isShowing = false;

    public CursorEntity() {
        cursorSprite = new CursorSprite();

        if (Config.isUseParticles()) {
            Texture.Region trailTex = ResourceManager.getInstance().getTexture("cursortrail");

            var spawnRate = (int) (GlobalManager.getInstance().getMainActivity().getRefreshRate() * 2);

            trail = new CursorTrail(spawnRate, trailTex, cursorSprite);
            trail.setParticlesSpawnEnabled(false);
        }

        plusAssign(cursorSprite);
        // Placed by its center: the container is as large as the sprite, where upstream's entity had no size.
        setOrigin(Anchor.Center);
        setVisible(false);
    }

    public void setShowing(boolean showing) {
        isShowing = showing;
        setVisible(showing);
        if (trail != null)
            trail.setParticlesSpawnEnabled(showing);
    }

    public void click() {
        cursorSprite.handleClick();
    }

    public void update(float pSecondsElapsed) {
        if (isShowing) {
            cursorSprite.update(pSecondsElapsed);

            if (trail != null) {
                trail.update();
            }
        }
    }

    public void attachToScene(Container fgScene) {
        if (trail != null) {
            fgScene.plusAssign(trail);
        }
        fgScene.plusAssign(this);
    }

    @Override
    protected void onUpdate(FrameClock clock) {
        super.onUpdate(clock);

        // The trail follows the cursor wherever it's moved from, including the auto cursor's transforms.
        if (trail != null) {
            trail.setCenter(Components.getX(this), Components.getY(this));
        }
    }
}
