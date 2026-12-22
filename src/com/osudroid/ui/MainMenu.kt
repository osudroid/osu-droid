package com.osudroid.ui

import com.osudroid.BuildSettings
import com.osudroid.resources.R
import com.osudroid.ui.v1.SettingsFragment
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
import com.osudroid.utils.async
import com.osudroid.beatmaplisting.BeatmapListing
import com.osudroid.utils.mainThread
import com.osudroid.ui.v2.multi.LobbyScene
import com.osudroid.multiplayer.Multiplayer
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.LibraryManager
import ru.nsu.ccfit.zuev.osu.MainScene
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.ToastLogger
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import ru.nsu.ccfit.zuev.osu.menu.LoadingScreen
import ru.nsu.ccfit.zuev.osu.online.OnlineManager

class MainMenu(val main: MainScene) {


    private val playSound = ResourceManager.getInstance().loadSound("menuhit", "sfx/menuhit.ogg", false)

    private val playTexture = ResourceManager.getInstance().getTexture("play")

    private val soloTexture = ResourceManager.getInstance().getTexture("solo")

    private val optionsTexture = ResourceManager.getInstance().getTexture("options")

    private val multiTexture = ResourceManager.getInstance().getTexture("multi")

    private val exitTexture = ResourceManager.getInstance().getTexture("exit")

    private val backTexture = ResourceManager.getInstance().getTexture("back")


    /**
     * This button will switch between `Play` and `Solo`.
     */
    val first = SpriteButton(playTexture).apply {
        isDarkenedWhenPressed = true
        onActionDown = { playSound?.play() }
        onActionUp = {
            if (textureRegion == playTexture) {
                showSecondMenu()
            } else if (!main.isOnExitAnim) {
                openSongSelect()
            }
        }
    }

    /**
     * This button will switch between `Settings` and `Multiplayer`
     */
    val second = SpriteButton(optionsTexture).apply {
        isDarkenedWhenPressed = true
        onActionUp = {
            if (!main.isOnExitAnim) {
                if (textureRegion == optionsTexture) {
                    GlobalManager.getInstance().songService.isGaming = true
                    mainThread { SettingsFragment().show() }
                } else {
                    openMultiplayer()
                }
            }
        }
    }

    /**
     * This button will switch between `Exit` and `Back`
     */
    val third = SpriteButton(exitTexture).apply {
        isDarkenedWhenPressed = true
        onActionUp = {
            if (textureRegion == exitTexture) {
                main.showExitDialog()
            } else {
                showFirstMenu()
            }
        }
    }

    /**
     * List of all buttons in the main menu.
     */
    val buttons = listOf(first, second, third)

    private var isSecondMenu = false


    private fun openSongSelect() {
        GlobalManager.getInstance().songService.isGaming = true

        async {
            LoadingScreen().show()

            GlobalManager.getInstance().mainActivity.checkNewSkins()
            GlobalManager.getInstance().mainActivity.loadBeatmapLibrary()

            if (LibraryManager.getLibrary().isEmpty()) {
                GlobalManager.getInstance().songService.isGaming = false
                setScene(main.scene)

                BeatmapListing().show()
            } else {
                main.musicControl(MainScene.MusicOption.PLAY)

                GlobalManager.getInstance().songMenu.reload()
                GlobalManager.getInstance().songMenu.show()
                GlobalManager.getInstance().songMenu.select()
            }
        }
    }

    private fun openMultiplayer() {
        if (!OnlineManager.getInstance().isStayOnline && !BuildSettings.MOCK_MULTIPLAYER) {
            ToastLogger.showText(StringTable.format(R.string.multiplayer_not_online), true)
            return
        }

        GlobalManager.getInstance().songService.isGaming = true
        Multiplayer.isMultiplayer = true

        async {
            LoadingScreen().show()

            GlobalManager.getInstance().mainActivity.checkNewSkins()
            GlobalManager.getInstance().mainActivity.loadBeatmapLibrary()

            GlobalManager.getInstance().songMenu.reload()
            setScene(LobbyScene())
        }
    }

    fun attachButtons() {
        buttons.forEach { it.isEnabled = true }

        if (first.parent == null) {
            main.scene.add(1, first)
        }

        if (second.parent == null) {
            main.scene.add(1, second)
        }

        if (third.parent == null) {
            main.scene.add(1, third)
        }
    }

    fun detachButtons() {
        main.scene.minusAssign(first)
        main.scene.minusAssign(second)
        main.scene.minusAssign(third)
    }

    fun showFirstMenu() {

        if (!isSecondMenu) {
            return
        }
        isSecondMenu = false

        first.textureRegion = playTexture
        second.textureRegion = optionsTexture
        third.textureRegion = exitTexture
    }

    private fun showSecondMenu() {

        if (isSecondMenu) {
            return
        }
        isSecondMenu = true

        first.textureRegion = soloTexture
        second.textureRegion = multiTexture
        third.textureRegion = backTexture
    }
}