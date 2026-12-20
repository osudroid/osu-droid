package com.osudroid.ui

import com.reco1l.verktex.ui.form.FormCheckbox
import com.reco1l.verktex.ui.form.FormSeekBar
import ru.nsu.ccfit.zuev.osu.Config

// Form controls stored in the game's preferences, as the old engine's were: a change of their value is written to
// Config under their preference key.

/**
 * A seek bar form stored as a float preference.
 */
class FloatPreferenceSlider(private val preferenceKey: String, fallbackValue: Float = 0f) :
    FormSeekBar(Config.getFloat(preferenceKey, fallbackValue)) {

    override fun onControlValueChanged() {
        Config.setFloat(preferenceKey, value)
        super.onControlValueChanged()
    }
}

/**
 * A seek bar form stored as an integer preference.
 */
class IntPreferenceSlider(private val preferenceKey: String, fallbackValue: Int = 0) :
    FormSeekBar(Config.getInt(preferenceKey, fallbackValue).toFloat()) {

    override fun onControlValueChanged() {
        Config.setInt(preferenceKey, value.toInt())
        super.onControlValueChanged()
    }
}

/**
 * A checkbox form stored as a boolean preference.
 */
class PreferenceCheckbox(private val preferenceKey: String, fallback: Boolean = false) :
    FormCheckbox(Config.getBoolean(preferenceKey, fallback)) {

    override fun onControlValueChanged() {
        Config.setBoolean(preferenceKey, value)
        super.onControlValueChanged()
    }
}
