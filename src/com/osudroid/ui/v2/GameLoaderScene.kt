package com.osudroid.ui.v2

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.data.*
import com.osudroid.multiplayer.*
import com.osudroid.multiplayer.api.RoomAPI
import com.osudroid.multiplayer.api.data.PlayerStatus
import com.osudroid.utils.ModHashMap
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
import com.reco1l.framework.*
import com.reco1l.framework.math.*
import kotlin.math.*
import org.anddev.andengine.input.touch.*
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.osu.helper.StringTable

class GameLoaderScene(private val gameScene: GameScene, private val beatmapInfo: BeatmapInfo, mods: ModHashMap, private val isRestart: Boolean) : Scene() {

    private var lastTimeTouched = System.currentTimeMillis()
    private var isStarting = false
    private var multiplayerLoadElapsed = 0f

    private val dimBox: Box
    private val mainContainer: Container

    private val beatmapOptions = DatabaseManager.beatmapOptionsTable.getOptions(beatmapInfo.setDirectory)
        ?: BeatmapOptions(beatmapInfo.setDirectory)

    private var fadeTimeout = if (isRestart) 500L else 2000L
    private var minimumTimeout = if (isRestart) 500L else 2000L

    init {
        ResourceManager.getInstance().loadHighQualityAsset("back-arrow", "back-arrow.png")

        // Background
        sprite {
            width = fill()
            height = fill()
            scaleType = ScaleType.Crop
            textureRegion = ResourceManager.getInstance().getTexture(if (Config.isSafeBeatmapBg()) "menu-background" else "::background")
        }

        // Dim
        dimBox = box {
            width = fill()
            height = fill()
            color = Color4.Black
            alpha = 0.7f
        }

        // Beatmap info
        mainContainer = container {
            width = fill()
            height = fill()
            alpha = 0f
            scaleX = 0.9f
            scaleY = 0.9f
            scaleOrigin = Anchor.Center

            if (beatmapInfo.epilepsyWarning) {
                ResourceManager.getInstance().loadHighQualityAsset("warning", "warning.png")

                linearContainer {
                    x = 60f.px
                    y = 60f.px
                    color = Color4(0xFFFFA726)
                    spacing = 6f.px
                    sprite {
                        width = 24f.px
                        height = 24f.px
                        y = 2f.px
                        textureRegion = ResourceManager.getInstance().getTexture("warning")
                    }

                    text {
                        font = ResourceManager.getInstance().getFont("smallFont")
                        text = StringTable.get(com.osudroid.resources.R.string.epilepsy_warning)
                    }
                }
            }

            linearContainer {
                orientation = Orientation.Vertical
                spacing = 10f.px
                anchor = Anchor.CenterLeft
                origin = Anchor.CenterLeft
                x = 60f.px
                // Title
                text {
                    font = ResourceManager.getInstance().getFont("bigFont")
                    text = beatmapInfo.titleText
                    width = 700f.px
                    clipping = ClipMode.Bounds
                    autoScrollSpeed = 30f
                    applyTheme = { color = it.accentColor }
                }

                // Difficulty
                text {
                    font = ResourceManager.getInstance().getFont("middleFont")
                    text = beatmapInfo.version
                    width = 700f.px
                    clipping = ClipMode.Bounds
                    applyTheme = { color = it.accentColor }
                }

                // Creator
                text {
                    font = ResourceManager.getInstance().getFont("middleFont")
                    text = "by ${beatmapInfo.artistText}"
                    applyTheme = { color = it.accentColor * 0.9f }
                }

                // Mods
                if (mods.isNotEmpty()) {
                    +ModsIndicator().also { it.mods = mods.values }
                }
            }

            linearContainer {
                orientation = Orientation.Vertical
                anchor = Anchor.BottomLeft
                origin = Anchor.BottomLeft
                x = 60f.px
                y = (-30f).px
                spacing = 30f.px
                +CircularProgressBar().apply {
                    width = 32f.px
                    height = 32f.px
                }

                +TextButton().apply {
                    text = "Back"

                    leadingIcon = Sprite().apply {
                        textureRegion = ResourceManager.getInstance().getTexture("back-arrow")
                        width = 28f.px
                        height = 28f.px
                    }

                    onActionUp = {
                        ResourceManager.getInstance().getSound("click-short-confirm")?.play()
                        cancel()
                    }

                    onActionCancel = { ResourceManager.getInstance().getSound("click-short")?.play() }
                }
            }

            +QuickSettingsLayout()
        }
    }

