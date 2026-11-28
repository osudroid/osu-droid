package com.osudroid.ui.v2.songselect.legacy

import com.reco1l.andengine.component.UIComponent
import com.reco1l.andengine.component.forEach
import com.reco1l.andengine.theme.Colors
import com.reco1l.andengine.ui.Theme
import com.reco1l.framework.Color4
import org.andengine.entity.IEntity
import org.andengine.opengl.texture.region.TextureRegion
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.skins.OsuSkin

/**
 * The optional legacy look of the song select: its panels and buttons are drawn with the images and the colors
 * that the skin has for the legacy song menu.
 *
 * The colors that a skin sets for the items of the legacy song menu are used either way. Where it sets none, they
 * are the ones of the legacy song menu while the legacy look [isEnabled], and the accent color of the theme
 * otherwise.
 */
internal object LegacySkin {

    private const val PREFERENCE = "songSelectLegacySkin"

    private val DEFAULT_SET_COLOR = Color4(240, 150, 0)
    private val DEFAULT_DIFFICULTY_COLOR = Color4(25, 25, 240)

    /**
     * The images of the buttons, the first frame stands for an animation.
     */
    private val BUTTON_TEXTURES = arrayOf(
        "menu-back", "menu-back-0",
        "selection-mods", "selection-mods-over",
        "selection-options", "selection-options-over",
        "selection-random", "selection-random-over",
    )

    // Index of the first button image in the state, see refresh().
    private const val BUTTON_TEXTURES_START = 8
    private val STATE_SIZE = BUTTON_TEXTURES_START + BUTTON_TEXTURES.size


    /**
     * Whether the legacy look is used, see [refresh].
     */
    var isEnabled = false
        private set

    /**
     * The color of the beatmap set panels.
     */
    val setColor: Color4
        get() = skinColor("MenuItemDefaultColor") ?: if (isEnabled) DEFAULT_SET_COLOR else Theme.current.accentColor

    /**
     * The color of the difficulty panels.
     */
    val difficultyColor: Color4
        get() = skinColor("MenuItemVersionsDefaultColor") ?: if (isEnabled) DEFAULT_DIFFICULTY_COLOR else Theme.current.accentColor

    /**
     * The color of the selected difficulty panel.
     */
    val selectedDifficultyColor: Color4
        get() = skinColor("MenuItemVersionsSelectedColor") ?: if (isEnabled) Colors.White else difficultyColor

    /**
     * The color of the texts on the difficulty panels, only for the legacy look.
     */
    val textColor: Color4
        get() = skinColor("MenuItemDefaultTextColor") ?: Colors.White

    /**
     * The color of the texts on the selected difficulty panel, only for the legacy look.
     */
    val selectedTextColor: Color4
        get() = skinColor("MenuItemSelectedTextColor") ?: Colors.Black

    /**
     * The item background of the skin, `null` without the legacy look.
     */
    val itemBackground: TextureRegion?
        get() = if (isEnabled) ResourceManager.getInstance().getTexture("menu-button-background") else null

    /**
     * Counts up whenever [refresh] finds the setting, an image or a color changed. Whatever is drawn with them
     * compares it with the version it was drawn for.
     */
    var version = 0
        private set

    private val state = arrayOfNulls<Any>(STATE_SIZE)
    private val current = arrayOfNulls<Any>(STATE_SIZE)


    /**
     * Reads the setting and the skin again, called on every frame since a skin loads in the background.
     */
    fun refresh() {
        isEnabled = Config.getBoolean(PREFERENCE, false)

        current[0] = isEnabled
        current[1] = itemBackground
        current[2] = setColor
        current[3] = difficultyColor
        current[4] = selectedDifficultyColor
        current[5] = textColor
        current[6] = selectedTextColor

        val resources = ResourceManager.getInstance()
        current[7] = resources.getFrameCount("menu-back")

        for (i in BUTTON_TEXTURES.indices) {
            current[BUTTON_TEXTURES_START + i] = resources.getTextureIfLoaded(BUTTON_TEXTURES[i])
        }

        if (!current.contentEquals(state)) {
            current.copyInto(state)
            version++
        }
    }

    /**
     * Applies the theme again to [entity] and all of its children.
     */
    fun reapplyColors(entity: IEntity) {
        if (entity is UIComponent) {
            entity.onThemeChanged(Theme.current)
        }

        entity.forEach { reapplyColors(it) }
    }

    /**
     * Black or white, whichever is easier to read on the [background].
     */
    fun contrastOf(background: Color4): Color4 {
        val luminance = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue

        return if (luminance > 0.5f) Colors.Black else Colors.White
    }

    private fun skinColor(name: String): Color4? = OsuSkin.get().getColor(name, null)

}
