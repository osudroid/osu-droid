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

/**
 * A search input field for filtering mods and mod presets in the mod menu.
 */
class ModMenuSearchInput : TextInput("") {
    /**
     * The function to call when the search term changes.
     */
    var onSearchTermUpdate: (searchTerm: String) -> Unit = {}

    private var lastValueChange = Long.MAX_VALUE

    init {
        placeholder = "Search..."
    }

    override fun onValueChanged() {
        lastValueChange = System.currentTimeMillis()
        super.onValueChanged()
    }

    override fun onManagedUpdate(deltaTimeSec: Float) {
        if (lastValueChange != Long.MAX_VALUE && System.currentTimeMillis() - lastValueChange >= DEBOUNCE_MS) {
            onSearchTermUpdate(value)
            lastValueChange = Long.MAX_VALUE
        }

        super.onManagedUpdate(deltaTimeSec)
    }

    companion object {
        private const val DEBOUNCE_MS = 200L
    }
}