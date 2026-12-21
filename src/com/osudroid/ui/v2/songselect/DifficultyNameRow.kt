package com.osudroid.ui.v2.songselect

import com.reco1l.andengine.component.*
import com.reco1l.andengine.container.*
import com.reco1l.andengine.text.*
import com.reco1l.andengine.theme.*
import com.reco1l.andengine.ui.Theme
import com.reco1l.framework.Color4
import ru.nsu.ccfit.zuev.osu.ResourceManager
import kotlin.math.max

/**
 * The difficulty name with the mapper next to it, so the name reads as a difficulty. A name too long for the row
 * scrolls in the space the mapper leaves.
 */
class DifficultyNameRow(textColor: (Theme) -> Color4) : UILinearContainer() {

    private val versionText = UIText().apply {
        font = ResourceManager.getInstance().getFont("torusBold")
        clipToBounds = true
        applyTheme = { color = textColor(it) }
    }

    private val mappedByText = UIText().apply {
        text = "mapped by"
        font = ResourceManager.getInstance().getFont("torusBold")
        applyTheme = { color = textColor(it) * 0.6f }
    }

    private val creatorText = UIText().apply {
        font = ResourceManager.getInstance().getFont("torusBold")
        applyTheme = { color = textColor(it) * 0.8f }
    }


    init {
        orientation = Orientation.Horizontal
        width = FillParent
        spacing = 1.25f.srem
        clipToBounds = true

        +versionText
        +mappedByText
        +creatorText

        show(null, null)
    }


    fun show(version: String?, creator: String?) {
        versionText.text = version ?: "Unknown"
        creatorText.text = creator?.takeUnless { it.isEmpty() } ?: "Unknown"
    }

    override fun onContentChanged() {
        versionText.maxWidth = max(0f, innerWidth - mappedByText.width - creatorText.width - 2f * spacing)
        super.onContentChanged()
    }

    override fun onSizeChanged() {
        super.onSizeChanged()
        // Content invalidated here is only laid out in the next frame.
        onContentChanged()
    }
}
