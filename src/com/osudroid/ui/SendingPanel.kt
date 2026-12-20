package com.osudroid.ui

import com.reco1l.verktex.ui.container.LinearContainer.Orientation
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
import ru.nsu.ccfit.zuev.osu.Config
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import ru.nsu.ccfit.zuev.osu.ResourceManager.getInstance as getResources

/**
 * The panel showing the result of submitting a score. Upstream placed every piece by hand from the sizes of the
 * others, here they're laid out by containers: the caption over a row of columns of equal height, and the dismiss
 * button hanging under the panel.
 */
class SendingPanel(
    private val overallRank: Long,
    private val score: Long,
    private val accuracy: Float,
    private val pp: Float
) : Container() {

    // The panel itself, the dismiss button hanging under it.
    private val panel = LinearContainer()

    private val overallCaptionText = Text().apply {
        font = getResources().getFont("CaptionFont")
        text = "Overall Ranking"
        anchor = Anchor.TopCenter
        origin = Anchor.TopCenter
    }

    private val columnGap = 10f

    private val dismissButton = DismissButton().apply {
        anchor = Anchor.TopCenter
        origin = Anchor.TopCenter
        setText("Sending...")
    }

    private val rowContainer = LinearContainer().apply {
        orientation = Orientation.Horizontal
        spacing = columnGap.px
        anchor = Anchor.TopCenter
        origin = Anchor.TopCenter
    }

    private val mapRankColumn = Column("Map Rank").also { rowContainer += it }
    private val overallRankColumn = Column("Overall Rank").also { rowContainer += it }
    private val accuracyColumn = Column("Accuracy").also { rowContainer += it }
    private val scoreColumn = Column("Score").also { rowContainer += it }
    private val ppColumn = Column("Performance").also { rowContainer += it }

    init {
        panel.orientation = Orientation.Vertical
        panel.minWidth = 800f.px
        panel.minHeight = 200f.px
        panel.padding = Padding(10f.px, 40f.px, 10f.px, 10f.px)
        panel.background = Background.Color(Colors.Black.alpha(0.7f))
        panel += overallCaptionText
        panel += rowContainer

        anchor = Anchor.TopCenter
        origin = Anchor.BottomCenter

        +panel
        +dismissButton

        resetPosition()
    }

    override fun onUpdate(clock: FrameClock) {
        // Under the panel, the translation leaving it out of this container's size.
        dismissButton.translationY = panel.bounds.height.px
        super.onUpdate(clock)
    }

    fun show(newMapRank: Long, newOverallRank: Long, newScore: Long, newAccuracy: Float, newPP: Float) {
        dismissButton.canBeDismissed = true

        // Map rank column is special, as its color is different when ranking up
        updateColumn(mapRankColumn, "#$newMapRank", 0f)
        if (newScore > score) {
            mapRankColumn.setValueRectColor(1f, 1f, 0f, 0.8f)
        }

        updateColumn(
            overallRankColumn,
            when {
                newOverallRank == overallRank -> "#$newOverallRank"
                newOverallRank < overallRank -> "#$newOverallRank\n(+${overallRank - newOverallRank})"
                else -> "#$newOverallRank\n(-${newOverallRank - overallRank})"
            },
            (overallRank - newOverallRank).toFloat()
        )

        updateColumn(
            accuracyColumn,
            when {
                abs(newAccuracy - accuracy) < 0.0001f -> String.format("%.2f%%", newAccuracy * 100f)
                newAccuracy < accuracy -> String.format("%.2f%%\n(%.2f%%)", newAccuracy * 100f, (newAccuracy - accuracy) * 100f)
                else -> String.format("%.2f%%\n(+%.2f%%)", newAccuracy * 100f, (newAccuracy - accuracy) * 100f)
            },
            newAccuracy - accuracy
        )

        updateColumn(
            scoreColumn,
            when {
                newScore == score -> formatScore(newScore)
                newScore < score -> "${formatScore(newScore)}\n(${formatScore(newScore - score)})"
                else -> "${formatScore(newScore)}\n(+${formatScore(newScore - score)})"
            },
            (newScore - score).toFloat()
        )

        updateColumn(
            ppColumn,
            // For PP, we only want to show significant changes.
            when {
                round(newPP) - round(pp) < 1 -> String.format("%.0fpp", round(newPP))
                round(newPP) - round(pp) < 0 -> String.format("%.0fpp\n(%.0fpp)", round(newPP), round(newPP) - round(pp))
                else -> String.format("%.0fpp\n(+%.0fpp)", round(newPP), round(newPP) - round(pp))
            },
            round(newPP - pp)
        )

        dismissButton.setText("Dismiss")

        // Slides in once the new sizes are known.
        clearTransforms()
        translationY = 0f.px
        positionYTo(panel.measureNow().y, 0.5f)
    }

    fun setFail() {
        dismissButton.setText("Failed")
    }

    private fun resetPosition() {
        // Above the top of the screen: the panel's bottom is at its position.
        setPosition(0f, 0f)
    }

    private fun dismiss() {
        clearTransforms()

        val offset = panel.bounds.height + dismissButton.bounds.height
        positionYTo(0f - dismissButton.bounds.height, 0.5f * (position.y + offset) / offset)
    }

    private fun updateColumn(column: Column, value: String, difference: Float) = column.apply {
        updateValue(value)

        when {
            difference > 0 -> setValueRectColor(0f, 1f, 0f, 0.5f)
            difference < 0 -> setValueRectColor(1f, 0f, 0f, 0.5f)
            else -> setValueRectColor(0.4f, 0.4f, 0.4f, 0.8f)
        }
    }

    private fun formatScore(score: Long) = score
        .toString()
        // Reverse the order
        .reversed()
        // Split into 3 characters each
        .chunked(3)
        // Join them
        .joinToString(" ") { it }
        // Reverse back to maintain original order
        .reversed()

    private inner class DismissButton : Container() {
        var canBeDismissed = false

        private val text = Text().apply {
            font = getResources().getFont("font")
            anchor = Anchor.Center
            origin = Anchor.Center
            // For whatever reason, the text is not centered vertically, so it's moved up by 10.
            y = (-10f).px
        }

        private val areaTouch = AreaTouchHandler(this) { event, _, _ ->
            if (event.isActionDown && canBeDismissed) {
                dismiss()
                canBeDismissed = false
                true
            } else false
        }

        init {
            +Sprite(getResources().getTexture("ranking_button"))
            +text
        }

        fun setText(text: String) {
            this.text.text = text
        }

        override fun onInputEvent(event: InputEvent): Boolean {
            return areaTouch.handle(event) || super.onInputEvent(event)
        }
    }

    private class Column(caption: String) : LinearContainer() {

        private val captionText = Text().apply {
            font = getResources().getFont("font")
            text = caption
            anchor = Anchor.TopCenter
            origin = Anchor.TopCenter
        }

        // Fills the height the caption leaves, the columns of a row being as tall as the tallest.
        private val valueRect = Container().apply {
            width = fill()
            height = fill()
            minHeight = 0f.px
            background = Background.Color(Color3(0.4f, 0.4f, 0.4f).alpha(0.8f))
        }

        private val valueText = Text().apply {
            font = getResources().getFont("font")
            alignment = Anchor.Center
            anchor = Anchor.Center
            origin = Anchor.Center
            padding = Padding(10f.px, 0f.px)
        }

        init {
            orientation = Orientation.Vertical
            minWidth = 100f.px
            minHeight = 80f.px
            height = fill()
            padding = Padding(5f.px, 0f.px)

            +captionText
            valueRect += valueText
            +valueRect
        }

        fun updateValue(value: String) {
            valueText.text = value
        }

        fun setValueRectColor(pRed: Float, pGreen: Float, pBlue: Float, pAlpha: Float = 1f) {
            valueRect.background = Background.Color(Color3(pRed, pGreen, pBlue).alpha(pAlpha))
        }
    }
}
