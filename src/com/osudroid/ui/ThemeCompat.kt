@file:JvmName("ThemeCompat")

package com.osudroid.ui

import com.reco1l.verktex.data.Color3
import com.reco1l.verktex.Verktex
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.Theme

/**
 * What the old engine's themes gave its components, from Verktex's theme.
 */
class LegacyTheme(
    /**
     * The accent color, Verktex's `palette.accent`.
     */
    val accentColor: Color3
)

private object ApplyThemeKey

/**
 * The old engine's `applyTheme`: the block is run with the theme now and whenever it changes, through Verktex's
 * [com.reco1l.verktex.ui.ThemeScope.bind]. Setting it again replaces the previous block. New code uses `themed { }`
 * values instead.
 */
var Component.applyTheme: ((LegacyTheme) -> Unit)?
    get() = null
    set(value) {
        if (value != null) {
            theme.bind(ApplyThemeKey, { LegacyTheme(palette.accent) }, value)
        }
    }

/**
 * Scales the channels of this color, as the old engine's `Color4 * Float`.
 */
operator fun Color3.times(factor: Float): Color3 = scale(factor)


/**
 * Makes [accent] the accent color of the engine's theme, as a skin's `Theme.accentColor` did.
 */
fun setThemeAccent(accent: Color3) {
    Verktex.theme = Theme(Theme.ColorPalette(accent))
}
