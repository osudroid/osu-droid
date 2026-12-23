package ru.nsu.ccfit.zuev.osu.game.cursor.trail;

import com.reco1l.verktex.data.Color4;
import com.reco1l.verktex.texture.TextureReference;
import com.reco1l.verktex.time.FrameClock;
import com.reco1l.verktex.ui.ParticleSystem;

import ru.nsu.ccfit.zuev.osu.game.GameHelper;
import ru.nsu.ccfit.zuev.osu.game.cursor.main.CursorSprite;
import ru.nsu.ccfit.zuev.skins.OsuSkin;

/**
 * The cursor's trail: particles emitted at the cursor's position, {@code spawnRate} a second while
 * spawning is enabled, each fading out in 0.1 seconds.
 */
public class CursorTrail extends ParticleSystem {
    private static final float FADE_DURATION = 0.1f;

    private final CursorSprite cursor;
    private final int spawnRate;
    private float spawnAccumulator;
    private boolean spawnEnabled;
    private float centerX, centerY;

    public CursorTrail(int spawnRate, TextureReference pTextureRegion, CursorSprite cursor) {
        // As many particles as the old system kept, one second of them.
        super(Math.max(1, spawnRate));

        this.cursor = cursor;
        this.spawnRate = spawnRate;
        setTexture(pTextureRegion);
    }

    public void setParticlesSpawnEnabled(boolean enabled) {
        spawnEnabled = enabled;
        if (!enabled) {
            spawnAccumulator = 0;
        }
    }

    public void setCenter(float x, float y) {
        centerX = x;
        centerY = y;
    }

    public void update() {
        // The rotation is given to each particle as it's emitted.
    }

    @Override
    protected void onUpdate(FrameClock clock) {
        if (spawnEnabled) {
            spawnAccumulator += clock.getElapsedFrameTime() * spawnRate;

            int count = (int) spawnAccumulator;
            spawnAccumulator -= count;

            // Cancelling the speed multiplier for the trail: the alpha goes from the speed multiplier to 0 in
            // 0.1 seconds, and particles expire after 0.1 seconds times the speed multiplier.
            float speed = GameHelper.getSpeedMultiplier();
            float lifetime = Math.min(FADE_DURATION * speed, FADE_DURATION);
            float endAlpha = Math.max(0f, speed * (1 - lifetime / FADE_DURATION));
            float scale = cursor.baseSize;
            float rotation = OsuSkin.get().isRotateCursorTrail() ? cursor.getRotationZ() : 0f;

            for (int i = 0; i < count; i++) {
                emit(centerX, centerY, lifetime, 0f, 0f, 0f, 0f, scale, scale, speed, endAlpha, rotation, 0f, Color4.White);
            }
        }

        super.onUpdate(clock);
    }
}
