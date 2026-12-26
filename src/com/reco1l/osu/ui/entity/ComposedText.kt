package com.reco1l.osu.ui.entity

import com.osudroid.ui.GameFont
import com.osudroid.ui.font
import com.reco1l.verktex.data.LayoutConstraints
import com.reco1l.verktex.data.px
import com.reco1l.verktex.ui.container.Container
import com.reco1l.verktex.ui.text.Text

class ComposedText(x: Float, y: Float, font: GameFont, @Suppress("UNUSED_PARAMETER") max: Int) : Container() {

    val tag = Text().also { it.font = font }

    val content = Text().also { it.font = font }

    init {
        setPosition(x, y)
        +tag
        +content

        tag.alpha = 0f
        content.alpha = 0f
    }

    fun setTagText(text: String) {
        tag.text = text
        content.x = tag.measure(LayoutConstraints.Unbounded).x.px
    }

    fun setContentText(text: String) {
        content.text = text
        content.x = tag.measure(LayoutConstraints.Unbounded).x.px
    }
}
