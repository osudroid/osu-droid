package com.osudroid.ui.v2.multi

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.edlplan.ui.fragment.WebViewFragment
import com.osudroid.multiplayer.Multiplayer
import com.osudroid.multiplayer.api.RoomAPI
import com.osudroid.multiplayer.api.data.*
import com.osudroid.multiplayer.api.data.PlayerStatus.*
import com.osudroid.multiplayer.api.data.RoomTeam.Blue
import com.osudroid.multiplayer.api.data.RoomTeam.Red
import com.osudroid.ui.OsuColors
import com.osudroid.ui.v2.*
import com.osudroid.utils.async
import com.osudroid.utils.updateThread
import com.osudroid.resources.R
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
import javax.microedition.khronos.opengles.GL10
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.helper.MD5Calculator
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import ru.nsu.ccfit.zuev.osu.online.OnlineManager

class RoomPlayerCard : LinearContainer() {
    private val teamColorBar: Button
    private val playerButton: RoomPlayerButton

    init {
        width = fill()
        orientation = Orientation.Horizontal
        padding = Padding(12f.px, 8f.px)
        spacing = 12f.px
        teamColorBar = Button().apply {
            applyTheme = {}
            width = fill(0.025f)
            height = fill()
        }

        playerButton = RoomPlayerButton()
        +playerButton
    }

    fun updateState(room: Room, player: RoomPlayer) {
        playerButton.updateState(room, player)

        if (room.isTeamVersus) {
            if (!teamColorBar.hasParent()) {
                add(0, teamColorBar)
            }

            teamColorBar.background?.color = when (player.team) {
                Blue -> Color4("#1E62E8") * 0.8f
                Red -> Color4("#E34444") * 0.8f
                null -> Theme.current.accentColor * 0.6f
            }

            if (player.id == OnlineManager.getInstance().userId) {
                teamColorBar.onActionUp = { showTeamDropdown() }
            } else {
                teamColorBar.onActionUp = null
            }
        } else {
            teamColorBar.removeSelf()
        }
    }

    fun cancelJobs() {
        playerButton.avatarJob?.cancel()
        playerButton.bannerJob?.cancel()
    }

    private fun showTeamDropdown() {
        Dropdown(teamColorBar).apply dropdown@{
            width = 100f.px
            addButton {
                text = "Red"
                onActionUp = {
                    RoomAPI.setPlayerTeam(Red)
                    this@dropdown.hide()
                }
            }

            addButton {
                text = "Blue"
                onActionUp = {
                    RoomAPI.setPlayerTeam(Blue)
                    this@dropdown.hide()
                }
            }
        }.show()
    }

    private class RoomPlayerButton : Button() {

        private lateinit var nameText: CompoundText
        private lateinit var rankText: Text

        private lateinit var innerContainer: LinearContainer
        private var modDisplay: Component? = null

        private val bannerSprite: Sprite
        private val avatarSprite: Sprite

        var bannerJob: Job? = null
            private set

        var avatarJob: Job? = null
            private set

        private val defaultBackground = Box().apply {
            radius = CornerRadius((12f).px)
            color = Theme.current.accentColor * 0.15f
            alpha = 0.5f
        }

        private var lastPlayerId = -1L
        private val defaultAvatar = ResourceManager.getInstance().getTexture("emptyavatar")

        private val hostIcon = Icon(Icon.Crown).apply {
            applyTheme = { color = it.accentColor }
            size = Vec2(24f)
        }

        private val mutedIcon = Icon(Icon.MicrophoneSlash).apply {
            applyTheme = { color = OsuColors.redLight }
            size = Vec2(24f)
        }

        private val missingBeatmapIcon = Sprite().apply {
            textureRegion = ResourceManager.getInstance().getTexture("missing")
            size = Vec2(24f)
        }

        override var applyTheme: Component.(Theme) -> Unit = { theme ->
            color = theme.accentColor
            alpha = if (isEnabled) 1f else 0.5f
        }


