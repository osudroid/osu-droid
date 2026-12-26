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

class ModSettingEnum(mod: Mod, setting: EnumModSetting<Enum<*>>) :
    ModSettingComponent<Enum<*>, List<Enum<*>>>(mod, setting),
    IModSettingComponent<Enum<*>> {

    @Suppress("UNCHECKED_CAST")
    override fun createControl() = FormSelect(listOf(setting.initialValue)) as FormControl<List<Enum<*>>, Control<List<Enum<*>>>>

    override fun update() {
        setting as EnumModSetting<*>

        (control.control as Select).apply {
            options = setting.entries.map {
                Select.Option(
                    value = it,
                    text = setting.valueFormatter?.invoke(setting, it) ?: it.toString()
                )
            }
        }

        super.update()
    }

    // We return the first value because the mod setting only allows single selection.
    override fun convertControlValue(value: List<Enum<*>>) = value[0]
    override fun convertSettingValue(value: Enum<*>) = listOf(value)

}
