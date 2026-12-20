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

class ModSettingCheckbox(mod: Mod, setting: ModSetting<Boolean>) :
    ModSettingComponent<Boolean, Boolean>(mod, setting),
    IModSettingComponent<Boolean> {

    @Suppress("UNCHECKED_CAST")
    override fun createControl() = FormCheckbox(setting.initialValue) as FormControl<Boolean, Control<Boolean>>

    override fun convertSettingValue(value: Boolean) = value
    override fun convertControlValue(value: Boolean) = value
}
