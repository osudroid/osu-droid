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
import com.reco1l.framework.Color4
import com.osudroid.ui.v2.hud.HUDElement
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.game.GameScene
import kotlin.math.roundToInt

sealed class HUDSongProgress : HUDElement() {
    abstract fun setProgress(progress: Float, isIntro: Boolean)

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {
        if (gameScene.elapsedTime < gameScene.firstObjectStartTime) {
            setProgress((gameScene.elapsedTime - gameScene.initialStartTime) / (gameScene.firstObjectStartTime - gameScene.initialStartTime), true)
        } else {
            setProgress((gameScene.elapsedTime - gameScene.firstObjectStartTime) / (gameScene.lastObjectEndTime - gameScene.firstObjectStartTime), false)
        }
    }
}

class HUDLinearSongProgress : HUDSongProgress() {

    private val backgroundRect = Box().apply {

        anchor = Anchor.BottomLeft
        origin = Anchor.BottomLeft
        relativeSizeAxes = Axes.X
        setSize(1f, BAR_HEIGHT)

        color = Color4.Black
        alpha = 0.3f
    }

    private val progressRect = Box().apply {

        anchor = Anchor.BottomLeft
        origin = Anchor.BottomLeft
        setSize(0f, BAR_HEIGHT)
        alpha = 0.4f
    }


    init {
        // Adding a 20epx padding so the user can grab the progress bar more easily.
        setSize(Config.getRES_WIDTH().toFloat(), BAR_HEIGHT + 20f)

        +(backgroundRect)
        +(progressRect)
    }


    override fun setProgress(progress: Float, isIntro: Boolean) {

        if (isIntro) {
            progressRect.setColor(153f / 255f, 204f / 255f, 51f / 255f)
        } else {
            progressRect.setColor(1f, 1f, 150f / 255f)
        }

        progressRect.width = width * progress
    }


    companion object {
        private const val BAR_HEIGHT = 7f
    }

}

class HUDPieSongProgress : HUDSongProgress() {

    private val circularProgress: Circle


    init {
        width = wrap()
        height = wrap()

        // Reference: https://github.com/ppy/osu/blob/6455c0583b5e607baeca7f584410bc63515aa619/osu.Game/Skinning/LegacySongProgress.cs

        Circle().also { clear ->

            clear.setSize(30f, 30f)
            clear.anchor = Anchor.Center
            clear.origin = Anchor.Center
            clear.color = Color4.Transparent
            clear.clearInfo = ClearInfo.ClearDepthBuffer
            clear.depthInfo = DepthInfo.Less

            +(clear)
        }

        Circle().also { background ->

            background.setSize(33f, 33f)
            background.anchor = Anchor.Center
            background.origin = Anchor.Center
            background.color = Color4.White
            background.depthInfo = DepthInfo.Default

            +(background)
        }

        circularProgress = Circle().also { progress ->

            progress.setSize(30f, 30f)
            progress.anchor = Anchor.Center
            progress.origin = Anchor.Center
            progress.alpha = 0.6f

            +(progress)
        }


        Circle().also { dot ->

            dot.setSize(4f, 4f)
            dot.anchor = Anchor.Center
            dot.origin = Anchor.Center
            dot.color = Color4.White

            +(dot)
        }

        onContentChanged()
    }


    override fun setProgress(progress: Float, isIntro: Boolean) {
        // Snapping the progress to fixed steps lets Circle skip rebuilding its vertex buffer on frames where the
        // visible arc would not change.
        val snappedProgress = (progress * PROGRESS_STEPS).roundToInt() / PROGRESS_STEPS

        if (isIntro) {
            circularProgress.setColor(199f / 255f, 1f, 47f / 255f)
            circularProgress.setPortion(-1f + snappedProgress)
        } else {
            circularProgress.setColor(1f, 1f, 1f)
            circularProgress.setPortion(snappedProgress)
        }
    }

    companion object {
        /**
         * The number of steps a full circle is divided into (0.5 degrees per step).
         */
        private const val PROGRESS_STEPS = 720f
    }

}