package com.osudroid.ui.v2.multi

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import android.util.Log
import com.osudroid.multiplayer.*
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
import com.osudroid.multiplayer.api.LobbyAPI
import com.osudroid.utils.updateThread
import com.osudroid.resources.R.string
import com.reco1l.framework.math.*
import kotlinx.coroutines.*
import ru.nsu.ccfit.zuev.osu.*
import kotlin.coroutines.cancellation.CancellationException
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import ru.nsu.ccfit.zuev.osu.online.OnlineManager

class LobbyScene : Scene() {

    private var isFetching = false
    private var shouldFetch = true
    private var lastTimeUpdateMillis: Long = 0L

    private var searchQuery: String? = null
        set(value) {
            if (field != value) {
                field = value
                lastTimeUpdateMillis = System.currentTimeMillis()
                shouldFetch = true
            }
        }

    private lateinit var messageContainer: LinearContainer
    private lateinit var roomContainer: LinearContainer
    private lateinit var refreshButton: TextButton

    private val fetchScope = CoroutineScope(Dispatchers.Default)


    init {
        ResourceManager.getInstance().loadHighQualityAsset("refresh", "refresh.png")
        ResourceManager.getInstance().loadHighQualityAsset("search-small", "search-small.png")

        linearContainer {
            orientation = Orientation.Vertical
            width = fill()
            height = fill()
            padding = Padding(80f.px, 0f.px)

            background = Sprite().apply {
                scaleType = ScaleType.Crop
                textureRegion = ResourceManager.getInstance().getTexture("menu-background")

                if (!Config.isSafeBeatmapBg()) {
                    textureRegion = ResourceManager.getInstance().getTexture("::background") ?: textureRegion
                }

                foreground = Box().apply {
                    applyTheme = {
                        color = it.accentColor * 0.1f
                        alpha = 0.9f
                    }
                }
            }

            container {
                width = fill()
                padding = Padding(0f.px, 20f.px)

                linearContainer {
                    orientation = Orientation.Horizontal
                    spacing = 12f.px
                    textButton {
                        leadingIcon = Sprite(ResourceManager.getInstance().getTexture("back-arrow"))
                        setText(string.multiplayer_lobby_back)
                        onActionUp = { back() }
                    }

                    textButton {
                        leadingIcon = Sprite(ResourceManager.getInstance().getTexture("plus"))
                        setText(string.multiplayer_lobby_create_room)
                        onActionUp = {
                            RoomCreateDialog(this@LobbyScene).show()
                        }
                    }

                    refreshButton = textButton {
                        leadingIcon = Sprite(ResourceManager.getInstance().getTexture("refresh"))
                        setText(string.multiplayer_lobby_refresh)
                        onActionUp = { shouldFetch = true }
                    }
                }

                container {
                    anchor = Anchor.TopRight
                    origin = Anchor.TopRight
                    height = fill()

                    +object : TextInput("") {

                        init {
                            key = "search"
                            width = 500f.px
                            height = fill()
                            placeholder = StringTable.get(string.multiplayer_lobby_search_rooms)
                        }

                        override fun onValueChanged() {
                            super.onValueChanged()
                            searchQuery = value
                        }

                    }

                    sprite {
                        textureRegion = ResourceManager.getInstance().getTexture("search-small")
                        size = Vec2(52f, 28f)
                        anchor = Anchor.CenterRight
                        origin = Anchor.CenterRight
                        applyTheme = { color = it.accentColor }
                    }
                }
            }

            container {
                width = fill()
                height = fill()

                messageContainer = linearContainer {
                    orientation = Orientation.Vertical
                    spacing = 8f.px
                    anchor = Anchor.Center
                    origin = Anchor.Center
                }

                scrollableContainer {
                    scrollAxes = Axis.Y
                    width = fill()
                    height = fill()
                    clipping = ClipMode.Bounds

                    roomContainer = linearContainer {
                        orientation = Orientation.Vertical
                        spacing = 8f.px
                        width = fill()
                        scaleOrigin = Anchor.Center
                    }
                }
            }

        }
    }

    override fun onUpdate(clock: FrameClock) {

        val currentTimeMillis = System.currentTimeMillis()

        refreshButton.isEnabled = !isFetching && currentTimeMillis - lastTimeUpdateMillis > FETCH_TIMEOUT

        if (shouldFetch && currentTimeMillis - lastTimeUpdateMillis > FETCH_TIMEOUT) {
            shouldFetch = false
            lastTimeUpdateMillis = currentTimeMillis
            fetchRooms()
        }

        super.onUpdate(clock)
    }


    override fun onDetached() {
        fetchScope.cancel(CancellationException())
    }


    private fun switchContainers(target: Container) {

        val opposite = if (target == roomContainer) messageContainer else roomContainer

        opposite.apply {
            clearModifiers(false, ModifierType.ScaleXY, ModifierType.Alpha)
            scaleTo(0.95f, 0.3f)
            fadeOut(0.3f)
        }

        target.apply {
            clearModifiers(false, ModifierType.ScaleXY, ModifierType.Alpha)

            scaleX = 0.95f
            scaleY = 0.95f
            alpha = 0f

            scaleTo(1f, 0.3f)
            fadeIn(0.3f)
        }
    }

    private fun fetchRooms() {

        if (isFetching) {
            Log.w("LobbyScene", "Already fetching room list, skipping request.")
            return
        }
        isFetching = true

        fetchScope.launch(CoroutineExceptionHandler { _, throwable ->
            Log.e("LobbyScene", "Error fetching multiplayer rooms", throwable)

            ToastLogger.showText(
                StringTable.format(string.multiplayer_lobby_fetch_error_toast, throwable.message),
                true
            )

            updateThread {
                messageContainer.apply {
                    clearChildren()

                    text {
                        font = ResourceManager.getInstance().getFont("smallFont")
                        applyTheme = { color = it.accentColor }
                        setText(string.multiplayer_lobby_fetch_error)
                    }
                }
            }

            isFetching = false
        }) {
            updateThread {
                messageContainer.apply {
                    clearChildren()

                    +CircularProgressBar().apply {
                        anchor = Anchor.Center
                        origin = Anchor.Center
                        size = Vec2(48f, 48f)
                    }
                }

                switchContainers(messageContainer)
                roomContainer.clearChildren()
            }

            val list = LobbyAPI.getRooms(
                query = searchQuery,
                sessionId = OnlineManager.getInstance().sessionId,
                uid = OnlineManager.getInstance().userId
            )

            updateThread {

                list.forEach {
                    roomContainer.plusAssign(RoomButton(this@LobbyScene, it))
                }

                if (list.isEmpty()) {
                    messageContainer.apply {
                        clearChildren()

                        text {
                            font = ResourceManager.getInstance().getFont("smallFont")
                            applyTheme = { color = it.accentColor }
                            setText(if (searchQuery.isNullOrEmpty()) string.multiplayer_lobby_no_rooms else string.multiplayer_lobby_no_results)
                        }
                    }
                } else {
                    switchContainers(roomContainer)
                }

                isFetching = false
            }
        }
    }


    override fun back() {
        Multiplayer.isMultiplayer = false
        GlobalManager.getInstance().songService.isGaming = false

        GlobalManager.getInstance().mainScene.show()
    }


    companion object {
        private const val FETCH_TIMEOUT = 1000L
    }
}