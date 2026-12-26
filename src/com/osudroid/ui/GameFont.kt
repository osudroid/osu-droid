package com.osudroid.ui

import com.reco1l.verktex.data.Color3
import com.reco1l.verktex.data.Color4
import com.reco1l.verktex.data.Colors
import com.reco1l.verktex.data.px
import com.reco1l.verktex.fonts.FontFamily
import com.reco1l.verktex.ui.text.Text
import com.reco1l.verktex.ui.text.TextEffect

/**
 * A font as `ResourceManager` gives it: a family, a size and a color, with an outline for stroke fonts. It stands for
 * AndEngine's `Font`/`StrokeFont`, which baked those into a texture, and is given to a [Text] with [applyTo].
 */
class GameFont @JvmOverloads constructor(
    @JvmField val family: FontFamily,
    @JvmField val size: Float,
    @JvmField val color: Color3 = Colors.White,
    @JvmField val outline: TextEffect.Outline? = null
) {

    /**
     * Gives a [Text] this font's family, size, color and outline.
     */
    fun applyTo(text: Text) {
        text.fontFamily = family
        text.fontSize = size.px
        text.color = color
        text.effects = if (outline != null) listOf(outline) else emptyList()
    }

    /**
     * Makes a [Text] in this font.
     */
    @JvmOverloads
    fun createText(text: CharSequence = ""): Text = Text().also {
        applyTo(it)
        it.text = text
    }


    companion object {

        @JvmStatic
        fun outline(color: Color4, width: Float) = TextEffect.Outline(color, width.px)
    }
}


private val textFonts = java.util.WeakHashMap<Text, GameFont>()

/**
 * The [GameFont] last given to this text, as AndEngine's text was given a font. Setting one applies it with
 * [GameFont.applyTo].
 */
var Text.font: GameFont?
    get() = synchronized(textFonts) { textFonts[this] }
    set(value) {
        synchronized(textFonts) {
            if (value == null) textFonts.remove(this) else textFonts[this] = value
        }
        value?.applyTo(this)
    }
