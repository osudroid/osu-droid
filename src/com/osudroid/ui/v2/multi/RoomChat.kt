package com.osudroid.ui.v2.multi

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import android.icu.text.SimpleDateFormat
import com.osudroid.multiplayer.*
import com.osudroid.multiplayer.api.*
import com.osudroid.multiplayer.api.data.*
import com.osudroid.utils.*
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
import ru.nsu.ccfit.zuev.osu.*
import ru.nsu.ccfit.zuev.osu.helper.StringTable
import java.util.LinkedList

/**
 * Because we're pros we want to highlight us.
 */
private val DEVELOPERS = longArrayOf(
    51076, // Rian8337
    55374, // Acivev
    307054 // Reco1l
)


class RoomChat : LinearContainer() {

    /**
     * Height of the chat button.
     */
    val buttonHeight
        get() = button.bounds.height

    /**
     * Whether the chat is currently expanded.
     */
    var isExpanded = false
        private set(value) {
            if (field != value) {
                field = value
                button.updateState()
            }
        }

    private val messages = LinkedList<Message>()
    private val timestampFormat = SimpleDateFormat("HH:mm:ss")

    private val button = ChatButton()
    private val body = LinearContainer()

    private lateinit var input: TextInput
    private lateinit var messageContainer: LinearContainer

    private var messagesChanged = false

    init {

        // Force the main container to fill the entire screen so that the chat can be closed by
        // tapping outside of it (see onInputEvent).
        width = fill()
        height = fill()

        linearContainer {
            width = fill()
            orientation = Orientation.Vertical
            anchor = Anchor.BottomCenter
            origin = Anchor.BottomCenter
            background = Background.Color(themed { palette.accent.scale(0.1f).alpha(0.9f) })
            // Only a press outside of it closes the chat, scrolling its messages doesn't.
            isInterceptingInput = true

            +button
            +body.apply {
                width = fill()
                height = 0f.px
                orientation = Orientation.Vertical

                scrollableContainer {
                    width = fill()
                    height = (body_height - 84f).px // Input height based of button height plus padding
                    scrollAxes = Axis.Y
                    clipping = ClipMode.Bounds

                    messageContainer = linearContainer {
                        width = fill()
                        orientation = Orientation.Vertical

                        repeat(max_messages) {
                            +(MessageComponent())
                        }
                    }
                }

                linearContainer {
                    width = fill()
                    padding = Padding(80f.px, 12f.px)
                    spacing = 8f.px

                    +TextInput("").apply {
                        height = fill()
                        maxCharacters = 200
                        placeholder = "Type a message..."
                        onConfirm = { sendMessage() }
                        width = fill()

                        input = this
                    }

                    textButton {
                        trailingIcon = TextureIcon(ResourceManager.getInstance().getTexture("send"))
                        isSelected = true
                        text = StringTable.get(R.string.multiplayer_room_chat_send)
                        onActionUp = { sendMessage() }
                    }
                }
            }
        }
    }


    private fun sendMessage() {

        val text = input.value.trim().take(200)
        if (text.isEmpty()) {
            return
        }

        input.value = ""

        async {
            try {
                RoomAPI.sendMessage(text)
            } catch (e: Exception) {
                onSystemChatMessage(StringTable.format(R.string.multiplayer_room_chat_error, e.message), "#FFBFBF")
                e.printStackTrace()
            }
        }
    }

    private fun appendMessage(message: Message) {

        if (Verktex.scene != GlobalManager.getInstance().gameScene.scene) {
            ResourceManager.getInstance().getSound("heartbeat")?.play(0.75f)
        }

        messages.add(message)
        if (messages.size > max_messages) {
            messages.pollFirst()
        }

        button.updateState()
        messagesChanged = true
    }


    fun show() {
        if (parent == null) {
            Verktex.addOverlay(this)
        }
    }

    fun hide() {
        Verktex.removeOverlay(this)
    }

    fun expand() {
        if (!isExpanded) {
            isExpanded = true
            body.heightTo(body_height, 0.4f, Easing.OutExpo)
        }
    }

    @JvmOverloads
    fun collapse(immediate: Boolean = false) {
        if (isExpanded) {
            isExpanded = false
            input.blur()

            body.apply {

                if (immediate) {
                    height = 0f.px
                } else {
                    heightTo(0f, 0.4f, Easing.OutExpo)
                }
            }
        }
    }


    fun onRoomChatMessage(player: RoomPlayer, message: String) = updateThread {
        appendMessage(
            PlayerMessage(
                player = player,
                content = message
            )
        )
    }

    fun onSystemChatMessage(message: String, color: String) = updateThread {
        Multiplayer.log("System message: $message")

        appendMessage(
            SystemMessage(
                color = Color3(color),
                content = message
            )
        )
    }

    override fun onDetached() {
        super.onDetached()
        collapse(true)
    }

    override fun onUpdate(clock: FrameClock) {

        if (messagesChanged) {
            messagesChanged = false

            for (i in max_messages - 1 downTo 0) {
                val messageComponent = messageContainer[i] as MessageComponent
                messageComponent.message = if (i < messages.size) messages[i] else null
            }
        }

        super.onUpdate(clock)
    }

