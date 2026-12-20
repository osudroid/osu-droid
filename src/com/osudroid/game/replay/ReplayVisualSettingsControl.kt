package com.osudroid.game.replay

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
import kotlin.math.roundToInt
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.helper.StringTable

/**
 * Controls visual settings of gameplay when replaying.
 */
class ReplayVisualSettingsControl : Card() {
    /**
     * The default background brightness.
     *
     * Note that setting this value will also override the control's value.
     */
    var defaultBackgroundBrightness = Config.getBackgroundBrightness()
        set(value) {
            field = value
            val sliderValue = value * 100

            brightnessSlider.defaultValue = sliderValue
            brightnessSlider.value = sliderValue
        }

    private val brightnessSlider = FormSeekBar(defaultBackgroundBrightness * 100).apply {
        label = StringTable.get(com.osudroid.resources.R.string.opt_bgbrightness_title)
        control.min = 0f
        control.max = 100f
        valueFormatter = { "${it.roundToInt()}%"}
        onValueChanged = { onBackgroundBrightnessChanged?.invoke(it / 100f) }
    }

    /**
     * Called when the background brightness was changed. The argument is the background brightness (from 0 to 1).
     */
    var onBackgroundBrightnessChanged: ((Float) -> Unit)? = null

    init {
        width = fill()
        title = "Visual Settings"

        content += brightnessSlider
    }
}