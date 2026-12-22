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
        // Drawn under the display's cutouts.
        padding = Padding.Zero

        ResourceManager.getInstance().loadHighQualityAsset("refresh", "refresh.png")
        ResourceManager.getInstance().loadHighQualityAsset("search-small", "search-small.png")

        // Background, dimmed.
        sprite {
            width = fill()
            height = fill()
            scaleType = ScaleType.Crop
            textureRegion = ResourceManager.getInstance().getTexture("menu-background")

            if (!Config.isSafeBeatmapBg()) {
                textureRegion = ResourceManager.getInstance().getTexture("::background") ?: textureRegion
            }
        }

        box {
            width = fill()
            height = fill()
            color = themed { palette.accent.scale(0.1f) }
            alpha = 0.9f
        }

        linearContainer {
            orientation = Orientation.Vertical
            width = fill()
            height = fill()
            padding = Padding(80f.px, 0f.px)

            container {
                width = fill()
                padding = Padding(0f.px, 20f.px)

                linearContainer {
                    orientation = Orientation.Horizontal
                    spacing = 12f.px
                    textButton {
                        leadingIcon = TextureIcon(ResourceManager.getInstance().getTexture("back-arrow"))
                        text = StringTable.get(string.multiplayer_lobby_back)
                        onActionUp = { back() }
                    }

                    textButton {
                        leadingIcon = TextureIcon(ResourceManager.getInstance().getTexture("plus"))
                        text = StringTable.get(string.multiplayer_lobby_create_room)
                        onActionUp = {
                            RoomCreateDialog(this@LobbyScene).show()
                        }
                    }

                    refreshButton = textButton {
                        leadingIcon = TextureIcon(ResourceManager.getInstance().getTexture("refresh"))
                        text = StringTable.get(string.multiplayer_lobby_refresh)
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
                        width = 52f.px
                        height = 28f.px
                        anchor = Anchor.CenterRight
                        origin = Anchor.CenterRight
                        color = themed { palette.accent }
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
            scaleTo(0.95f, 0.3f)
            fadeOut(0.3f)
        }

        target.apply {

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
                        color = themed { palette.accent }
                        text = StringTable.get(string.multiplayer_lobby_fetch_error)
                    }
                }
            }

            isFetching = false
        }) {
            updateThread {
                messageContainer.apply {
                    clearChildren()

                    +LoadingIndicator().apply {
                        anchor = Anchor.Center
                        origin = Anchor.Center
                        width = 48f.px
                        height = 48f.px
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
                            color = themed { palette.accent }
                            text = StringTable.get(if (searchQuery.isNullOrEmpty()) string.multiplayer_lobby_no_rooms else string.multiplayer_lobby_no_results)
                        }
                    }
                } else {
                    switchContainers(roomContainer)
                }

                isFetching = false
            }
        }
    }


    fun back() {
        Multiplayer.isMultiplayer = false
        GlobalManager.getInstance().songService.isGaming = false

        GlobalManager.getInstance().mainScene.show()
    }


    companion object {
        private const val FETCH_TIMEOUT = 1000L
    }
}