        init {
            width = fill()
            orientation = Orientation.Horizontal
            spacing = 12f.px
            padding = Padding(12f.px, 8f.px)

            bannerSprite = Sprite().apply {
                inheritAncestorsColor = false

                shape = object : Box() {
                    init {
                        radius = CornerRadius((12f).px)
                        color = Color4.Transparent
                    }

                    override fun beginDraw(gl: GL10) {
                        gl.glDepthMask(true)
                        super.beginDraw(gl)
                    }
                }

                scaleType = ScaleType.Crop
                setColor(0.25f, 0.25f, 0.25f)
            }

            avatarSprite = Sprite().apply {
                inheritAncestorsColor = false
                anchor = Anchor.CenterLeft
                origin = Anchor.CenterLeft
                size = Vec2(50f)

                shape = object : Box() {
                    init {
                        radius = CornerRadius((8f).px)
                        color = Color4.Transparent
                    }

                    override fun beginDraw(gl: GL10) {
                        gl.glDepthMask(true)
                        super.beginDraw(gl)
                    }
                }

                scaleType = ScaleType.Crop
                textureRegion = defaultAvatar
            }

            background = defaultBackground

            foreground = Box().apply {
                radius = CornerRadius((12f).px)
                paintStyle = PaintStyle.Outline
            }

            +avatarSprite

            container {
                width = fill()
                height = fill()

                innerContainer = linearContainer {
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    orientation = Orientation.Vertical
                    inheritAncestorsColor = false

                    nameText = compoundText {
                        spacing = 6f.px
                        applyTheme = { color = it.accentColor }
                    }
                }

                rankText = text {
                    anchor = Anchor.CenterRight
                    origin = Anchor.CenterRight
                    applyTheme = { color = it.accentColor * 0.8f }
                    font = ResourceManager.getInstance().getFont("CaptionFont")
                }
            }
        }

        override fun onDetached() {
            super.onDetached()

            avatarJob?.cancel()
            bannerJob?.cancel()
        }

        fun updateState(room: Room, player: RoomPlayer) {
            foreground!!.color = when (player.status) {
                Playing -> Theme.current.accentColor
                Ready -> Color4("#A0FFA0")
                NotReady, MissingBeatmap -> Color4("#FFA0A0")
            }

            if (lastPlayerId != player.id) {
                loadAvatar(player.id)
                loadBanner(player.id)
            }

            lastPlayerId = player.id
            nameText.text = player.name
            rankText.text = "#${player.rank}"

            updatePlayerIcons(room, player)

            missingBeatmapIcon.isVisible = player.status == MissingBeatmap

            if (Config.isPreferModAcronymInMultiplayer()) {
                if (modDisplay !is Text) {
                    modDisplay?.removeSelf()

                    modDisplay = Text().apply {
                        minHeight = 24f // Force to take space even if no mods are enabled
                        font = ResourceManager.getInstance().getFont("xs")
                        applyTheme = { color = it.accentColor * 0.8f }
                    }

                    innerContainer += modDisplay!!
                }

                (modDisplay as Text).text = player.mods.toDisplayModString()
            } else {
                if (modDisplay !is ModsIndicator) {
                    modDisplay?.removeSelf()

                    modDisplay = ModsIndicator().apply {
                        minHeight = 24f // Force to take space even if no mods are enabled
                        iconSize = 24f
                    }

                    innerContainer += modDisplay!!
                }

                (modDisplay as ModsIndicator).mods = if (room.gameplaySettings.isFreeMod) player.mods.values else null
            }

            onActionLongPress = {
                Dropdown(this@RoomPlayerButton).apply dropdown@{
                    maxWidth = 260f.px
                    addButton {
                        setText(R.string.multiplayer_room_player_menu_view_profile)
                        onActionUp = {
                            WebViewFragment()
                                .setURL(WebViewFragment.PROFILE_URL + player.id)
                                .show()
                            this@dropdown.hide()
                        }
                    }

                    if (player.id != Multiplayer.player!!.id) {
                        addButton {
                            setText(if (player.isMuted) R.string.multiplayer_room_player_menu_unmute else R.string.multiplayer_room_player_menu_mute)
                            onActionUp = {
                                player.isMuted = !player.isMuted
                                updatePlayerIcons(room, player)
                                this@dropdown.hide()
                            }
                        }

                        if (Multiplayer.isRoomHost) {
                            addButton {
                                setText(R.string.multiplayer_room_player_menu_transfer_host)
                                onActionUp = {
                                    UIConfirmDialog().apply {
                                        title = StringTable.format(R.string.multiplayer_room_player_transfer_dialog_title, player.name)
                                        text = StringTable.get(R.string.multiplayer_room_player_transfer_dialog_message)
                                        onConfirm = {
                                            if (Multiplayer.isConnected) {
                                                RoomAPI.setRoomHost(player.id)
                                            }
                                        }
                                    }.show()
                                    this@dropdown.hide()
                                }
                            }

                            addButton {
                                setText(R.string.multiplayer_room_player_menu_kick)
                                applyTheme = {
                                    color = Color4("#FFBFBF")
                                }
                                onActionUp = {
                                    UIConfirmDialog().apply {
                                        title = StringTable.format(R.string.multiplayer_room_player_kick_dialog_title, player.name)
                                        text = StringTable.get(R.string.multiplayer_room_player_kick_dialog_message)
                                        onConfirm = {
                                            if (Multiplayer.isConnected) {
                                                RoomAPI.kickPlayer(player.id)
                                            }
                                        }
                                    }.show()
                                    this@dropdown.hide()
                                }
                            }
                        }
                    }

                }.show()
            }
        }

