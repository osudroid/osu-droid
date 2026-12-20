package com.osudroid.ui

import com.reco1l.verktex.BuiltIn
import com.reco1l.verktex.ui.FAIcon
import com.reco1l.verktex.ui.text.Text

/**
 * The icons of the game's buttons and inputs, which were textures (`back-arrow.png`, `tune.png`…) on AndEngine. Text
 * components in Verktex draw icons from a font, so each is its Font Awesome counterpart.
 */
object GameIcons {

    @JvmStatic
    fun of(code: Int) = Text.IconLookup(code, BuiltIn.Fonts.FontAwesomeIconSolid)

    val BackArrow = of(FAIcon.ArrowLeft)
    val Tune = of(FAIcon.Sliders)
    val Backspace = of(FAIcon.DeleteLeft)
    val Bpm = of(FAIcon.HeartPulse)
    val Clock = of(FAIcon.Clock)
    val Download = of(FAIcon.Download)
    val DownloadOff = of(FAIcon.Ban)
    val Logout = of(FAIcon.RightFromBracket)
    val Mods = of(FAIcon.PuzzlePiece)
    val Plus = of(FAIcon.Plus)
    val Refresh = of(FAIcon.ArrowsRotate)
    val Send = of(FAIcon.PaperPlane)
    val Settings = of(FAIcon.Gear)
    val Swap = of(FAIcon.ArrowRightArrowLeft)
    val Search = of(FAIcon.MagnifyingGlass)
}
