package com.osudroid.ui.v2.modmenu

import com.osudroid.ui.v2.*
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
import com.osudroid.mods.*
import com.osudroid.utils.allModsInstances
import ru.nsu.ccfit.zuev.osu.*

/**
 * The icon for a mod in the mod menu.
 */
class ModIcon(val mod: Mod) : Container(), ISkinnable {

    private var shouldUpdateTexture = true

    constructor(acronym: String): this(allModsInstances.find { it.acronym.equals(acronym, ignoreCase = true) }!!)


    private fun fetchTextureRegion(): Texture.Region? {
        val resources = ResourceManager.getInstance()
        return resources.getTexture(mod.iconTextureName)?.takeUnless { it === resources.blankRegion }
    }

    private fun setupContent() {
        clearChildren()

        val texture = fetchTextureRegion()

        if (texture != null) {
            background = Background.None

            +OsuSkinnableSprite(mod.iconTextureName).apply {
                width = fill()
                height = fill()
                scaleType = ScaleType.Stretch
            }
        } else {
            background = themed { Background.Color(palette.accent.scale(0.1f).alpha(1f)) }

            +Text().apply {
                anchor = Anchor.Center
                origin = Anchor.Center
                text = mod.acronym
                font = ResourceManager.getInstance().getFont("smallFont")
                color = themed { palette.accent }
            }
        }

        shouldUpdateTexture = false
    }


    override fun onAttached() {
        if (shouldUpdateTexture) {
            setupContent()
        }

        super.onAttached()
    }

    override fun onUpdate(clock: FrameClock) {
        if (shouldUpdateTexture) {
            setupContent()
        }

        val height = bounds.height
        val acronymText = if (childCount > 0) get(0) else null
        if (acronymText is Text && acronymText.measuredSize.y > 0f) {
            acronymText.scale = height * 0.6f / acronymText.measuredSize.y
        }

        radius = CornerRadius((height * 0.2f).px)

        super.onUpdate(clock)
    }

    override fun onSkinChanged() {
        shouldUpdateTexture = true
    }

}