        private fun loadAvatar(userId: Long) {
            val resourceManager = ResourceManager.getInstance()
            val avatarUrl = OnlineManager.getAvatarURL(userId)

            avatarJob?.cancel()
            avatarJob = null

            val avatarKey = MD5Calculator.getStringMD5(avatarUrl)
            val loadedTexture = resourceManager.getTextureIfLoaded(avatarKey)

            if (loadedTexture != null) {
                avatarSprite.textureRegion = loadedTexture
            } else {
                avatarSprite.textureRegion = defaultAvatar

                avatarJob = async {
                    ensureActive()

                    if (OnlineManager.getInstance().loadAvatarToTextureManager(avatarUrl)) {
                        ensureActive()

                        val texture = resourceManager.getAvatarTextureIfLoaded(avatarUrl)

                        updateThread {
                            if (lastPlayerId == userId) {
                                avatarSprite.textureRegion = texture ?: defaultAvatar
                            }
                        }
                    } else {
                        updateThread {
                            if (lastPlayerId == userId) {
                                avatarSprite.textureRegion = defaultAvatar
                            }
                        }
                    }
                }
            }
        }

        private fun loadBanner(userId: Long) {
            val resourceManager = ResourceManager.getInstance()
            val bannerUrl = OnlineManager.getProfileBannerURL(userId)

            bannerJob?.cancel()
            bannerJob = null

            val loadedTexture = resourceManager.getProfileBannerTextureIfLoaded(bannerUrl)

            if (loadedTexture != null) {
                bannerSprite.textureRegion = loadedTexture
                background = bannerSprite
            } else {
                bannerSprite.textureRegion = null
                background = defaultBackground

                bannerJob = async {
                    ensureActive()

                    if (OnlineManager.getInstance().loadProfileBannerToTextureManager(bannerUrl)) {
                        ensureActive()

                        val texture = resourceManager.getProfileBannerTextureIfLoaded(bannerUrl)

                        updateThread {
                            if (lastPlayerId == userId) {
                                bannerSprite.textureRegion = texture
                                if (texture != null) {
                                    background = bannerSprite
                                }
                            }
                        }
                    } else {
                        updateThread {
                            if (lastPlayerId == userId) {
                                background = defaultBackground
                            }
                        }
                    }
                }
            }
        }

        private fun updatePlayerIcons(room: Room, player: RoomPlayer) {
            hostIcon.removeSelf()
            mutedIcon.removeSelf()
            missingBeatmapIcon.removeSelf()

            nameText.trailingIcon = LinearContainer().apply {
                orientation = Orientation.Horizontal
                spacing = 6f.px
                if (player.id == room.host) {
                    +hostIcon
                }

                if (player.isMuted) {
                    +mutedIcon
                }

                if (player.status == MissingBeatmap) {
                    +missingBeatmapIcon
                }
            }
        }
    }
}