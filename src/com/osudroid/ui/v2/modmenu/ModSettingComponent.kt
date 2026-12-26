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

/**
 * Interface for a component that controls a [ModSetting].
 */
interface IModSettingComponent<V> {
    /**
     * The [Mod] that this [IModSettingComponent] belongs to.
     */
    val mod: Mod

    /**
     * The [ModSetting] that is controlled by this [IModSettingComponent].
     */
    val setting: ModSetting<V>

    /**
     * Whether this [IModSettingComponent] is enabled.
     *
     * If `false`, the user won't be able to interact with this [IModSettingComponent].
     */
    var isEnabled: Boolean

    /**
     * Updates this [IModSettingComponent] to reflect the current state of the [ModSetting].
     */
    fun update()
}

/**
 * A component that controls a [ModSetting].
 *
 * @param TSettingValue The type of the value in the [ModSetting].
 * @param TControlValue The type of the value in the [FormControl] that is used to display this [ModSettingComponent].
 */
sealed class ModSettingComponent<TSettingValue, TControlValue : Any>(
    final override val mod: Mod,
    final override val setting: ModSetting<TSettingValue>
) : Container(), IModSettingComponent<TSettingValue> {
    /**
     * The [FormControl] that is used to display this [ModSettingComponent].
     */
    protected val control = createControl().apply {
        width = fill()

        label = setting.name

        valueFormatter = {
            setting.valueFormatter?.invoke(setting, convertControlValue(it)) ?: it.toString()
        }

        onValueChanged = {
            setting.value = convertControlValue(it)
            ModMenu.queueModChange(mod)
        }
    }

    final override var isEnabled by control::isEnabled

    init {
        width = fill()
        +control
    }

    override fun update() {
        control.apply {
            defaultValue = convertSettingValue(setting.defaultValue)
            value = convertSettingValue(setting.value)
        }
    }

    /**
     * Creates the [FormControl] that is used to display this [ModSettingComponent].
     */
    protected abstract fun createControl(): FormControl<TControlValue, Control<TControlValue>>

    /**
     * Converts a value from the [ModSetting] to a value that can be displayed in the [FormControl].
     *
     * @param value The value from the [ModSetting].
     * @return The value that can be displayed in the [FormControl].
     */
    protected abstract fun convertSettingValue(value: TSettingValue): TControlValue

    /**
     * Converts a value from the [FormControl] to a value that can be used in the [ModSetting].
     *
     * @param value The value from the [FormControl].
     * @return The value that can be used in the [ModSetting].
     */
    protected abstract fun convertControlValue(value: TControlValue): TSettingValue
}