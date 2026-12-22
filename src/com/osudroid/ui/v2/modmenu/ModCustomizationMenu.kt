package com.osudroid.ui.v2.modmenu

import com.reco1l.verktex.data.Vec2
import com.reco1l.verktex.data.Color4
import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.multiplayer.Multiplayer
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
import com.reco1l.framework.*
import com.reco1l.framework.math.*
import com.osudroid.mods.*
import com.osudroid.mods.settings.*
import kotlin.reflect.KClass
import ru.nsu.ccfit.zuev.osu.ResourceManager

class ModCustomizationMenu : Modal(

    card = ScrollableContainer().apply {
        scrollAxes = Axis.Y
        width = fill(0.475f)
        height = fill(0.75f)
        x = 60f.px
        y = 90f.px
        scaleOrigin = Anchor.TopCenter
        clipping = ClipMode.Bounds
        // A modal only gives a background to its own card.
        background = Background.Color(themed { palette.surface })
        radius = themed { CornerRadius(radius.xl) }
        scrollPadding = Vec2(0f, 300f)

        +LinearContainer().apply {
            width = fill()
            orientation = Orientation.Vertical
        }
    }

) {

    private val modSettings = mutableMapOf<KClass<out Mod>, ModSettingsSection>()
    private val modSettingsContainer = card[0] as LinearContainer
    private val modSettingComponents = mutableListOf<IModSettingComponent<*>>()


    //region Mods

    fun onModAdded(mod: Mod) {
        if (mod.settings.isEmpty()) {
            return
        }

        val section = ModSettingsSection(mod)

        modSettings[mod::class]?.removeSelf()
        modSettings[mod::class] = section

        modSettingsContainer += section
    }

    fun onModRemoved(mod: Mod) {
        modSettings[mod::class]?.removeSelf()
        modSettings.remove(mod::class)
    }

    fun isEmpty() = modSettings.isEmpty()

    //endregion

    //region Component lifecycle

    fun updateComponents() {
        modSettingComponents.forEach { it.update() }
    }

    fun updateComponentEnabledStates() {
        val room = Multiplayer.room
        val isHost = Multiplayer.isRoomHost

        modSettingComponents.forEach {
            it.isEnabled = if (room != null) {
                it.mod.isValidForMultiplayer && (isHost || (room.gameplaySettings.isFreeMod && it.mod.isValidForMultiplayerAsFreeMod))
            } else {
                true
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun ModSettingComponent(mod: Mod, setting: ModSetting<*>): ModSettingComponent<*, *> {

        val component = when (setting) {
            is FloatModSetting ->
                if (setting.useManualInput) FloatModSettingTextInput(mod, setting)
                else FloatModSettingSlider(mod, setting)

            is IntegerModSetting ->
                if (setting.useManualInput) IntegerModSettingTextInput(mod, setting)
                else IntegerModSettingSlider(mod, setting)

            is NullableFloatModSetting ->
                if (setting.useManualInput) NullableFloatModSettingTextInput(mod, setting)
                else NullableFloatModSettingSlider(mod, setting)

            is NullableIntegerModSetting ->
                if (setting.useManualInput) NullableIntegerModSettingTextInput(mod, setting)
                else NullableIntegerModSettingSlider(mod, setting)

            is BooleanModSetting -> ModSettingCheckbox(mod, setting)

            is EnumModSetting<*> -> ModSettingEnum(mod, setting as EnumModSetting<Enum<*>>)

            else -> throw IllegalArgumentException("Unsupported mod setting type: ${setting::class.java.simpleName}")
        }

        modSettingComponents.add(component)
        component.update()

        component.isEnabled =
            if (Multiplayer.isMultiplayer && Multiplayer.room != null) {
                mod.isValidForMultiplayer && (Multiplayer.isRoomHost ||
                    (Multiplayer.room!!.gameplaySettings.isFreeMod && mod.isValidForMultiplayerAsFreeMod))
            } else true

        return component
    }

    //endregion


    private inner class ModSettingsSection(val mod: Mod) : LinearContainer() {

        init {
            orientation = Orientation.Vertical
            width = fill()
            padding = Padding(0f.px, 0f.px, 0f.px, 16f.px)

            +LinearContainer().apply {
                orientation = Orientation.Horizontal
                width = fill()
                padding = Padding(20f.px, 14f.px)
                spacing = 12f.px
                background = Background.Color(Color4.Black.alpha(0.05f))
                radius = CornerRadius((12f).px)

                +ModIcon(mod).apply {
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    width = 34f.px
                    height = 34f.px
                }

                +Text().apply {
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    font = ResourceManager.getInstance().getFont("smallFont")
                    text = mod.name.uppercase()
                    applyTheme = {
                        color = it.accentColor
                        alpha = 0.9f
                    }
                }
            }

            // Form controls have no padding of their own, what holds them keeps them apart.
            +LinearContainer().apply {
                orientation = Orientation.Vertical
                width = fill()
                padding = Padding(24f.px, 16f.px, 24f.px, 0f.px)
                spacing = 16f.px

                mod.settings.forEach { +ModSettingComponent(mod, it) }
            }
        }
    }
}
