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
import com.reco1l.framework.math.*
import ru.nsu.ccfit.zuev.osu.*

@Suppress("LeakingThis")
open class ModMenuSection(name: String, private val toggles: List<Button> = listOf()) : LinearContainer() {

    protected val toggleContainer: LinearContainer


    init {
        orientation = Orientation.Vertical
        width = 340f
        height = fill()
        cullingMode = CullingMode.CameraBounds

        background = Box().apply {
            applyTheme = { color = it.accentColor * 0.1f }
            cornerRadius = 16f
        }

        +Text().apply {
            width = fill()
            text = name
            alignment = Anchor.Center
            font = ResourceManager.getInstance().getFont("smallFont")
            padding = Vec4(12f)
            applyTheme = {
                color = it.accentColor
                alpha = 0.75f
            }
        }

        +ScrollableContainer().apply {
            scrollAxes = Axes.Y
            width = fill()
            height = fill()
            clipToBounds = true

            +LinearContainer().apply {
                width = fill()
                orientation = Orientation.Vertical
                padding = Vec4(12f, 0f, 12f, 12f)
                spacing = 16f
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