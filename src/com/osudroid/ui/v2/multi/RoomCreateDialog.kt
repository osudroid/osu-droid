package com.osudroid.ui.v2.multi

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.resources.R.string
import com.osudroid.multiplayer.api.*
import com.osudroid.multiplayer.api.data.*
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

class RoomCreateDialog(lobbyScene: LobbyScene) : Dialog<ScrollableContainer>(ScrollableContainer().apply {
    scrollAxes = Axis.Y
    width = fill()
    height = 360f.px
    clipping = ClipMode.Bounds
}) {
    init {

        val form = FormContainer().apply {
            width = fill()
            padding = Padding(24f.px, 16f.px)
            orientation = Orientation.Vertical

            onSubmit = { data ->
                async {
                    LoadingScreen().show()

                    val name = (data["name"] as? String)?.takeUnless(String::isBlank) ?: StringTable.format(string.multiplayer_lobby_create_room_name_default, OnlineManager.getInstance().username)
                    val password = (data["password"] as? String).orEmpty().takeUnless(String::isBlank)
                    val capacity = (data["capacity"] as Float).toInt()

                    val beatmap = GlobalManager.getInstance().selectedBeatmap?.let {

                        RoomBeatmap(
                            md5 = it.md5,
                            title = it.title,
                            artist = it.artist,
                            creator = it.creator,
                            version = it.version
                        )
                    }

                    try {

                        val roomId = LobbyAPI.createRoom(
                            name = name,
                            beatmap = beatmap,
                            hostUID = OnlineManager.getInstance().userId,
                            sessionId = OnlineManager.getInstance().sessionId,
                            password = password,
                            maxPlayers = capacity
                        )

                        RoomAPI.connectToRoom(
                            roomId = roomId,
                            userId = OnlineManager.getInstance().userId,
                            gameSessionId = OnlineManager.getInstance().sessionId,
                            roomPassword = password
                        )

                    } catch (e: Exception) {
                        setScene(lobbyScene)
                        ToastLogger.showText("Failed to create a room: ${e.message}", true)
                        e.printStackTrace()
                    }

                }
            }

            +FormInput(StringTable.format(string.multiplayer_lobby_create_room_name_default, OnlineManager.getInstance().username)).apply {
                key = "name"
                width = fill()
                label = StringTable.get(string.multiplayer_lobby_room_name)
            }

            +FormInput().apply {
                key = "password"
                width = fill()
                label = StringTable.get(string.multiplayer_lobby_room_password)
            }

            +FormSeekBar(8f).apply {
                key = "capacity"
                width = fill()
                label = StringTable.get(string.multiplayer_lobby_room_capacity)
                control.max = 16f
                control.min = 2f
                control.step = 1f
                valueFormatter = { it.toInt().toString() }
            }

        }

        innerContent.plusAssign(form)

        title = StringTable.get(string.multiplayer_lobby_create_room)

        addButton(TextButton().apply {
            text = StringTable.get(string.multiplayer_lobby_create_room_accept)
            isSelected = true
            onActionUp = {
                form.submit()
            }
        })

        addButton(TextButton().apply {
            text = StringTable.get(string.multiplayer_lobby_create_room_cancel)
            onActionUp = { hide() }
        })
    }
}
