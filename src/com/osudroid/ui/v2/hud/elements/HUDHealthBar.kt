package com.osudroid.ui.v2.hud.elements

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
import com.reco1l.framework.*
import com.osudroid.ui.v2.hud.HUDElement
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.osu.scoring.*
import ru.nsu.ccfit.zuev.skins.*

class HUDHealthBar : HUDElement() {

    private val fill: AnimatedSprite

    // Upstream hid the part of the fill past the health with a box clearing the depth buffer, it's clipped here.
    private val fillClip: Container

    private val marker: Sprite
    private val explode: Sprite

    private val markerNormalTexture: TextureReference?
    private val markerDangerTexture: TextureReference?
    private val markerSuperDangerTexture: TextureReference?

    private val isNewStyle: Boolean

    private val fillWidth: Float
    private val fillHeight: Float

    // The width of the fill that is hidden.
    private var clearWidth = 0f

    private var lastHP = 0f


    init {

        val backgroundTexture = ResourceManager.getInstance().getTexture("scorebar-bg")
        val markerTexture = ResourceManager.getInstance().getTextureIfLoaded("scorebar-marker")

        // the marker lookup to decide which display style must be performed on the source of the bg, which is the most common element.
        isNewStyle = markerTexture != null

        // background implementation is the same for both versions.
        +(Sprite().apply { texture = backgroundTexture })

        val frames = ResourceManager.getInstance().getFrames("scorebar-colour", true)
        val firstFrame = frames.value.firstOrNull()?.region

        fill = AnimatedSprite(frames, OsuSkin.get().animationFramerate)
        fill.scaleType = ScaleType.Stretch

        // Preserve the first frame size.
        fillWidth = firstFrame?.displayWidth ?: 0f
        fillHeight = firstFrame?.displayHeight ?: 0f
        fill.setSize(fillWidth, fillHeight)

        fillClip = Container()
        fillClip.clipping = ClipMode.Bounds
        // The fill is cut as the clip gets narrower, not squashed.
        fillClip.limitsChildren = false
        fillClip.setSize(fillWidth, fillHeight)
        fillClip += fill
        +(fillClip)

        marker = Sprite()
        marker.origin = Anchor.Center
        marker.blendMode = BlendMode.Additive
        +(marker)

        explode = Sprite()
        explode.origin = Anchor.Center
        explode.blendMode = BlendMode.Additive
        explode.alpha = 0f
        +(explode)

        if (isNewStyle) {
            fillClip.setPosition(7.5f * 1.6f, 7.8f * 1.6f)

            marker.texture = markerTexture
            explode.texture = markerTexture

            markerNormalTexture = null
            markerDangerTexture = null
            markerSuperDangerTexture = null
        } else {
            fillClip.setPosition(3f * 1.6f, 10f * 1.6f)

            markerNormalTexture = ResourceManager.getInstance().getTextureIfLoaded("scorebar-ki")
            markerDangerTexture = ResourceManager.getInstance().getTextureIfLoaded("scorebar-kidanger")
            markerSuperDangerTexture = ResourceManager.getInstance().getTextureIfLoaded("scorebar-kidanger2")

            marker.texture = markerNormalTexture
            explode.texture = markerNormalTexture
        }

        invalidateMeasure()
    }


    override fun onGameplayUpdate(game: GameScene, secondsElapsed: Float) {
        val hp = game.stat.hp

        clearWidth = Interpolation.floatAt(secondsElapsed.coerceIn(0f, 0.2f), clearWidth, (1f - hp) * fillWidth, 0f, 0.2f, Easing.OutQuint)
        fillClip.setSize(fillWidth - clearWidth, fillHeight)

        val fillX = fillClip.position.x
        val fillY = fillClip.position.y

        marker.setPosition(fillX + fillWidth - clearWidth, fillY + if (isNewStyle) fillHeight / 2 else 0f)
        explode.setPosition(fillX + fillWidth - clearWidth, fillY + if (isNewStyle) fillHeight / 2 else 0f)

        if (hp > lastHP) {
            bulge()
        }

        lastHP = hp

        if (isNewStyle) {

            applyFillColor(hp)
            marker.blendMode = if (hp < EPIC_CUTOFF) BlendMode.Alpha else BlendMode.Additive

        } else {

            marker.texture = when {
                hp < 0.2f -> markerSuperDangerTexture
                hp < EPIC_CUTOFF -> markerDangerTexture
                else -> markerNormalTexture
            }

        }
    }

    override fun onNoteHit(statistics: StatisticV2) {
        flash(statistics.hp)
    }

    override fun onBreakStateChange(isBreak: Boolean) {
        forEach { it.isVisible = !isBreak }
    }


    private fun flash(hp: Float) {

        val isEpic = hp >= EPIC_CUTOFF

        bulge()

        explode.clearTransforms()
        explode.blendMode = if (isEpic) BlendMode.Additive else BlendMode.Alpha
        explode.alpha = 1f
        explode.scale = 1f

        explode.scaleTo(if (isEpic) 2f else 1.6f, 0.12f)
        explode.fadeOut(0.12f)
    }

    private fun bulge() {
        marker.clearTransforms()
        marker.scale = 1.4f
        marker.scaleTo(1f, 0.2f, Easing.OutQuad)
    }

    private fun applyFillColor(hp: Float) {
        // Interpolated per channel instead of through Colors.interpolateNonLinear,
        // which allocates a Color4 every frame.
        val red: Float
        val greenBlue: Float

        when {
            // Black to red.
            hp < 0.2f -> {
                red = Interpolation.floatAt(0.2f - hp, 0f, 1f, 0f, 0.2f)
                greenBlue = 0f
            }

            // White to black.
            hp < EPIC_CUTOFF -> {
                red = Interpolation.floatAt(0.5f - hp, 1f, 0f, 0f, 0.5f)
                greenBlue = red
            }

            else -> {
                red = 1f
                greenBlue = 1f
            }
        }

        fill.setColor(red, greenBlue, greenBlue)
        marker.setColor(red, greenBlue, greenBlue)
    }

    companion object {

        const val EPIC_CUTOFF = 0.5f

    }

}