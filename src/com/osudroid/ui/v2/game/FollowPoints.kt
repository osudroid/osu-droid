package com.osudroid.ui.v2.game

import com.osudroid.beatmaps.hitobjects.HitObject
import com.osudroid.utils.IPoolable
import com.osudroid.utils.SynchronizedPool
import com.osudroid.utils.updateThread
import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.ui.control.*
import com.reco1l.verktex.ui.form.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.skins.OsuSkin
import kotlin.math.*

object FollowPointConnection {


    private const val SPACING = 32

    private const val PREEMPT = 800

    private val pool = SynchronizedPool<IPoolable>(20)

    private fun obtainFollowPoint(): Sprite {
        val sprite = pool.acquire()

        if (sprite != null) {
            return sprite as Sprite
        }

        return if (ResourceManager.getInstance().isTextureLoaded("followpoint-0")) {
            PoolableAnimatedFollowPoint(
                ResourceManager.getInstance().getFrames("followpoint", true).value,
                OsuSkin.get().animationFramerate
            ).also {
                it.isLoop = false
                it.applyMaxSize()
            }
        } else {
            PoolableFollowPoint(ResourceManager.getInstance().getTexture("followpoint")).also { it.applyMaxSize() }
        }
    }

    private val expire = OnTransformFinished { fp ->
        updateThread {
            val poolable = fp as IPoolable

            // `clearAll` may have already recycled this follow point, so we need to check if it's already recycled
            // before releasing it again.
            if (poolable.isRecycled) {
                return@updateThread
            }

            fp.removeSelf()
            (fp as FollowPoint).reset()
            pool.release(poolable)
        }
    }


    private fun Sprite.applyMaxSize() {
        // Reference: https://github.com/ppy/osu/blob/0811de728e4205a45e485d53ccdaf19a937c6033/osu.Game.Rulesets.Osu/Skinning/Legacy/OsuLegacySkinTransformer.cs#L95-L97
        // Cropped from the center.
        scaleType = ScaleType.None
        maxWidth = (HitObject.OBJECT_RADIUS.toInt() * 2).toFloat().px
        maxHeight = HitObject.OBJECT_RADIUS.toInt().toFloat().px
    }

    @JvmStatic
    fun clearAll(scene: Container) {
        for (i in scene.childCount - 1 downTo 0) {
            val child = scene[i]

            if (child is PoolableFollowPoint || child is PoolableAnimatedFollowPoint) {
                child.clearTransforms()
                child.removeSelf()
                (child as FollowPoint).reset()
                pool.release(child as IPoolable)
            }
        }
    }

    @JvmStatic
    fun renew(size: Int) {
        pool.clear()
        val isAnimated = ResourceManager.getInstance().isTextureLoaded("followpoint-0")

        repeat(size) {
            pool.release(
                if (isAnimated) PoolableAnimatedFollowPoint(ResourceManager.getInstance().getFrames("followpoint", true).value, OsuSkin.get().animationFramerate)
                else PoolableFollowPoint(ResourceManager.getInstance().getTexture("followpoint"))
            )
        }
    }

    @JvmStatic
    fun addConnection(scene: Container, start: HitObject, end: HitObject) {

        // Reference: https://github.com/ppy/osu/blob/7bc8908ca9c026fed1d831eb6e58df7624a8d614/osu.Game.Rulesets.Osu/Objects/Drawables/Connections/FollowPointConnection.cs

        val scale = start.screenSpaceGameplayScale
        val startTime = (start.endTime / 1000f).toFloat()

        val startPosition = start.screenSpaceGameplayStackedEndPosition
        val endPosition = end.screenSpaceGameplayStackedPosition

        val distanceX = endPosition.x - startPosition.x
        val distanceY = endPosition.y - startPosition.y
        val rotation = atan2(distanceY, distanceX) * (180f / Math.PI).toFloat()

        // HitObject.timeFadeIn may be modified by mods, but reference uses the unmodified version (which is 400ms).
        val endFadeInTime = 0.4f
        val duration = (end.startTime - start.endTime).toFloat() / 1000f

        // Preempt time can go below 800ms. Normally, this is achieved via the DT mod which uniformly speeds up all animations game wide regardless of AR.
        // This uniform speedup is hard to match 1:1, however we can at least make AR>10 (via mods) feel good by extending the upper linear preempt function.
        // Note that this doesn't exactly match the AR>10 visuals as they're classically known, but it feels good.
        val preempt = PREEMPT * min(1.0, start.timePreempt / HitObject.PREEMPT_MIN).toFloat() / 1000f

        // Since the unit of spacing is in osu!pixels, we cannot directly port the reference code. As such, we need to
        // approach it with another method. We use the distance between the start and end positions in osu!pixels to
        // determine the amount of sprites to spawn, and then map them into gameplay positions in pixels.
        val osuPixelsStartPosition = start.difficultyStackedEndPosition
        val osuPixelsEndPosition = end.difficultyStackedPosition

        val osuPixelsDistance = osuPixelsEndPosition.getDistance(osuPixelsStartPosition).toInt()

        var d = (SPACING * 1.5f).toInt()
        while (d < osuPixelsDistance - SPACING) {

            val fraction = d.toFloat() / osuPixelsDistance

            val pointStartX = startPosition.x + distanceX * (fraction - 0.1f)
            val pointStartY = startPosition.y + distanceY * (fraction - 0.1f)

            val pointEndX = startPosition.x + distanceX * fraction
            val pointEndY = startPosition.y + distanceY * fraction

            val fadeOutTime = startTime + fraction * duration
            val fadeInTime = fadeOutTime - preempt

            val fp = obtainFollowPoint()

            fp.clearTransforms()
            fp.setPosition(pointStartX, pointStartY)
            fp.scale = 1.5f * scale
            fp.origin = Anchor.Center
            fp.rotationZ = rotation
            fp.alpha = 0f

            scene.add(0, fp)

            fp.transformsAt(fadeInTime) {
                fadeIn(endFadeInTime)
                scaleTo(scale, endFadeInTime, Easing.OutQuad)
                // Verktex moves the translation: from the start position to the end one.
                translateTo(pointEndX - pointStartX, pointEndY - pointStartY, endFadeInTime, Easing.OutQuad)

                delay(fadeOutTime - fadeInTime)
                fadeOut(endFadeInTime)
                after(expire)
            }

            d += SPACING
        }
    }

    // Upstream reset the entity as it's released to the pool; the properties set again when it's obtained are reset here.
    private interface FollowPoint : IPoolable {
        fun reset()
    }

    private class PoolableFollowPoint(texture: TextureReference? = null) : Sprite(texture), FollowPoint {
        override var isRecycled = false

        override fun reset() {
            resetAnimatedState()
        }
    }

    private class PoolableAnimatedFollowPoint(
        frames: List<TextureReference>,
        framePerSecond: Float
    ) : AnimatedSprite(frames, framePerSecond), FollowPoint {
        override var isRecycled = false

        override fun reset() {
            resetAnimatedState()
            stop()
            play()
        }
    }
}
