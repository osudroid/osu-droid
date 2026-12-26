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
import com.osudroid.beatmaps.hitobjects.HitObject
import ru.nsu.ccfit.zuev.osu.game.GameHelper
import ru.nsu.ccfit.zuev.osu.game.GameScene

class HUDNotesPerSecondCounter : HUDStatisticCounter("Notes/sec") {

    override val name = "Notes per second counter"

    private val objects = ArrayDeque<HitObject>()

    override fun onHitObjectLifetimeStart(obj: HitObject) {
        objects.add(obj)
    }

    override fun onSeek() {
        objects.clear()
    }

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        val elapsedTimeMs = gameScene.elapsedTime * 1000

        while (objects.isNotEmpty()) {
            val obj = objects.first()

            if (obj.startTime - obj.timePreempt + 1000 * GameHelper.getSpeedMultiplier() >= elapsedTimeMs) {
                break
            }

            objects.removeFirst()
        }

        displayedValue = objects.size
    }
}