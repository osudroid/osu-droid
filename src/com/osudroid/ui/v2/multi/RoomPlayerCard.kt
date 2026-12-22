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
import com.reco1l.verktex.ui.dialog.*
import com.reco1l.verktex.graphics.*
import com.reco1l.verktex.texture.*
import com.reco1l.verktex.time.*
import com.reco1l.verktex.input.*
import com.osudroid.ui.*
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
            width = fill(0.025f)
            height = fill()
        }

        playerButton = RoomPlayerButton()
        +playerButton
    }

    fun updateState(room: Room, player: RoomPlayer) {
        playerButton.updateState(room, player)

        if (room.isTeamVersus) {
            if (teamColorBar.parent == null) {
                add(0, teamColorBar)
            }

            val teamColor = when (player.team) {
                Blue -> Color3(0x1E62E8).scale(0.8f)
                Red -> Color3(0xE34444).scale(0.8f)
                null -> theme.resolved.palette.accent.scale(0.6f)
            }
            teamColorBar.background = Background.Color(teamColor.alpha(1f))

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

        private lateinit var nameText: Text
        private lateinit var nameIcons: LinearContainer
        private lateinit var rankText: Text

        private lateinit var innerContainer: LinearContainer
        private var modDisplay: Component? = null

        private val avatarSprite: Sprite

        var bannerJob: Job? = null
            private set

        var avatarJob: Job? = null
            private set

        private val defaultBackground = Background.Color(themed { palette.accent.scale(0.15f).alpha(0.5f) })

        private var lastPlayerId = -1L
        private val defaultAvatar = ResourceManager.getInstance().getTexture("emptyavatar")

        private val hostIcon = Icon(FAIcon.Crown).apply {
            color = themed { palette.accent }
            iconSize = 24f.px
        }

        private val mutedIcon = Icon(FAIcon.MicrophoneSlash).apply {
            color = Color3(OsuColors.redLight.red, OsuColors.redLight.green, OsuColors.redLight.blue)
            iconSize = 24f.px
        }

        private val missingBeatmapIcon = Sprite().apply {
            textureRegion = ResourceManager.getInstance().getTexture("missing")
            width = 24f.px
            height = 24f.px
        }


        init {
            width = fill()
            height = wrap()
            padding = Padding(12f.px, 8f.px)
            radius = CornerRadius(12f.px)

            // Its children have colors of their own, which its color would tint.
            color = Colors.White

            avatarSprite = Sprite().apply {
                anchor = Anchor.CenterLeft
                origin = Anchor.CenterLeft
                width = 50f.px
                height = 50f.px
                radius = CornerRadius(8f.px)
                clipping = ClipMode.Bounds
                scaleType = ScaleType.Crop
                textureRegion = defaultAvatar
            }

            background = defaultBackground
            border = Border(2f.px, theme.resolved.palette.accent)

            // A button isn't a linear container: its content is laid out in a row of its own.
            linearContainer {
            width = fill()
            orientation = Orientation.Horizontal
            spacing = 12f.px

            +avatarSprite

            container {
                width = fill()
                height = fill()

                innerContainer = linearContainer {
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    orientation = Orientation.Vertical

                    linearContainer {
                        orientation = Orientation.Horizontal
                        spacing = 6f.px

                        nameText = text {
                            color = themed { palette.accent }
                        }

                        nameIcons = linearContainer {
                            orientation = Orientation.Horizontal
                            spacing = 6f.px
                        }
                    }
                }

                rankText = text {
                    anchor = Anchor.CenterRight
                    origin = Anchor.CenterRight
                    color = themed { palette.accent.scale(0.8f) }
                    font = ResourceManager.getInstance().getFont("CaptionFont")
                }
            }
            }
        }

        override fun onDetached() {
            super.onDetached()

            avatarJob?.cancel()
            bannerJob?.cancel()
        }

        fun updateState(room: Room, player: RoomPlayer) {
            alpha = if (isEnabled) 1f else 0.5f

            border = Border(2f.px, when (player.status) {
                Playing -> theme.resolved.palette.accent
                Ready -> Color3(0xA0FFA0)
                NotReady, MissingBeatmap -> Color3(0xFFA0A0)
            })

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
                        minHeight = 24f.px // Force to take space even if no mods are enabled
                        font = ResourceManager.getInstance().getFont("xs")
                        color = themed { palette.accent.scale(0.8f) }
                    }

                    innerContainer += modDisplay!!
                }

                (modDisplay as Text).text = player.mods.toDisplayModString()
            } else {
                if (modDisplay !is ModsIndicator) {
                    modDisplay?.removeSelf()

                    modDisplay = ModsIndicator().apply {
                        minHeight = 24f.px // Force to take space even if no mods are enabled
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
                        text = StringTable.get(R.string.multiplayer_room_player_menu_view_profile)
                        onActionUp = {
                            WebViewFragment()
                                .setURL(WebViewFragment.PROFILE_URL + player.id)
                                .show()
                            this@dropdown.hide()
                        }
                    }

                    if (player.id != Multiplayer.player!!.id) {
                        addButton {
                            text = StringTable.get(if (player.isMuted) R.string.multiplayer_room_player_menu_unmute else R.string.multiplayer_room_player_menu_mute)
                            onActionUp = {
                                player.isMuted = !player.isMuted
                                updatePlayerIcons(room, player)
                                this@dropdown.hide()
                            }
                        }

                        if (Multiplayer.isRoomHost) {
                            addButton {
                                text = StringTable.get(R.string.multiplayer_room_player_menu_transfer_host)
                                onActionUp = {
                                    ConfirmDialog().apply {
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
                                text = StringTable.get(R.string.multiplayer_room_player_menu_kick)
                                color = Color3(0xFFBFBF)
                                onActionUp = {
                                    ConfirmDialog().apply {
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

        // The banner is the button's background, darkened, in its rounded corners.
        private fun bannerBackground(texture: Texture.Region) =
            Background.Texture(texture, ScaleType.Crop, tint = Color3(0.25f, 0.25f, 0.25f).alpha(1f))

        private fun loadBanner(userId: Long) {
            val resourceManager = ResourceManager.getInstance()
            val bannerUrl = OnlineManager.getProfileBannerURL(userId)

            bannerJob?.cancel()
            bannerJob = null

            val loadedTexture = resourceManager.getProfileBannerTextureIfLoaded(bannerUrl)

            if (loadedTexture != null) {
                background = bannerBackground(loadedTexture)
            } else {
                background = defaultBackground

                bannerJob = async {
                    ensureActive()

                    if (OnlineManager.getInstance().loadProfileBannerToTextureManager(bannerUrl)) {
                        ensureActive()

                        val texture = resourceManager.getProfileBannerTextureIfLoaded(bannerUrl)

                        updateThread {
                            if (lastPlayerId == userId && texture != null) {
                                background = bannerBackground(texture)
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
            nameIcons.clearChildren()

            if (player.id == room.host) {
                nameIcons += hostIcon
            }

            if (player.isMuted) {
                nameIcons += mutedIcon
            }

            if (player.status == MissingBeatmap) {
                nameIcons += missingBeatmapIcon
            }
        }
    }
}
