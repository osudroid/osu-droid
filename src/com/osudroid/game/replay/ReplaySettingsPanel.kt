package com.osudroid.game.replay

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.math.Precision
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
import com.reco1l.framework.math.Vec4
import org.anddev.andengine.input.touch.TouchEvent
import ru.nsu.ccfit.zuev.osu.ResourceManager

/**
 * A panel that contains settings for replay playback. Can be expanded and collapsed by tapping the button on the left.
 *
 * @param showAnalysisControls Whether to include the analysis settings card.
 */
class ReplaySettingsPanel(private val showAnalysisControls: Boolean) : Container() {
    lateinit var playbackControl: ReplayPlaybackControl
        private set

    lateinit var visualSettingsControl: ReplayVisualSettingsControl
        private set

    /**
     * The analysis settings card. Only created when [showAnalysisControls] is `true`, otherwise `null`.
     */
    // Must be declared above elementContainer. Its initializer calls addControls(), and an `= null` initializer
    // declared after it would run later and overwrite the assigned card.
    var analysisSettingsControl: ReplayAnalysisSettingsControl? = null
        private set

    private val isExpanded
        get() = Precision.almostEquals(x, 0f)

    private val elementContainer = ScrollableContainer().apply {
        x = BUTTON_WIDTH

        scrollAxes = Axis.Y
        width = PANEL_WIDTH
        height = fill()
        showVerticalIndicator = false

        linearContainer {
            width = fill()
            spacing = 20f.px
            padding = Padding(0f.px, 20f.px)
            orientation = Orientation.Vertical

            addControls()
        }
    }

    init {
        x = PANEL_WIDTH
        height = fill()
        anchor = Anchor.TopRight
        origin = Anchor.TopRight
        alpha = 0f
        elementContainer.isVisible = false

        clock = UIEngine.current.clock
        processCustomClock = false

        +ReplaySettingsPanelButton()
        +elementContainer
    }

    override fun onLoadComplete() {
        fadeTo(0.5f, 0.2f)
    }

    fun expand() {
        if (isExpanded) {
            return
        }

        elementContainer.isVisible = true

        clearTransforms()
        moveToX(0f, 0.2f)
        fadeIn(0.2f)
    }

    fun collapse() {
        if (!isExpanded) {
            return
        }

        clearTransforms()
        moveToX(PANEL_WIDTH, 0.2f)
        fadeTo(0.5f, 0.2f).after { elementContainer.isVisible = false }
    }

    private fun LinearContainer.addControls() {
        playbackControl = ReplayPlaybackControl()
        +playbackControl

        visualSettingsControl = ReplayVisualSettingsControl()
        +visualSettingsControl

        if (showAnalysisControls) {
            val card = ReplayAnalysisSettingsControl()

            analysisSettingsControl = card
            +card
        }
    }

    private inner class ReplaySettingsPanelButton : Container() {
        init {
            background = Box().apply {
                radius = CornerRadius((BUTTON_RADIUS).px)
                color = Color4(0xFF181825)
            }

            setSize(BUTTON_WIDTH, 150f)
            y = (-125f).px
            anchor = Anchor.CenterLeft
            origin = Anchor.CenterLeft

            text {
                rotation = -90f
                anchor = Anchor.Center
                origin = Anchor.Center
                font = ResourceManager.getInstance().getFont("smallFont")
                text = "Settings"
            }
        }

        override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float) = when {
            event.isActionDown || event.isActionMove -> true

            event.isActionUp -> {
                if (isExpanded) {
                    collapse()
                } else {
                    expand()
                }

                false
            }

            else -> false
        }
    }

    companion object {
        private const val PANEL_WIDTH = 440f
        private const val BUTTON_WIDTH = 48f
        private const val BUTTON_RADIUS = 12f
    }
}
