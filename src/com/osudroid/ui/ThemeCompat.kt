@file:JvmName("ThemeCompat")

package com.osudroid.ui

import com.reco1l.verktex.data.Color3
import com.reco1l.verktex.data.Padding
import com.reco1l.verktex.data.px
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
    Verktex.theme = gameTheme(accent)
}

/**
 * Verktex's theme with the sizes the game's components have. They are laid out in the game's fixed resolution, which is
 * scaled to the window, so their sizes are in its pixels: Verktex's own sizes follow the display's density too, which
 * made them larger than their layouts, by a different factor in each device.
 */
fun gameTheme(accent: Color3): Theme {
    val base = Theme()

    fun Theme.FontSettings.sized(size: Float) = Theme.FontSettings(size.px, family, weight, style)

    return Theme(
        palette = Theme.ColorPalette(accent),
        radius = Theme.FixedSizeBreakpoints(xs = 6f.px, sm = 8f.px, md = 12f.px, lg = 14f.px, xl = 16f.px),
        gap = Theme.FixedSizeBreakpoints(xs = 4f.px, sm = 12f.px, md = 16f.px, lg = 24f.px, xl = 32f.px),
        typography = base.typography.run {
            Theme.Typography(
                h1 = h1.sized(36f),
                h2 = h2.sized(28f),
                h3 = h3.sized(24f),
                body = body.sized(21f),
                smallBody = smallBody.sized(21f),
                caption = caption.sized(21f),
                smallCaption = smallCaption.sized(16f)
            )
        },
        controlStyle = Theme.ControlStyle(minimumHeight = 48f.px, iconSpacing = 8f.px),
        buttonStyle = Theme.ButtonStyle(
            small = Theme.ButtonStyle.Size(
                height = 32f.px,
                horizontalPadding = 8f.px,
                fontSize = 16f.px,
                iconSize = 16f.px,
                iconSpacing = 4f.px,
                radius = 8f.px
            ),
            medium = Theme.ButtonStyle.Size(
                height = 57f.px,
                horizontalPadding = 12f.px,
                fontSize = 21f.px,
                iconSize = 28f.px,
                iconSpacing = 8f.px,
                radius = 12f.px
            ),
            large = Theme.ButtonStyle.Size(
                height = 64f.px,
                horizontalPadding = 16f.px,
                fontSize = 28f.px,
                iconSize = 32f.px,
                iconSpacing = 12f.px,
                radius = 16f.px
            ),
            elevation = base.buttonStyle.elevation
        ),
        badgeStyle = Theme.BadgeStyle(
            small = Theme.BadgeStyle.Size(
                fontSize = 16f.px,
                padding = Padding(8f.px, 4f.px),
                iconSpacing = 4f.px,
                radius = 6f.px
            ),
            medium = Theme.BadgeStyle.Size(
                fontSize = 21f.px,
                padding = Padding(12f.px, 8f.px),
                iconSpacing = 8f.px,
                radius = 12f.px
            )
        )
    )
}
