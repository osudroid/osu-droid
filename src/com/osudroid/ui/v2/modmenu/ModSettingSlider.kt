package com.osudroid.ui.v2.modmenu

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
import com.osudroid.mods.Mod
import com.osudroid.mods.settings.*

sealed class ModSettingSlider<V : Number?>(mod: Mod, setting: ModSetting<V>) :
    ModSettingComponent<V, Float>(mod, setting) {

    @Suppress("UNCHECKED_CAST")
    final override fun update() {
        val slider = (control as FormSeekBar).control

        // Assigning some constraining values (e.g., min, max and step) to the slider may unexpectedly change the value
        // of the setting due to their boundaries. Since the base update call will update the value of the control,
        // we do not want to trigger its onValueChanged() here (avoid calling it repetitively).
        val valueChanged = control.onValueChanged
        control.onValueChanged = null

        if (setting is IModSettingWithPrecision) {
            slider.precision = setting.precision
        }

        if (setting is IRangeConstrainedModSetting<*>) {
            slider.min = convertSettingValue(setting.minValue as V)
            slider.max = convertSettingValue(setting.maxValue as V)
        }

        if (setting is INumberModSetting<*>) {
            slider.step = convertSettingValue(setting.step as V)
        }

        control.onValueChanged = valueChanged

        super.update()
    }

    @Suppress("UNCHECKED_CAST")
    final override fun createControl() =
        FormSeekBar(convertSettingValue(setting.initialValue)) as FormControl<Float, Control<Float>>

    final override fun convertSettingValue(value: V) = value?.toFloat() ?: setting.defaultValue?.toFloat() ?: 0f
}

class IntegerModSettingSlider(mod: Mod, setting: ModSetting<Int>) : ModSettingSlider<Int>(mod, setting) {
    override fun convertControlValue(value: Float) = value.toInt()
}

class NullableIntegerModSettingSlider(mod: Mod, setting: ModSetting<Int?>) :
    ModSettingSlider<Int?>(mod, setting) {
    override fun convertControlValue(value: Float): Int? {
        val converted = value.toInt()

        return if (converted == setting.defaultValue) null else converted
    }
}

class FloatModSettingSlider(mod: Mod, setting: ModSetting<Float>) : ModSettingSlider<Float>(mod, setting) {
    override fun convertControlValue(value: Float) = value
}

class NullableFloatModSettingSlider(
    mod: Mod,
    setting: ModSetting<Float?>
) : ModSettingSlider<Float?>(mod, setting) {
    override fun convertControlValue(value: Float) = if (value == setting.defaultValue) null else value
}