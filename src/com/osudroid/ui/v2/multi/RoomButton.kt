package com.osudroid.ui.v2.multi

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.resources.R.string
import com.osudroid.multiplayer.*
import com.osudroid.multiplayer.api.*
import com.osudroid.multiplayer.api.data.*
import com.osudroid.ui.v2.*
import com.osudroid.utils.async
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
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import com.reco1l.verktex.ui.dialog.Dialog
import ru.nsu.ccfit.zuev.osu.menu.*
import ru.nsu.ccfit.zuev.osu.online.*

class RoomButton(val lobbyScene: LobbyScene, val room: Room) : Button() {

    init {
        width = fill()
        // The engine's buttons have the height of their size variant.
        height = wrap()
        padding = Padding(12f.px, 16f.px)
        // Override the default background
        background = Background.Color(Color4.Black.alpha(0.25f))

        // Its children have colors of their own, which its color would tint.
        color = Colors.White

        container {
            width = fill()

            linearContainer {
                orientation = Orientation.Vertical
                spacing = 8f.px

                linearContainer {
                    spacing = 4f.px
                    sprite {
                        origin = Anchor.CenterLeft
                        anchor = Anchor.CenterLeft
                        textureRegion = ResourceManager.getInstance().getTexture(if (room.isLocked) "lock" else "unlock")
                        width = 20f.px
                        height = 20f.px
                        color = themed { palette.accent }
                    }

                    text {
                        origin = Anchor.CenterLeft
                        anchor = Anchor.CenterLeft
                        font = ResourceManager.getInstance().getFont("smallFont")
                        text = room.name
                        color = themed { palette.accent }
                    }
                }

                text {
                    font = ResourceManager.getInstance().getFont("xs")
                    text = room.playerNames.takeUnless { it.isEmpty() }
                        ?: if (room.playerCount > 0) "${room.playerCount} player${if (room.playerCount != 1) "s" else ""}"
                           else StringTable.get(string.multiplayer_room_no_players)
                    color = themed { palette.accent }
                    alpha = 0.95f
                }

                linearContainer {
                    spacing = 8f.px
                    badge {
                        density = Badge.Density.Small
                        text = StringTable.get(when (room.teamMode) {
                            TeamMode.HeadToHead -> string.multiplayer_room_head_to_head
                            TeamMode.TeamVS -> string.multiplayer_room_team_versus
                        })
                    }

                    badge {
                        density = Badge.Density.Small
                        text = StringTable.get(when (room.winCondition) {
                            WinCondition.ScoreV1 -> string.multiplayer_room_score_v1
                            WinCondition.ScoreV2 -> string.multiplayer_room_score_v2
                            WinCondition.Accuracy -> string.multiplayer_room_highest_accuracy
                            WinCondition.MaxCombo -> string.multiplayer_room_maximum_combo
                        })
                    }

                    labeledBadge {
                        density = Badge.Density.Small
                        label = StringTable.get(string.multiplayer_room_players)
                        value = "${room.playerCount}/${room.maxPlayers}"
                    }

                    if (room.gameplaySettings.isFreeMod) {
                        badge {
                            density = Badge.Density.Small
                            color = themed { palette.accent.scale(0.1f) }
                            background = Background.Color(themed { palette.accent.alpha(1f) })
                            text = StringTable.get(string.multiplayer_room_free_mods)
                        }
                    }
                }

                if (room.mods.isNotEmpty()) {
                    +ModsIndicator().apply {
                        mods = room.mods.values
                        iconSize = 24f
                    }
                }
            }

            text {
                origin = Anchor.TopRight
                anchor = Anchor.TopRight
                font = ResourceManager.getInstance().getFont("smallFont")
                scaleOrigin = Anchor.TopRight
                scale = 0.85f
                text = StringTable.get(when (room.status) {
                    RoomStatus.ChangingBeatmap -> string.multiplayer_room_status_changing_beatmap
                    RoomStatus.Playing -> string.multiplayer_room_status_playing
                    else -> string.multiplayer_room_status_idle
                })
                color = themed { palette.accent }
            }
        }

        onActionUp = {
            if (room.isLocked) {

                val form: FormContainer

                object : Dialog<FormContainer>(FormContainer().apply {
                    width = fill()
                    padding = Padding(24f.px, 16f.px)
                    form = this

                    +FormInput().apply {
                        key = "password"
                        width = fill()
                        label = StringTable.get(string.multiplayer_lobby_room_password)
                    }

                    onSubmit = {
                        connectToRoom(it["password"] as? String)
                    }
                }) {
                    init {
                        title = StringTable.get(string.multiplayer_lobby_join_room)

                        addButton(TextButton().apply {
                            text = StringTable.get(string.multiplayer_lobby_join_room_accept)
                            isSelected = true
                            onActionUp = { form.submit() }
                        })

                        addButton(TextButton().apply {
                            text = StringTable.get(string.multiplayer_lobby_join_room_cancel)
                            onActionUp = { hide() }
                        })
                    }
                }.show()
            } else {
                connectToRoom()
            }
        }
    }


    fun connectToRoom(password: String? = null) {

        Multiplayer.log("Trying to connect socket...")
        LoadingScreen().show()

        async {

            try {
                RoomAPI.connectToRoom(
                    roomId = room.id,
                    userId = OnlineManager.getInstance().userId,
                    gameSessionId = OnlineManager.getInstance().sessionId,
                    roomPassword = password
                )
            } catch (e: Exception) {
                ToastLogger.showText("Failed to connect to the room: ${e.javaClass} - ${e.message}", true)
                Multiplayer.log(e)

                setScene(lobbyScene)
            }
        }

    }

}