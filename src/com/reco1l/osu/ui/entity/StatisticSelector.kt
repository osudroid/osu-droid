package com.reco1l.osu.ui.entity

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
import com.osudroid.ui.setScene
import com.osudroid.multiplayer.api.data.WinCondition
import com.osudroid.multiplayer.api.data.WinCondition.Accuracy
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2
import java.text.NumberFormat.getNumberInstance
import java.util.Locale.ENGLISH
import java.util.Locale.US
import ru.nsu.ccfit.zuev.osu.GlobalManager.getInstance as getGlobal

/**
 * Scoreboard list used for multiplayer scores in results screen.
 *
 * @param stats The scores to list.
 * @param winCondition The win condition of the room.
 */
class StatisticSelector(stats: Array<StatisticV2>?, private val winCondition: WinCondition) : ScrollableList() {


    private var selected: StatisticV2? = getGlobal().scoring.currentStatistic
        set(value) {
            if (value != field && value != null) {
                field = value

                getGlobal().scoring.load(value, getGlobal().scoring.beatmapInfo, getGlobal().songService, null, null, null)
                setScene(getGlobal().scoring.scene)
            }
        }


    init {
        stats?.forEachIndexed { i, stat -> addItem(i, stat) }
    }


    private fun addItem(index: Int, stats: StatisticV2) {
        camY = -146f

        val item = BoardItem(index, stats)
        val isSelected = stats.playerName == selected?.playerName

        if (stats.isAlive) {

            item.text.setColor(0.9f, 0.9f, 0.9f)
            item.rank.setColor(0.6f, 0.6f, 0.6f, 0.9f)

            if (isSelected) {
                item.setColor(0.5f, 0.5f, 1f, 0.9f)
            } else {
                item.setColor(0.5f, 0.5f, 0.5f, 0.9f)
            }

        } else {

            item.text.setColor(1f, 0.8f, 0.8f)
            item.rank.setColor(1f, 0.6f, 0.6f, 0.9f)

            if (isSelected) {
                item.setColor(1f, 0.4f, 0.4f, 0.9f)
            } else {
                item.setColor(1f, 0.6f, 0.6f, 0.9f)
            }

        }

        +item

        itemHeight = 100f
    }


    inner class BoardItem(val index: Int, private val stats: StatisticV2) : TouchContainer() {

        private var moved = false
        private var dx = 0f
        private var dy = 0f


        val text = Text().apply {
            x = 10f.px
            y = 15f.px
            font = ResourceManager.getInstance().getFont("font")
        }

        val rank = Text().apply {
            x = 10f.px
            y = 15f.px
            font = ResourceManager.getInstance().getFont("CaptionFont")
        }

        // The button's sprite, which its color tints, as the old sprite's color didn't tint the texts on it.
        private val backgroundSprite = Sprite().apply {
            textureRegion = ResourceManager.getInstance().getTexture("menu-button-background")
            width = fill()
            height = fill()
        }

        fun setColor(red: Float, green: Float, blue: Float, alpha: Float) {
            backgroundSprite.color = Color3(red, green, blue)
            backgroundSprite.alpha = alpha
        }


        init {
            setPosition(570f, 0f)
            width = 140f.px
            height = 100f.px
            text.text = """
                ${stats.playerName}
                ${getNumberInstance(US).format(stats.totalScoreWithMultiplier)}
                ${
                when (winCondition) {
                    Accuracy -> "%2.2f%%".format(ENGLISH, stats.accuracy * 100f)
                    else -> "${getNumberInstance(US).format(stats.scoreMaxCombo)}x"
                }
            }
            """.trimIndent()
            text.scaleOrigin = Anchor.TopLeft
            text.scale = 0.65f

            rank.text = "#${index + 1}"
            rank.scaleOrigin = Anchor.TopLeft
            rank.scale = 1.7f
            rank.setPosition(100 - rank.measureNow().x, 30f)

            +backgroundSprite
            +rank
            +text

        }


        override fun onAreaTouched(event: PointerEvent, localX: Float, localY: Float): Boolean {

            handleScrolling(event)

            if (event.isActionDown) {
                moved = false
                dx = localX
                dy = localY

                return true
            }

            if (event.isActionUp) {
                velocityY = 0f

                if (moved || isScroll)
                    return false

                selected = stats
            }

            if (event.isActionMove && kotlin.math.hypot(localX - dx, localY - dy) > 10) {
                moved = true
            }

            return false
        }
    }
}
