package com.osudroid.game.replay

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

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
import com.reco1l.framework.math.Vec4
import java.text.DecimalFormat

class ReplayPlaybackRate : LinearContainer() {
    /**
     * The rate at which gameplay should progress.
     */
    var rate = 1f
        private set

    private val rateFormatter = DecimalFormat("0.00x")

    init {
        orientation = Orientation.Vertical
        width = fill()

        val slider = FormSeekBar(rate).apply {
            label = "Playback speed"
            control.min = 0.05f
            control.max = 2f
            valueFormatter = { rateFormatter.format(it) }
            onValueChanged = { rate = it }
        }

        +slider

        linearContainer {
            spacing = 10f.px
            padding = Padding(0f.px, 16f.px)
            anchor = Anchor.TopCenter
            origin = Anchor.TopCenter

            fun addStepButton(step: Float) = textButton {
                text = "%+.2f".format(step)
                height = 42f.px
                padding = Padding(12f.px, 0f.px)
                onActionUp = { slider.value += step }
            }

            addStepButton(-0.05f)
            addStepButton(-0.01f)
            addStepButton(0.01f)
            addStepButton(0.05f)
        }
    }
}