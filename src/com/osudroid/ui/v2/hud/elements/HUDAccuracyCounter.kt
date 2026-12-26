package com.osudroid.ui.v2.hud.elements

import com.osudroid.ui.v2.hud.HUDElement
import com.osudroid.ui.v2.hud.HUDElementSkinData
import com.osudroid.ui.v2.SpriteFont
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
import com.rian.framework.RollingFloatCounter
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.skins.OsuSkin
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class HUDAccuracyCounter : HUDElement() {

    private val sprite = SpriteFont(OsuSkin.get().scorePrefix).apply {
        val digitRange = '0'..'9'
        val maxDigitWidth = digitRange.maxOfOrNull { characters[it]?.region?.displayWidth ?: 0f } ?: 0f

        fixedCharWidths = buildMap {
            for (c in digitRange) {
                put(c, maxDigitWidth)
            }

            characters['.']?.region?.let { put('.', it.displayWidth) }
            characters['%']?.region?.let { put('%', it.displayWidth) }
        }

        measureText = "100.00%"
        text = "100.00%"
    }

    private val format = DecimalFormat("0.00%", DecimalFormatSymbols(Locale.US))

    private var value = 0f
        set(value) {
            if (field != value) {
                field = value
                sprite.text = format.format(value)
            }
        }

    private val counter = RollingFloatCounter(1f).apply { rollingDuration = 1f }

    init {
        +(sprite)
        invalidateMeasure()
    }

    override fun setSkinData(data: HUDElementSkinData?) {
        super.setSkinData(data)

        sprite.textAlign = when {
            anchor.x < 0.5f -> TextAlign.Left
            anchor.x > 0.5f -> TextAlign.Right
            else -> TextAlign.Center
        }
    }

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        counter.targetValue = gameScene.stat.accuracy
    }

    override fun onUpdate(clock: FrameClock) {
        counter.onUpdate(clock.elapsedFrameTime)
        value = counter.currentValue

        super.onUpdate(clock)
    }
}