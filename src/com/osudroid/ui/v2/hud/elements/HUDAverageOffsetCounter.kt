package com.osudroid.ui.v2.hud.elements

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
import com.osudroid.ui.v2.hud.HUDElement
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.game.GameScene
import kotlin.math.roundToInt

class HUDAverageOffsetCounter : HUDElement() {

    override val name = "Average offset counter"

    private val text = Text().apply {
        font = ResourceManager.getInstance().getFont("smallFont")
        text = "Avg offset: 0ms"
    }

    private var value = 0.0
        set(value) {
            if (field != value) {
                field = value
                text.text = "Avg offset: ${value.roundToInt()}ms"
            }
        }

    init {
        +(text)
    }

    override fun onGameplayUpdate(game: GameScene, secondsElapsed: Float) {
        value = game.stat.averageHitOffset
    }
}