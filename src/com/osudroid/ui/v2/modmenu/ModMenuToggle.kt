package com.osudroid.ui.v2.modmenu

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.mods.*
import com.osudroid.multiplayer.*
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

class ModMenuToggle(var mod: Mod): Button() {

    /**
     * Whether the [Mod] represented by this [ModMenuToggle] is incompatible with one or more enabled [Mod]s.
     */
    var hasIncompatibility = false
        set(value) {
            if (field != value) {
                field = value
                applyCompatibilityState()
            }
        }

    init {
        orientation = Orientation.Horizontal
        width = fill()
        spacing = 8f.px
        cullingMode = CullingMode.CameraBounds

        background = Box().apply {
            radius = CornerRadius((12f).px)
            // Sharing the same VBO across all toggles to reduce memory usage.
            buffer = sharedButtonVBO
        }

        +ModIcon(mod).apply {
            width = 38f.px
            height = 38f.px
            anchor = Anchor.CenterLeft
            origin = Anchor.CenterLeft
        }

        linearContainer {
            orientation = Orientation.Vertical
            width = fill()
            anchor = Anchor.CenterLeft
            origin = Anchor.CenterLeft

            text {
                text = mod.name
                font = ResourceManager.getInstance().getFont("smallFont")
                buffer = sharedTextCB
            }

            text {
                width = fill()
                font = ResourceManager.getInstance().getFont("xs")
                text = mod.description
                clipping = ClipMode.Bounds
                alpha = 0.75f
                buffer = sharedTextCB
            }
        }

        onActionUp = {
            if (isSelected) {
                ModMenu.removeMod(mod)
                ResourceManager.getInstance().getSound("check-off")?.play()
            } else {
                ModMenu.addMod(mod)
                ResourceManager.getInstance().getSound("check-on")?.play()
            }
        }

        updateVisibility()
    }

    @JvmOverloads
    fun updateVisibility(searchTerm: String = "") {
        var shouldBeVisible = if (Multiplayer.isMultiplayer && Multiplayer.room != null) {
            mod.isValidForMultiplayer && (Multiplayer.isRoomHost ||
                    (Multiplayer.room!!.gameplaySettings.isFreeMod && mod.isValidForMultiplayerAsFreeMod))
        } else {
            true
        }

        if (searchTerm.isNotBlank()) {
            shouldBeVisible = shouldBeVisible &&
                (mod.acronym.equals(searchTerm, true) ||
                    mod.name.searchContiguously(searchTerm, true))
        }

        isVisible = shouldBeVisible
    }

    fun applyCompatibilityState() {
        // Intentionally not using isEnabled here, otherwise the button will not be clickable.
        clearModifiers(ModifierType.Alpha)
        fadeTo(if (hasIncompatibility) 0.5f else 1f, 0.2f)
    }

    companion object {

        private val sharedButtonVBO = Box.BoxVBO(12f, Circle.approximateSegments(12f, 12f, 90f), PaintStyle.Fill)
        private val sharedTextCB = UITextCompoundBuffer(256).asSharedDynamically()

    }

}