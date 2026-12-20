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
import com.reco1l.framework.Color4
import com.osudroid.utils.*
import com.osudroid.beatmaps.constants.HitObjectType
import kotlin.math.abs

class HUDBarHitErrorMeter : HUDHitErrorMeter() {

    private val expiredIndicators = SynchronizedPool<Indicator>(20)
    private val activeIndicators = mutableListOf<Indicator>()


    init {
        setSize(WIDTH, INDICATOR_HEIGHT)

        // Upstream drew the windows over each other, the inner ones clearing the depth buffer so that the outer ones
        // weren't drawn under them. Here each window is drawn only where the inner one isn't, on both sides.
        val greatWidth = WIDTH * (hitWindow.greatWindow / hitWindow.mehWindow).toFloat()
        val okWidth = WIDTH * (hitWindow.okWindow / hitWindow.mehWindow).toFloat()

        +(windowBox(greatColor, -greatWidth / 2f, greatWidth, CornerRadius.Zero))

        for (side in arrayOf(-1f, 1f)) {
            val okSideWidth = (okWidth - greatWidth) / 2f
            val mehSideWidth = (WIDTH - okWidth) / 2f
            val corner = (BAR_HEIGHT / 2).px

            +(windowBox(okColor, if (side < 0) -okWidth / 2f else greatWidth / 2f, okSideWidth, CornerRadius.Zero))
            +(windowBox(
                mehColor,
                if (side < 0) -WIDTH / 2f else okWidth / 2f,
                mehSideWidth,
                if (side < 0) CornerRadius(topLeft = corner, bottomLeft = corner) else CornerRadius(topRight = corner, bottomRight = corner)
            ))
        }

        // Indicator
        +(Box().apply {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(INDICATOR_WIDTH / 2, INDICATOR_HEIGHT)
        })
    }

    // A window's box, from the center at offsetX, in pixels.
    private fun windowBox(color: Color3, offsetX: Float, width: Float, radius: CornerRadius) = Box().apply {
        anchor = Anchor.Center
        origin = Anchor.CenterLeft
        this.color = color
        this.radius = radius
        alpha = 0.6f
        setSize(width, BAR_HEIGHT)
        x = offsetX.px
    }

    override fun addResult(type: HitObjectType, accuracy: Float, color: Color3) {
        if (type == HitObjectType.Spinner) {
            return
        }

        val accuracyMs = accuracy * 1000

        if (abs(accuracyMs) > hitWindow.mehWindow) {
            return
        }

        val indicator = expiredIndicators.acquire() ?: Indicator()

        indicator.x = ((WIDTH / 2f) * (accuracyMs / hitWindow.mehWindow.toFloat())).px
        indicator.alpha = 1f
        indicator.color = color

        if (indicator.parent == null) {
            +indicator
        }
        activeIndicators.add(indicator)
    }

    override fun onSeek() {
        // Note that this only clears current active indicators. While reconstructing indicators that should still be
        // active is possible, it is not worth the complexity.
        activeIndicators.forEach {
            if (!it.isRecycled) {
                it.removeSelf()
                expiredIndicators.release(it)
            }
        }
        activeIndicators.clear()
    }

    //region Indicator update

    override fun onUpdate(clock: FrameClock) {
        // Iterating a copy as expired indicators remove themselves.
        for (i in activeIndicators.indices.reversed()) {
            activeIndicators.getOrNull(i)?.updateIndicator()
        }
        super.onUpdate(clock)
    }

    //endregion


    // Upstream drew one shared box for every indicator, each is a box of its own here.
    private inner class Indicator : Box(), IPoolable {
        override var isRecycled = false

        init {
            anchor = Anchor.Center
            origin = Anchor.Center
            setSize(INDICATOR_WIDTH, INDICATOR_HEIGHT - 2f)
        }

        fun updateIndicator() {
            if (alpha > 0f) {
                alpha -= 0.005f
            }

            if (alpha <= 0f) {
                alpha = 0f
                removeSelf()
                expiredIndicators.release(this)
                activeIndicators.remove(this)
            }
        }
    }


    companion object {

        private const val WIDTH = 400f
        private const val BAR_HEIGHT = 10f
        private const val INDICATOR_HEIGHT = BAR_HEIGHT + 14f
        private const val INDICATOR_WIDTH = 4f

    }
}