    /**
     * Cancels loading and goes back to the song menu, or to the multiplayer room if in multiplayer.
     */
    fun cancel() {
        gameScene.cancelLoading()

        if (Multiplayer.isMultiplayer) {
            Multiplayer.session.enterRoom()

            // Inform that the player has canceled loading.
            RoomAPI.setPlayerStatus(PlayerStatus.NotReady)
            Multiplayer.roomScene?.show()
            return
        }

        val global = GlobalManager.getInstance()
        val songMenu = global.songMenu
        val selectedBeatmap = songMenu.selectedBeatmap

        global.engine.scene = songMenu.scene

        if (selectedBeatmap != null) {
            songMenu.playMusic(selectedBeatmap.audioPath, selectedBeatmap.previewTime)
        }
    }


    override fun onAttached() {
        super.onAttached()

        mainContainer.paddingBottom = if (Multiplayer.isConnected) Multiplayer.roomScene!!.chat.buttonHeight + 12f else 0f
    }

    override fun onLoadComplete() {
        mainContainer.fadeIn(0.2f, Easing.OutCubic)
        mainContainer.scaleTo(1f, 0.2f, Easing.OutCubic)
    }

    override fun onUpdate(clock: FrameClock) {

        val deltaTimeSec = clock.elapsedFrameTime

        if (!isStarting) {

            if (Multiplayer.isMultiplayer && !gameScene.isReadyToStart) {
                multiplayerLoadElapsed += deltaTimeSec

                if (multiplayerLoadElapsed >= MULTIPLAYER_LOAD_TIMEOUT_SEC) {
                    ToastLogger.showText(
                        "You have been moved back as you took too long to load the beatmap.",
                        true
                    )

                    cancel()
                    return
                }
            }

            if (gameScene.isReadyToStart) {

                // Multiplayer will skip the minimum timeout if it's ready to start.
                if (System.currentTimeMillis() - lastTimeTouched > minimumTimeout || Multiplayer.isMultiplayer) {
                    isStarting = true

                    // This is used instead of getBackgroundBrightness to directly obtain the
                    // updated value from the brightness slider.
                    val backgroundBrightness = Config.getInt("bgbrightness", 25)

                    mainContainer.fadeOut(0.1f, Easing.OutExpo)

                    dimBox.clearModifiers(ModifierType.Alpha)
                    dimBox.fadeTo(1f - backgroundBrightness / 100f, 0.2f).after {

                        gameScene.hud.apply {
                            alpha = 0f
                            scaleX = 0.9f
                            scaleY = 0.9f
                            scaleOrigin = Anchor.Center

                            scaleTo(1f, 0.2f, Easing.OutCubic)
                            fadeIn(0.1f, Easing.OutExpo)
                        }

                        gameScene.start()
                    }
                }

            } else {
                lastTimeTouched = System.currentTimeMillis()
            }
        }

        super.onUpdate(clock)
    }


