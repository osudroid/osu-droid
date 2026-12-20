package com.acivev.ui

import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import android.content.Context
import com.acivev.utils.DevicePerformanceUtil
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.ResourceManager
import java.util.Calendar
import kotlin.random.Random

/**
 * A particle system emitting particles at a random rate between [minRate] and [maxRate] per second while
 * [isSpawnEnabled], as AndEngine's particle systems did. Each particle is set up by [emitParticle].
 */
private class RateParticleSystem(
    private val minRate: Float,
    private val maxRate: Float,
    maxParticles: Int,
    private val emitParticle: ParticleSystem.() -> Unit
) : ParticleSystem(maxParticles) {

    var isSpawnEnabled = true

    private var pending = 0f

    override fun onUpdate(clock: FrameClock) {
        if (isSpawnEnabled) {
            pending += (minRate + Random.nextFloat() * (maxRate - minRate)) * clock.elapsedFrameTime

            while (pending >= 1f) {
                emitParticle()
                pending--
            }
        }
        super.onUpdate(clock)
    }
}

private fun randomIn(min: Float, max: Float) = min + Random.nextFloat() * (max - min)

// Upstream's modifiers applied over a window of the particles' life, Verktex interpolates over their whole life.

fun addSnowfall(scene: Scene, context: Context) {
    val snowflakeTexture = ResourceManager.getInstance().loadHighQualityAsset("snow", "snow.png")

    val isLowEndDevice = DevicePerformanceUtil.isLowEndDevice(context)
    val maxParticles = if (isLowEndDevice) 15 else 75

    val snowParticleSystem = RateParticleSystem(10f, 15f, maxParticles) {
        emit(
            // Random horizontal position across the screen
            x = Random.nextFloat() * Config.getRES_WIDTH(),
            y = 0f,
            // Random lifetime between 1 to 7 seconds
            lifetime = randomIn(1f, 7f),
            // Random horizontal and vertical speed
            velocityX = randomIn(-50f, 50f),
            velocityY = randomIn(100f, 300f),
            // Gravity effect
            accelerationY = 10f,
            // Random size from .2 to .8
            startScale = 0.2f,
            endScale = 0.8f,
            // Fade out
            startAlpha = 1f,
            endAlpha = 0f,
            // Random rotation
            rotation = randomIn(0f, 360f)
        )
    }.apply {
        texture = snowflakeTexture
    }

    scene += snowParticleSystem
}

