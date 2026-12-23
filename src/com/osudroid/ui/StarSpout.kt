package com.osudroid.ui

import com.reco1l.verktex.texture.TextureReference
import com.reco1l.verktex.time.FrameClock
import com.reco1l.verktex.ui.ParticleSystem
import kotlin.random.Random

/**
 * The spouts of stars of the main menu at kiai time, as the old engine's particle system with a point emitter made
 * them: [minRate] to [maxRate] stars a second from ([emitterX], [emitterY]), the top left of a star there, each with a random
 * velocity and rotation and the same acceleration, growing from half to twice its size and fading out over a second.
 */
class StarSpout(
    texture: TextureReference,
    private val emitterX: Float,
    private val emitterY: Float,
    private val minVelocityX: Float,
    private val maxVelocityX: Float,
    private val minVelocityY: Float,
    private val maxVelocityY: Float,
    private val accelerationX: Float,
    private val accelerationY: Float,
    private val minRate: Float = 32f,
    private val maxRate: Float = 48f,
) : ParticleSystem(128) {

    /**
     * Whether stars are emitted.
     */
    @Volatile
    var isSpawnEnabled = false

    private var pending = 0f


    init {
        this.texture = texture
    }


    override fun onUpdate(clock: FrameClock) {
        super.onUpdate(clock)

        if (!isSpawnEnabled) {
            pending = 0f
            return
        }

        val region = texture?.region ?: return
        pending += clock.elapsedFrameTime * random(minRate, maxRate)

        while (pending >= 1f) {
            pending -= 1f

            emit(
                x = emitterX + region.displayWidth / 2f,
                y = emitterY + region.displayHeight / 2f,
                lifetime = 1f,
                velocityX = random(minVelocityX, maxVelocityX),
                velocityY = random(minVelocityY, maxVelocityY),
                accelerationX = accelerationX,
                accelerationY = accelerationY,
                startScale = 0.5f,
                endScale = 2f,
                startAlpha = 1f,
                endAlpha = 0f,
                rotation = random(0f, 360f),
            )
        }
    }

    private fun random(a: Float, b: Float) = a + Random.nextFloat() * (b - a)
}
