package com.osudroid.ui.v2

import com.edlplan.framework.easing.Easing
import com.osudroid.ui.OsuColors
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
import com.rian.framework.RollingDoubleCounter
import kotlin.math.abs
import ru.nsu.ccfit.zuev.osu.ResourceManager

/**
 * A badge for displaying star ratings. Automatically adjusts its styling according to the rating.
 */
class StarRatingBadge : LinearContainer() {

    private val counter = RollingDoubleCounter(0.0).apply {
        rollingEasing = Easing.OutQuint
    }

    private val textEntity: Text

    /**
     * The star rating value displayed by this [StarRatingBadge].
     *
     * Visuals may not reflect this value due to rolling animation.
     */
    var rating
        get() = counter.targetValue
        set(value) {
            val prev = counter.targetValue

            if (prev != value) {
                counter.targetValue = value
                counter.rollingDuration = 0.1f + 0.08f * abs(value - prev).toFloat()
            }
        }

    init {
        // Badge color is determined by rating and should not be affected by themes.
        padding = Padding(12f.px, 8f.px)
        spacing = 8f.px
        radius = CornerRadius(12f.px)
        background = Background.Color(OsuColors.getStarRatingColor(0.0).toVerktexColor4())

        +Sprite(ResourceManager.getInstance().getTexture("star-xs")).apply {
            anchor = Anchor.CenterLeft
            origin = Anchor.CenterLeft
        }

        textEntity = text {
            anchor = Anchor.CenterLeft
            origin = Anchor.CenterLeft
            font = ResourceManager.getInstance().getFont("smallFont")
            text = "0.00"
            color = Colors.Black
            alpha = 0.75f
        }
    }

    override fun onUpdate(clock: FrameClock) {
        counter.onUpdate(clock.elapsedFrameTime)

        if (counter.isRolling) {
            textEntity.text = "%.2f".format(counter.currentValue)
            background = Background.Color(OsuColors.getStarRatingColor(counter.currentValue).toVerktexColor4())

            if (counter.currentValue >= 6.5) {
                textEntity.color = OsuColors.getStarRatingTextColor(counter.currentValue).toColor3()
                textEntity.alpha = 1f
            } else {
                textEntity.color = Colors.Black
                textEntity.alpha = 0.75f
            }
        }

        super.onUpdate(clock)
    }

    companion object {
        init {
            ResourceManager.getInstance().loadHighQualityAsset("star-xs", "star.png")
        }
    }
}