    private inner class QuickSettingsLayout : ScrollableContainer() {

        init {
            anchor = Anchor.CenterRight
            origin = Anchor.CenterRight
            width = 460f.px
            height = fill()
            x = (-20f).px
            scrollAxes = Axis.Y
            alpha = 0.5f

            linearContainer {
                width = fill()
                spacing = 20f.px
                padding = Padding(0f.px, 20f.px)
                orientation = Orientation.Vertical

                collapsibleCard {
                    width = fill()
                    title = "Beatmap"

                    content.apply {
                        val offsetSlider = FormSeekBar().apply {
                            label = StringTable.get(com.osudroid.resources.R.string.opt_category_offset)
                            control.min = -250f
                            control.max = 250f
                            value = beatmapOptions.offset.toFloat()
                            defaultValue = beatmapOptions.offset.toFloat()
                            valueFormatter = { "${it.roundToInt()}ms" }

                            onValueChanged = {
                                beatmapOptions.offset = it.roundToInt()
                                DatabaseManager.beatmapOptionsTable.upsert(beatmapOptions)
                            }
                        }
                        +offsetSlider

                        linearContainer {
                            spacing = 10f.px
                            padding = Padding(0f.px, 16f.px)
                            anchor = Anchor.TopCenter
                            origin = Anchor.TopCenter

                            fun StepButton(step: Int) = textButton {
                                text = abs(step).toString()
                                height = 42f.px
                                spacing = 2f.px
                                padding = Padding(12f.px, 0f.px, 24f.px, 0f.px)

                                leadingIcon = Sprite(ResourceManager.getInstance().getTexture(if (step < 0) "minus" else "plus"))
                                leadingIcon!!.height = 20f

                                onActionUp = {
                                    offsetSlider.value += step
                                }
                            }

                            StepButton(-5)
                            StepButton(-1)
                            StepButton(1)
                            StepButton(5)
                        }
                    }

                    onExpandStatusChange = {
                        beatmapCardCollapsed = !it
                    }

                    if (beatmapCardCollapsed) {
                        collapse(true)
                    }
                }

                collapsibleCard {
                    width = fill()
                    title = "Settings"

                    content.apply {

                        +IntPreferenceSlider("bgbrightness", 25).apply {
                            label = StringTable.get(com.osudroid.resources.R.string.opt_bgbrightness_title)
                            control.min = 0f
                            control.max = 100f
                            control.onStopDragging = {
                                if (!isStarting) {
                                    dimBox.fadeTo(0.7f, 0.1f)
                                }
                            }
                            valueFormatter = { "${it.roundToInt()}%" }
                            onValueChanged = {
                                Config.setBackgroundBrightness(it / 100f)

                                // Storyboard and video should not be enabled if the background brightness is too low,
                                // so we trigger a reload when changing brightness.
                                gameScene.loadStoryboard(beatmapInfo)
                                gameScene.loadVideo(beatmapInfo)

                                if (!isStarting) {
                                    dimBox.alpha = 1f - it / 100f
                                }
                            }
                        }

                        +PreferenceCheckbox("enableStoryboard").apply {
                            label = StringTable.get(com.osudroid.resources.R.string.opt_enableStoryboard_title)
                            onValueChanged = {
                                gameScene.loadStoryboard(beatmapInfo)
                            }
                        }

                        +PreferenceCheckbox("enableVideo").apply {
                            label = StringTable.get(com.osudroid.resources.R.string.opt_video_title)
                            onValueChanged = {
                                gameScene.loadVideo(beatmapInfo)
                            }
                        }

                        +PreferenceCheckbox("showscoreboard").apply {
                            label = StringTable.get(com.osudroid.resources.R.string.opt_show_scoreboard_title)
                        }
                    }

                    onExpandStatusChange = {
                        settingsCardCollapsed = !it
                    }

                    if (settingsCardCollapsed) {
                        collapse(true)
                    }
                }
            }
        }

        override fun onAreaTouched(event: TouchEvent, localX: Float, localY: Float): Boolean {
            alpha = 1f
            lastTimeTouched = System.currentTimeMillis()

            // When the player is restarting, and they touch the layout, assume they want to change settings.
            // In that case, show this loading scene longer.
            if (isRestart) {
                fadeTimeout = 1500L
                minimumTimeout = 1500L
            }

            return super.onAreaTouched(event, localX, localY)
        }

        override fun onUpdate(clock: FrameClock) {

            val deltaTimeSec = clock.elapsedFrameTime

            val elapsed = System.currentTimeMillis() - lastTimeTouched

            if (alpha > 0.5f && elapsed > fadeTimeout) {
                alpha -= deltaTimeSec * 1.5f
            }

            super.onUpdate(clock)
        }

    }

    companion object {
        private var beatmapCardCollapsed = false
        private var settingsCardCollapsed = false

        private const val MULTIPLAYER_LOAD_TIMEOUT_SEC = 60f
    }
}