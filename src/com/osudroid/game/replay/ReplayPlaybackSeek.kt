package com.osudroid.game.replay

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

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
import com.reco1l.framework.math.Vec4
import java.text.DecimalFormat
import kotlin.math.abs
import ru.nsu.ccfit.zuev.osu.ResourceManager

class ReplayPlaybackSeek : LinearContainer() {
    /**
     * Called when the user seeks to a position. The argument is the target time in seconds.
     */
    var onSeek: ((Float) -> Unit)? = null

    /**
     * Whether the user has paused playback via the play/pause button.
     */
    var isPlaybackPaused = false
        private set

    /**
     * Called when the user presses the play/pause button. The argument is `true` when pausing, `false` when resuming.
     */
    var onPauseToggle: ((Boolean) -> Unit)? = null

    private var minDuration = 0f
    private var totalDuration = 0f
    private var rawCurrentSeconds = 0f
    private var isUserDragging = false

    private val secondsFormatter = DecimalFormat("00")

    private val seekBar = FormSeekBar().apply {
        label = "Seek"
        control.min = 0f
        control.max = 0f
        showResetButton = false

        valueFormatter = {
            val seconds = (rawCurrentSeconds - minDuration).toInt()
            val duration = (totalDuration - minDuration).toInt().coerceAtLeast(0)

            val sAbs = abs(seconds)
            val sign = if (seconds < 0) "-" else ""

            "$sign${sAbs / 60}:${secondsFormatter.format(sAbs % 60)} / ${duration / 60}:${secondsFormatter.format(duration % 60)}"
        }

        onValueChanged = {
            if (isUserDragging) {
                rawCurrentSeconds = it
            }
        }

        control.onStartDragging = { isUserDragging = true }

        control.onStopDragging = {
            isUserDragging = false
            onSeek?.invoke(value)
        }
    }

    init {
        orientation = Orientation.Vertical
        width = fill()

        +seekBar

        linearContainer {
            spacing = 10f.px
            padding = Padding(0f.px, 16f.px)
            anchor = Anchor.TopCenter
            origin = Anchor.TopCenter

            fun addSeekButton(delta: Float) = textButton {
                text = "%+d s".format(delta.toInt())
                height = 42f.px
                padding = Padding(12f.px, 0f.px)
                onActionUp = { onSeek?.invoke((seekBar.value + delta).coerceIn(minDuration, totalDuration)) }
            }

            addSeekButton(-10f)
            addSeekButton(-1f)

            iconButton {
                val resourceManager = ResourceManager.getInstance()

                height = 42f.px
                padding = Padding(12f.px, 0f.px)
                icon = resourceManager.getTexture("music_pause")

                onActionUp = {
                    isPlaybackPaused = !isPlaybackPaused
                    icon = resourceManager.getTexture(if (isPlaybackPaused) "music_play" else "music_pause")
                    onPauseToggle?.invoke(isPlaybackPaused)
                }
            }

            addSeekButton(1f)
            addSeekButton(10f)
        }
    }

    /**
     * Updates the seek bar to reflect the current playback position.
     * Should be called from the game update thread each frame.
     *
     * @param currentSeconds The current playback position in seconds.
     * @param minSeconds The earliest seekable position in seconds (first object's start time).
     * @param maxSeconds The latest seekable position in seconds (last object's end time).
     */
    fun updateSeekPosition(currentSeconds: Float, minSeconds: Float, maxSeconds: Float) {
        if (isUserDragging) {
            return
        }

        minDuration = minSeconds
        totalDuration = maxSeconds
        rawCurrentSeconds = currentSeconds
        seekBar.control.min = minSeconds
        seekBar.control.max = maxSeconds

        if (currentSeconds < minSeconds) {
            // During lead-in, the slider stays pinned at min, so its value won't change and
            // valueFormatter won't be triggered automatically. Force a refresh to update the displayed time.
            seekBar.onControlValueChanged()
        } else {
            seekBar.value = currentSeconds.coerceAtMost(maxSeconds)
        }
    }
}