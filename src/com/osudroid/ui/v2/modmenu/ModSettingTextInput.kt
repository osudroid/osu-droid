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
import com.osudroid.mods.settings.ModSetting
import com.osudroid.mods.settings.IRangeConstrainedModSetting

sealed class ModSettingTextInput<V : Any?>(mod: Mod, setting: ModSetting<V>) :
    ModSettingComponent<V, String>(mod, setting) {

    final override fun convertSettingValue(value: V) = value?.toString() ?: setting.defaultValue?.toString() ?: ""
}

class IntegerModSettingTextInput(mod: Mod, setting: ModSetting<Int>) : ModSettingTextInput<Int>(mod, setting) {

    @Suppress("UNCHECKED_CAST")
    override fun createControl() = IntegerFormInput(
        setting.initialValue,
        (setting as? IRangeConstrainedModSetting<Int>)?.minValue,
        (setting as? IRangeConstrainedModSetting<Int>)?.maxValue
    ) as FormControl<String, Control<String>>

    override fun convertControlValue(value: String) = value.toInt()
}

class NullableIntegerModSettingTextInput(mod: Mod, setting: ModSetting<Int?>) : ModSettingTextInput<Int?>(mod, setting) {

    @Suppress("UNCHECKED_CAST")
    override fun createControl() = IntegerFormInput(
        setting.initialValue,
        (setting as? IRangeConstrainedModSetting<Int>)?.minValue,
        (setting as? IRangeConstrainedModSetting<Int>)?.maxValue
    ) as FormControl<String, Control<String>>

    override fun convertControlValue(value: String) = value.toIntOrNull()
}

class FloatModSettingTextInput(mod: Mod, setting: ModSetting<Float>) : ModSettingTextInput<Float>(mod, setting) {
    @Suppress("UNCHECKED_CAST")
    override fun createControl() = FloatFormInput(
        setting.initialValue,
        (setting as? IRangeConstrainedModSetting<Float>)?.minValue,
        (setting as? IRangeConstrainedModSetting<Float>)?.maxValue
    ) as FormControl<String, Control<String>>

    override fun convertControlValue(value: String) = value.toFloat()
}

class NullableFloatModSettingTextInput(mod: Mod, setting: ModSetting<Float?>) : ModSettingTextInput<Float?>(mod, setting) {
    @Suppress("UNCHECKED_CAST")
    override fun createControl() = FloatFormInput(
        setting.initialValue,
        (setting as? IRangeConstrainedModSetting<Float>)?.minValue,
        (setting as? IRangeConstrainedModSetting<Float>)?.maxValue
    ) as FormControl<String, Control<String>>

    override fun convertControlValue(value: String) = value.toFloatOrNull()
}