    override fun onInputEvent(event: InputEvent): Boolean {
        if (super.onInputEvent(event)) {
            return true
        }

        // A press outside of the chat closes it.
        if (event is PointerEvent && event.action == PointerEvent.Action.Down) {
            collapse()
        }
        return false
    }


    private fun getPlayerTagColor(player: RoomPlayer): Color3 {
        return Color3(
            when {
                player.id in DEVELOPERS -> "#F280FF"
                player.isHost -> "#00FFEA"
                else -> "#8282A8"
            }
        )
    }


    inner class ChatButton : ClickableContainer() {

        private lateinit var tagText: Text
        private lateinit var messageText: Text


        init {
            width = fill()
            background = Background.Color(themed { palette.accent.scale(0.15f).alpha(0.5f) })

            linearContainer {
                width = fill()
                orientation = Orientation.Horizontal
                padding = Padding(80f.px, 18f.px)
                spacing = 12f.px

                sprite {
                    texture = ResourceManager.getInstance().getTexture("chat")
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    color = themed { palette.accent }
                    width = 28f.px
                    height = 28f.px
                }

                linearContainer {
                    width = fill()
                    height = fill()
                    orientation = Orientation.Horizontal

                    tagText = text {
                        text = StringTable.get(R.string.multiplayer_room_chat)
                        anchor = Anchor.CenterLeft
                        origin = Anchor.CenterLeft
                        color = theme.resolved.palette.accent
                    }

                    messageText = text {
                        width = fill()
                        height = fill()
                        wrapText = false
                        clipping = ClipMode.Bounds
                        anchor = Anchor.CenterLeft
                        origin = Anchor.CenterLeft
                        color = themed { palette.accent }
                    }
                }
            }

            onActionUp = { if (isExpanded) collapse() else expand() }
        }


        fun updateState() {
            val lastMessage = messages.peekLast()

            if (isExpanded || lastMessage == null) {
                tagText.apply {
                    text = StringTable.get(R.string.multiplayer_room_chat)
                    color = theme.resolved.palette.accent
                }
                messageText.text = ""
            } else {
                tagText.apply {
                    text = "${if (lastMessage is PlayerMessage) lastMessage.player.name else StringTable.get(R.string.multiplayer_room_chat_system)}: "
                    color = if (lastMessage is PlayerMessage) getPlayerTagColor(lastMessage.player) else theme.resolved.palette.accent
                }
                messageText.text = lastMessage.content.substringBefore('\n')
            }
        }
    }


    inner class MessageComponent : Container() {

        var message: Message? = null
            set(value) {
                if (field != value) {
                    field = value
                    messageChanged = true
                }
            }


        private var messageChanged = false


        init {
            width = fill()
            padding = Padding(80f.px, 0f.px)
        }


        override fun onUpdate(clock: FrameClock) {

            if (messageChanged) {
                messageChanged = false

                clearChildren()

                val message = message ?: return
                val messageIndex = messages.indexOf(message)

                background = if (messageIndex % 2 == 0) STRIPE_BACKGROUND else Background.None

                if (message is SystemMessage) {
                    text {
                        width = fill()
                        anchor = Anchor.CenterLeft
                        origin = Anchor.CenterLeft
                        text = message.content
                        padding = Padding(12f.px)
                        color = message.color
                        alignment = Anchor.Center
                    }
                } else if (message is PlayerMessage) {

                    val showSender = messageIndex == 0
                        || messages[messageIndex - 1] !is PlayerMessage
                        || (messages[messageIndex - 1] as PlayerMessage).player.id != message.player.id

                    container {
                        width = fill(0.25f)

                        text {
                            color = themed { palette.accent.scale(0.5f) }
                            text = timestampFormat.format(message.time)
                        }

                        if (showSender) {
                            text {
                                anchor = Anchor.TopRight
                                origin = Anchor.TopRight
                                color = getPlayerTagColor(message.player)
                                text = message.player.name
                            }
                        }
                    }

                    text {
                        width = fill(0.75f)
                        padding = Padding(left = 12f.px)
                        anchor = Anchor.TopRight
                        origin = Anchor.TopRight
                        color = themed { palette.accent }
                        text = message.content
                    }
                } else {
                    // Technically should never happen.
                    isVisible = false
                }
            }

            super.onUpdate(clock)
        }

    }


    companion object {
        private const val max_messages = 50
        private const val body_height = 420f

        private val STRIPE_BACKGROUND = Background.Color(themed { palette.accent.scale(0.09f).alpha(0.5f) })
    }
}


//region Messages

interface Message {
    val content: String
    val time: Long
}

data class PlayerMessage(
    val player: RoomPlayer,

    override val content: String,
    override val time: Long = System.currentTimeMillis(),
) : Message

data class SystemMessage(
    val color: Color3,

    override val content: String,
    override val time: Long = System.currentTimeMillis(),
) : Message

//endregion