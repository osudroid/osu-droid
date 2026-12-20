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
import com.osudroid.beatmaps.HitWindow
import com.osudroid.beatmaps.constants.HitObjectType
import com.osudroid.ui.v2.hud.HUDElement
import com.reco1l.verktex.data.Color3
import ru.nsu.ccfit.zuev.osu.GlobalManager
import kotlin.math.abs

sealed class HUDHitErrorMeter : HUDElement() {
    protected val hitWindow: HitWindow = GlobalManager.getInstance().gameScene.hitWindow

    protected val greatColor = Color3(70, 180, 220)
    protected val okColor = Color3(100, 220, 40)
    protected val mehColor = Color3(200, 180, 110)
    protected val missColor = Color3(255, 9, 9)

    final override fun onAccuracyRegister(type: HitObjectType, accuracy: Float) {
        val absAccuracy = abs(accuracy * 1000)

        val color = when {
            absAccuracy <= hitWindow.greatWindow -> greatColor
            absAccuracy <= hitWindow.okWindow -> okColor
            absAccuracy <= hitWindow.mehWindow -> mehColor
            else -> missColor
        }

        addResult(type, accuracy, color)
    }

    protected abstract fun addResult(type: HitObjectType, accuracy: Float, color: Color3)
}