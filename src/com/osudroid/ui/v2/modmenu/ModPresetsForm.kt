package com.osudroid.ui.v2.modmenu

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.ui.v2.*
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
import com.reco1l.verktex.ui.dialog.Dialog

class ModPresetsForm(section: ModMenuPresetsSection) : Dialog<LinearContainer>(innerContent = LinearContainer().apply {
    orientation = Orientation.Vertical
    width = fill()
}) {

    init {
        title = "New mod preset"
        staticBackdrop = true

        val nameInput = FormInput().apply {
            label = "Name"
            width = fill()
            padding = Padding(24f.px, 16f.px, 24f.px, 0f.px)
            showResetButton = false
        }

        innerContent.apply {
            +nameInput

            +ModsIndicator().apply {
                mods = ModMenu.enabledMods.values
                padding = Padding(24f.px, 24f.px, 24f.px, 12f.px)
            }
        }

        addButton(TextButton().apply {
            text = "Save"
            isSelected = true
            onActionUp = {
                section.saveModPreset(nameInput.value)
                hide()
            }
        })

        addButton(TextButton().apply {
            text = "Cancel"
            onActionUp = {
                hide()
            }
        })
    }
}