fun addFireworks(scene: Scene, context: Context) {
    val rocketTexture = ResourceManager.getInstance().loadHighQualityAsset("firework_rocket", "firework_rocket.png")
    val explosionTexture1 = ResourceManager.getInstance().loadHighQualityAsset("firework_explosion1", "firework_explosion1.png")
    val explosionTexture2 = ResourceManager.getInstance().loadHighQualityAsset("firework_explosion2", "firework_explosion2.png")
    val explosionTexture3 = ResourceManager.getInstance().loadHighQualityAsset("firework_explosion3", "firework_explosion3.png")

    val explosionTextures = listOf(explosionTexture1, explosionTexture2, explosionTexture3)

    val isLowEndDevice = DevicePerformanceUtil.isLowEndDevice(context)
    val maxParticles = if (isLowEndDevice) 10 else 25

    val colors = listOf(
        Color3(1.0f, 0.84f, 0.0f),   // Gold
        Color3(1.0f, 0.0f, 0.0f),    // Red
        Color3(0.0f, 0.5f, 1.0f),    // Blue
        Color3(0.0f, 1.0f, 0.0f),    // Green
        Color3(0.8f, 0.0f, 1.0f),    // Purple
        Color3(1.0f, 0.5f, 0.0f),    // Orange
        Color3(1.0f, 1.0f, 1.0f)     // White
    )

    fun launchSingleFirework() {
        // Random launch position along bottom of screen
        val launchX = (Random.nextFloat() * Config.getRES_WIDTH() * 0.9f) + (Config.getRES_WIDTH() * 0.05f)
        val launchY = Config.getRES_HEIGHT() * 0.9f

        // Explosion height (top area)
        val explosionY = Config.getRES_HEIGHT() * 0.2f

        // Trail effect
        val trailSystem = RateParticleSystem(2f, 5f, 10) {
            emit(
                x = launchX,
                y = launchY,
                // Random lifetime between .3 to .6 seconds
                lifetime = randomIn(0.3f, 0.6f),
                // Random horizontal and vertical speed
                velocityX = randomIn(-20f, 20f),
                velocityY = randomIn(-800f, -600f),
                // Random size from .8 to .3
                startScale = 0.8f,
                endScale = 0.3f,
                // Fade out
                startAlpha = 1f,
                endAlpha = 0f
            )
        }.apply {
            texture = rocketTexture
            blendMode = BlendMode.Additive
        }

        // Explosion effect (burst at top)
        scene.delay(0.8f).after {
            trailSystem.isSpawnEnabled = false

            val explosionSystem = RateParticleSystem(maxParticles.toFloat(), maxParticles.toFloat(), maxParticles) {
                emit(
                    x = launchX,
                    y = explosionY,
                    lifetime = randomIn(0.8f, 1.5f),
                    velocityX = randomIn(-400f, 400f),
                    velocityY = randomIn(-400f, 400f),
                    accelerationX = -50f,
                    accelerationY = 50f,
                    startScale = 0.6f,
                    endScale = 0.1f,
                    startAlpha = 1f,
                    endAlpha = 0f,
                    // Random color
                    color = colors.random().alpha(1f)
                )
            }.apply {
                texture = explosionTextures.random()
                blendMode = BlendMode.Additive
            }

            scene.add(1.coerceAtMost(scene.childCount), explosionSystem)

            scene.delay(2f).after {
                trailSystem.removeSelf()
                explosionSystem.removeSelf()
            }
        }

        //I intentionally want the trail to be visible, so that it is visible before the logo.
        scene += trailSystem
    }

    fun scheduleNextFirework() {
        // Random delay between 1.5 and 4 seconds
        val randomDelay = 1.5f + Random.nextFloat() * 2.5f

        scene.delay(randomDelay).after {
            launchSingleFirework()
            scheduleNextFirework()
        }
    }

    launchSingleFirework()
    scheduleNextFirework()
}


// Check if current date is within the snowfall period (Dec 15 - Jan 6), excluding fireworks time
fun addSnowfallWithPeriod(scene: Scene, context: Context) {
    val calendar = Calendar.getInstance()
    val month = calendar.get(Calendar.MONTH)
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val hour = calendar.get(Calendar.HOUR_OF_DAY)

    // Check if it's fireworks period (January 1st, 00:00 to 20:00)
    val isFireworksPeriod = (month == Calendar.JANUARY && day == 1 && hour < 20)

    // December is month 11 (January is month 0)
    val isSnowfallPeriod = (month == Calendar.DECEMBER && day >= 15)
            || (month == Calendar.JANUARY && day <= 6)

    // Show snowfall only if it's snowfall period
    if (!isSnowfallPeriod || isFireworksPeriod) {
        return  // Don't show snowfall outside the period or during fireworks
    }

    addSnowfall(scene, context)
}

// Check if current date is January 1st within 20hrs
fun addFireworksWithPeriod(scene: Scene, context: Context) {
    val calendar = Calendar.getInstance()
    val month = calendar.get(Calendar.MONTH)
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val hour = calendar.get(Calendar.HOUR_OF_DAY)

    // January 1st (January is month 0), first 20 hours (00:00 to 20:00)
    val isFireworksPeriod = (month == Calendar.JANUARY && day == 1 && hour < 20)

    if (!isFireworksPeriod) {
        return  // Don't show fireworks outside the period
    }

    addFireworks(scene, context)
}