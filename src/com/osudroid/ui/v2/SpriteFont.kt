package com.osudroid.ui.v2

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
import ru.nsu.ccfit.zuev.osu.ResourceManager
import com.osudroid.ui.skinning.StringSkinData

open class SpriteFont(private val texturePrefix: StringSkinData) : TextureText(mutableMapOf<Char, TextureReference?>().also {

    fun addChar(char: Char, textureName: String) {
        it[char] = ResourceManager.getInstance().getTextureWithPrefix(texturePrefix, textureName)?.reference
    }

    for (i in 0..9) {
        addChar('0' + i, i.toString())
    }

    addChar('.', "comma")
    addChar('%', "percent")
    addChar('x', "x")
    addChar('d', "d")
    addChar('p', "p")

})