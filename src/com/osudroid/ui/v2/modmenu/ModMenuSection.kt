package com.osudroid.ui.v2.modmenu

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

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
import com.reco1l.framework.math.*
import ru.nsu.ccfit.zuev.osu.*

@Suppress("LeakingThis")
open class ModMenuSection(name: String, private val toggles: List<Button> = listOf()) : LinearContainer() {

    protected val toggleContainer: LinearContainer


    init {
        orientation = Orientation.Vertical
        width = 340f.px
        height = fill()
        cullingMode = CullingMode.CameraBounds

        background = Box().apply {
            applyTheme = { color = it.accentColor * 0.1f }
            radius = CornerRadius((16f).px)
        }

        +Text().apply {
            width = fill()
            text = name
            alignment = Anchor.Center
            font = ResourceManager.getInstance().getFont("smallFont")
            padding = Padding(12f.px)
            applyTheme = {
                color = it.accentColor
                alpha = 0.75f
            }
        }

        +ScrollableContainer().apply {
            scrollAxes = Axis.Y
            width = fill()
            height = fill()
            clipping = ClipMode.Bounds

            +LinearContainer().apply {
                width = fill()
                orientation = Orientation.Vertical
                padding = Padding(12f.px, 0f.px, 12f.px, 12f.px)
                spacing = 16f.px
                toggleContainer = this

                toggles.forEach { +it }
            }
        }

        updateVisibility()
    }

    fun updateVisibility() {
        isVisible = toggles.any { it.isVisible }
    }

    open fun onSearchTermUpdate(searchTerm: String) {
        // Not using updateVisibility() here to avoid iterating over the toggles twice.
        var anyVisible = false

        toggles.forEach {
            if (it is ModMenuToggle) {
                it.updateVisibility(searchTerm)
            }

            if (it.isVisible) {
                anyVisible = true
            }
        }

        isVisible = anyVisible
    }

}