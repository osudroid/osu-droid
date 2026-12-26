package com.osudroid.ui.v2.modmenu

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.data.*
import com.osudroid.ui.v2.*
import com.osudroid.ui.v2.modmenu.ModMenu.addMod
import com.osudroid.ui.v2.modmenu.ModMenu.removeMod
import com.osudroid.utils.deserializeMods
import com.osudroid.utils.searchContiguously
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
import ru.nsu.ccfit.zuev.osu.*
import com.reco1l.verktex.ui.dialog.MessageDialog

class ModMenuPresetsSection : ModMenuSection("Presets") {


    private val addButton: TextButton

    private var modPresets = listOf<ModPreset>()


    init {
        width = 300f.px
        addButton = TextButton().apply {
            width = fill()
            text = "Add preset"
            leadingIcon = TextureIcon(ResourceManager.getInstance().getTexture("plus"))
            onActionUp = {
                ModPresetsForm(this@ModMenuPresetsSection).show()
            }
        }
        toggleContainer += addButton
    }


    fun saveModPreset(name: String) {

        if (name.isEmpty()) {
            return
        }

        val modPreset = ModPreset(
            name = name,
            serializedMods = ModMenu.enabledMods.serializeMods(includeIrrelevantMods = true)
        )

        DatabaseManager.modPresetTable.insert(modPreset)
        loadPresets()
        onModsChanged()
    }

    fun loadPresets() {
        toggleContainer.filterIsInstance<ModPresetToggle>().forEach { toggleContainer -= it }

        modPresets = DatabaseManager.modPresetTable.getAll()

        for (preset in modPresets) {

            preset.mods = deserializeMods(preset.serializedMods)
            toggleContainer += ModPresetToggle(preset)
        }
    }


    fun onModsChanged() {
        val enabledMods = ModMenu.enabledMods

        addButton.isEnabled = enabledMods.isNotEmpty()

        toggleContainer.forEach { toggle ->
            if (toggle is ModPresetToggle) {
                toggle.isSelected = toggle.preset.mods == enabledMods
            }
        }
    }

    override fun onSearchTermUpdate(searchTerm: String) {
        toggleContainer.forEach { toggle ->
            if (toggle is ModPresetToggle) {
                toggle.isVisible = toggle.preset.name.searchContiguously(searchTerm)
            }
        }
    }

    inner class ModPresetToggle(val preset: ModPreset) : Button() {

        init {
            width = fill()
            height = wrap()
            padding = Padding(12f.px, 16f.px)

            onActionUp = {
                if (isSelected) {
                    ModMenu.clear()
                } else {
                    ModMenu.modToggles.forEach { toggle ->
                        val presetMod = preset.mods[toggle.mod::class]

                        if (presetMod != null) {
                            // Prevent operations from modifying mods in the preset.
                            addMod(presetMod.deepCopy())
                        } else {
                            removeMod(toggle.mod)
                        }
                    }
                }
            }

            onActionLongPress = {
                MessageDialog().apply {
                    title = "Delete preset"
                    text = "Delete preset \"${preset.name}\"?"

                    addButton(TextButton().apply {
                        text = "Delete"
                        isSelected = true
                        onActionUp = {
                            hide()
                            DatabaseManager.modPresetTable.delete(preset)
                            loadPresets()
                        }
                    })

                    addButton(TextButton().apply {
                        text = "Cancel"
                        onActionUp = {
                            hide()
                        }
                    })
                    show()
                }
            }

            // A button isn't a linear container: its content is laid out in a column of its own.
            linearContainer {
                orientation = Orientation.Vertical
                spacing = 8f.px
                width = fill()

                text {
                    text = preset.name
                    font = ResourceManager.getInstance().getFont("smallFont")
                    color = themed { palette.accent }
                }

                +ModsIndicator().apply {
                    iconSize = 21f
                    mods = preset.mods.values
                }
            }
        }

    }
}