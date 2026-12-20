package com.osudroid.ui.v2.hud.elements

import com.reco1l.verktex.*
import com.reco1l.verktex.data.*
import com.reco1l.verktex.math.*
import com.reco1l.verktex.ui.*
import com.reco1l.verktex.ui.container.*
import com.reco1l.verktex.ui.shape.*
import com.reco1l.verktex.ui.text.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
import ru.nsu.ccfit.zuev.osu.game.GameHelper
import ru.nsu.ccfit.zuev.osu.game.GameScene

class HUDTapsPerSecondCounter : HUDStatisticCounter("Taps/sec") {

    override val name = "Taps per second counter"

    private val timestamps = ArrayDeque<Float>(50)

    override fun onGameplayTouchDown(time: Float) {
        timestamps.add(time)
    }

    override fun onSeek() {
        timestamps.clear()
    }

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        val earliestElapsedTime = gameScene.elapsedTime - GameHelper.getSpeedMultiplier()

        while (timestamps.isNotEmpty() && timestamps.first() < earliestElapsedTime) {
            timestamps.removeFirst()
        }

        displayedValue = timestamps.size
    }
}