package com.osudroid.ui.v2

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import android.text.InputType
import androidx.annotation.IdRes
import com.osudroid.ui.v1.SettingsFragment
import com.osudroid.utils.mainThread
import com.osudroid.utils.updateThread
import com.osudroid.resources.R.string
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
import com.reco1l.osu.ui.PromptDialog
import com.osudroid.beatmaps.DroidHitWindow
import com.osudroid.math.Interpolation
import com.osudroid.utils.median
import com.osudroid.utils.standardDeviation
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import ru.nsu.ccfit.zuev.audio.Status
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager
import ru.nsu.ccfit.zuev.osu.helper.StringTable

object CalibrationScene : Scene() {

    override val showsSceneBelow
        get() = true
    internal var OFFSET_MIN = -500
    internal var OFFSET_MAX = 500

    private const val APPROACH_SCALE_START = 3f
    private const val CIRCLE_DIAMETER = 130f
    private const val STEP_MS = 1
    private const val STEP_MS_LONG = 10
    private const val STEP_BPM = 1
    private const val STEP_BPM_LONG = 10
    private const val MAX_TAP_SAMPLES = 20

    private var currentBpm = 60

    private val beatInterval
        get() = 60f / currentBpm

    private var beatTimer = 0f
    private var metronomeTime = 0.0
    private var pendingOffset = 0

    private val judgementHitWindow = DroidHitWindow(10f)
    private val tapOffsets = mutableListOf<Double>()
    private var wasMusicPlaying = false
    private var successfulTapStreak = 0

    /**
     * Invoked on the main thread after the overlay closes (Back or SET).
     * Set by the caller so that the current settings can re-show itself (e.g. Settings → Audio).
     */
    internal var settingsFragment: SettingsFragment? = null

    private lateinit var approachCircle: Arc
    private lateinit var hitCircleFill: Circle
    private lateinit var rippleCircle: Arc
    private var circleContainer: Container
    private lateinit var bpmValueText: TextButton
    private lateinit var offsetValueText: TextButton
    private lateinit var tapFeedbackText: Text
    private lateinit var judgementText: Text
    private lateinit var streakText: Text
    private lateinit var highPrecisionToggle: Checkbox

    init {
        // Drawn under the display's cutouts.
        padding = Padding.Zero

        ResourceManager.getInstance().loadHighQualityAsset("back-arrow", "back-arrow.png")


        // Background
        box {
            width = fill()
            height = fill()
            color = themed { palette.accent.scale(0.08f) }
        }

        val tapAreaSize = CIRCLE_DIAMETER * APPROACH_SCALE_START

        textButton {
            anchor = Anchor.TopLeft
            origin = Anchor.TopLeft
            translationX = 60f.px
            translationY = 12f.px
            text = "Back"
            leadingIcon = TextureIcon(ResourceManager.getInstance().getTexture("back-arrow"))
            onActionUp = {
                playShortClickConfirmSound()
                back()
            }
            onActionCancel = { playShortClickSound() }
        }

        circleContainer = object : Container() {
            // Tapped as the finger touches it, not as it's released.
            override fun onInputEvent(event: InputEvent): Boolean {
                if (event is PointerEvent && event.action == PointerEvent.Action.Down) {
                    val local = toLocalSpaceFromScene(event.x, event.y)
                    val cx = tapAreaSize / 2f
                    val cy = tapAreaSize / 2f
                    val dx = local.x - cx
                    val dy = local.y - cy

                    if (dx * dx + dy * dy <= cx * cx) {
                        onPlayfieldTap()
                    }
                    return true
                }

                return super.onInputEvent(event)
            }
        }.apply {
            width = CIRCLE_DIAMETER.px
            height = CIRCLE_DIAMETER.px
            anchor = Anchor.Center
            origin = Anchor.Center

            circle {
                width = fill()
                height = fill()
                anchor = Anchor.Center
                origin = Anchor.Center
                color = themed { palette.accent.scale(0.35f) }
                hitCircleFill = this
            }

            arc {
                width = fill()
                height = fill()
                anchor = Anchor.Center
                origin = Anchor.Center
                thickness = 8f
                color = themed { palette.accent }
            }

            arc {
                width = fill()
                height = fill()
                anchor = Anchor.Center
                origin = Anchor.Center
                thickness = 6f
                scaleOrigin = Anchor.Center
                scale = APPROACH_SCALE_START
                color = themed { palette.accent.scale(0.85f) }
                approachCircle = this
            }

            arc {
                width = fill()
                height = fill()
                anchor = Anchor.Center
                origin = Anchor.Center
                thickness = 6f
                scaleOrigin = Anchor.Center
                alpha = 0f
                color = themed { palette.accent }
                rippleCircle = this
            }
        }

        +(circleContainer)

        text {
            font = ResourceManager.getInstance().getFont("smallFont")
            alignment = Anchor.Center
            anchor = Anchor.Center
            origin = Anchor.BottomCenter
            translationY = (-(CIRCLE_DIAMETER / 2 + 20f)).px
            scaleOrigin = Anchor.Center
            alpha = 0f
            judgementText = this
        }

        text {
            font = ResourceManager.getInstance().getFont("smallFont")
            alignment = Anchor.Center
            anchor = Anchor.Center
            origin = Anchor.TopCenter
            translationY = (CIRCLE_DIAMETER / 2 + 24f).px
            tapFeedbackText = this
        }

        text {
            font = ResourceManager.getInstance().getFont("smallFont")
            alignment = Anchor.Center
            anchor = Anchor.Center
            origin = Anchor.TopCenter
            translationY = (CIRCLE_DIAMETER / 2 + 56f).px
            scaleOrigin = Anchor.Center
            streakText = this
        }

        text {
            text = StringTable.get(string.opt_offset_calibration_tap_hint)
            font = ResourceManager.getInstance().getFont("smallFont")
            alignment = Anchor.BottomCenter
            anchor = Anchor.BottomCenter
            origin = Anchor.BottomCenter
            translationY = (-28f).px
            color = themed { palette.accent.scale(0.45f) }
        }

        linearContainer {
            width = 300f.px
            height = wrap()
            anchor = Anchor.CenterRight
            origin = Anchor.CenterRight
            translationX = (-20f).px
            orientation = Orientation.Vertical
            spacing = 20f.px
            padding = Padding(24f.px)

            background = Background.Color(themed { palette.accent.scale(0.15f).alpha(1f) })
            radius = CornerRadius((16f).px)

            text {
                text = StringTable.get(string.opt_offset_calibration_calibration)
                font = ResourceManager.getInstance().getFont("smallFont")
                alignment = Anchor.TopCenter
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                color = themed { palette.accent }
            }

            box {
                width = fill()
                height = 1f.px
                color = themed { palette.accent.scale(0.2f) }
            }

            text {
                text = "BPM"
                font = ResourceManager.getInstance().getFont("smallFont")
                alignment = Anchor.TopCenter
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                color = themed { palette.accent.scale(0.6f) }
            }

            linearContainer {
                orientation = Orientation.Horizontal
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                spacing = 12f.px
                textButton {
                    leadingIcon = GlyphIcon(FAIcon.CaretDown, BuiltIn.Fonts.FontAwesomeIconSolid)
                    onActionUp = { changeBpm(-STEP_BPM) }
                    onActionLongPress = { changeBpm(-STEP_BPM_LONG) }
                }

                textButton {
                    text = currentBpm.toString()
                    alignment = Anchor.Center
                    minWidth = 110f.px
                    background = Background.Color(themed { palette.accent.scale(0.12f).alpha(1f) })
                    radius = CornerRadius((8f).px)
                    color = themed { palette.accent }
                    onActionUp = { showBpmInputDialog() }
                    bpmValueText = this
                }

                textButton {
                    leadingIcon = GlyphIcon(FAIcon.CaretUp, BuiltIn.Fonts.FontAwesomeIconSolid)
                    onActionUp = { changeBpm(STEP_BPM) }
                    onActionLongPress = { changeBpm(STEP_BPM_LONG) }
                }
            }

            box {
                width = fill()
                height = 1f.px
                color = themed { palette.accent.scale(0.2f) }
            }

            text {
                text = StringTable.get(string.opt_offset_calibration_offset)
                font = ResourceManager.getInstance().getFont("smallFont")
                alignment = Anchor.TopCenter
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                color = themed { palette.accent.scale(0.6f) }
            }

            linearContainer {
                orientation = Orientation.Horizontal
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                spacing = 12f.px
                textButton {
                    leadingIcon = GlyphIcon(FAIcon.CaretDown, BuiltIn.Fonts.FontAwesomeIconSolid)
                    onActionUp = { changeOffset(-STEP_MS) }
                    onActionLongPress = { changeOffset(-STEP_MS_LONG) }
                }

                textButton {
                    text = formatOffset(pendingOffset)
                    alignment = Anchor.Center
                    minWidth = 110f.px
                    background = Background.Color(themed { palette.accent.scale(0.12f).alpha(1f) })
                    radius = CornerRadius((8f).px)
                    color = themed { palette.accent }
                    onActionUp = { showOffsetInputDialog() }
                    offsetValueText = this
                }

                textButton {
                    leadingIcon = GlyphIcon(FAIcon.CaretUp, BuiltIn.Fonts.FontAwesomeIconSolid)
                    onActionUp = { changeOffset(STEP_MS) }
                    onActionLongPress = { changeOffset(STEP_MS_LONG) }
                }
            }

            textButton {
                text = StringTable.get(string.opt_offset_calibration_set)
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                onActionUp = {
                    playShortClickConfirmSound()
                    applyOffset()
                    back()
                }
                onActionCancel = { playShortClickSound() }
            }

            textButton {
                text = StringTable.get(string.opt_offset_calibration_reset)
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                color = Color3(0xFFBFBF)
                background = Background.Color(Color3(0x342121).alpha(1f))
                onActionUp = {
                    playShortClickSound()
                    pendingOffset = 0
                    successfulTapStreak = 0
                    tapOffsets.clear()
                    updateOffsetDisplay()
                    updateTapFeedback()
                    updateStreakDisplay()
                }
                onActionCancel = { playShortClickSound() }
            }

        }

        linearContainer {
            width = 400f.px
            height = wrap()
            anchor = Anchor.BottomLeft
            origin = Anchor.BottomLeft
            translationX = 20f.px
            translationY = (-20f).px
            orientation = Orientation.Vertical
            spacing = 8f.px
            padding = Padding(14f.px)

            background = Background.Color(themed { palette.accent.scale(0.15f).alpha(1f) })
            radius = CornerRadius((16f).px)

            // Header
            text {
                text = StringTable.get(string.opt_offset_calibration_settings)
                font = ResourceManager.getInstance().getFont("smallFont")
                alignment = Anchor.TopCenter
                anchor = Anchor.TopCenter
                origin = Anchor.TopCenter
                color = themed { palette.accent }
            }

            // Divider
            box {
                width = fill()
                height = 1f.px
                color = themed { palette.accent.scale(0.2f) }
            }

            // Setting row: label (left) + ON/OFF toggle (right)
            linearContainer {
                orientation = Orientation.Horizontal
                anchor = Anchor.TopLeft
                origin = Anchor.TopLeft
                spacing = 8f.px
                width = fill()

                text {
                    text = StringTable.get(string.opt_highPrecisionInput_title)
                    font = ResourceManager.getInstance().getFont("smallFont")
                    alignment = Anchor.CenterLeft
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                    color = themed { palette.accent.scale(0.9f) }
                }

                highPrecisionToggle = Checkbox(Config.isHighPrecisionInput()).apply {
                    onValueChange = { Config.setBoolean("highPrecisionInput", it) }
                }
                +highPrecisionToggle
            }

            // Description below the row
            text {
                text = StringTable.get(string.opt_highPrecisionInput_summary)
                font = ResourceManager.getInstance().getFont("smallFont")
                width = fill()
                clipping = ClipMode.Bounds
                alignment = Anchor.TopLeft
                anchor = Anchor.TopLeft
                origin = Anchor.TopLeft
                color = themed { palette.accent.scale(0.5f) }
            }
        }
    }

    /**
     * Shows the calibration over the current scene.
     */
    fun show() {
        pendingOffset = Config.getOffset().toInt()
        beatTimer = 0f
        metronomeTime = 0.0
        successfulTapStreak = 0
        tapOffsets.clear()
        updateOffsetDisplay()
        updateTapFeedback()
        highPrecisionToggle.value = Config.isHighPrecisionInput()

        val songService = GlobalManager.getInstance().songService
        wasMusicPlaying = songService.status == Status.PLAYING

        if (wasMusicPlaying) {
            songService.pause()
        }

        if (Verktex.scene !== this) {
            Verktex.pushScene(this)
        }
    }

    fun back() {
        if (Verktex.scene !== this) {
            return
        }

        if (wasMusicPlaying) {
            GlobalManager.getInstance().songService.play()
        }

        mainThread {
            settingsFragment?.show()
            settingsFragment = null
        }

        Verktex.popScene()
    }

    override fun onUpdate(clock: FrameClock) {

        val deltaTimeSec = clock.elapsedFrameTime
        super.onUpdate(clock)

        metronomeTime += deltaTimeSec.toDouble()
        beatTimer += deltaTimeSec

        val progress = (beatTimer / beatInterval).coerceIn(0f, 1f)
        approachCircle.scale = Interpolation.linear(APPROACH_SCALE_START, 1f, progress)

        while (beatTimer >= beatInterval) {
            beatTimer -= beatInterval
            onBeat()
        }
    }

    // -------------------------------------------------------------------------
    // Beat / animation
    // -------------------------------------------------------------------------

    private fun onBeat() {
        ResourceManager.getInstance().getSound("drum-hitclap")?.play()

        hitCircleFill.apply {
            alpha = 0.7f
            fadeTo(0.35f, beatInterval * 0.5f, Easing.OutQuad)
        }
    }

    // -------------------------------------------------------------------------
    // Tap calibration
    // -------------------------------------------------------------------------

    private fun onPlayfieldTap() {
        val beatMs = beatInterval * 1000
        val currentMs = metronomeTime * 1000
        val phase = currentMs % beatMs
        val error = if (phase <= beatMs / 2) phase else phase - beatMs
        val absErr = abs(error).roundToInt()

        tapOffsets.add(error)

        if (tapOffsets.size > MAX_TAP_SAMPLES) {
            tapOffsets.removeAt(0)
        }

        pendingOffset = computePendingOffset()

        val judgement = when {
            absErr < judgementHitWindow.greatWindow -> Judgement.PERFECT
            absErr < judgementHitWindow.okWindow -> Judgement.GOOD
            absErr < judgementHitWindow.mehWindow -> Judgement.MEH
            else -> Judgement.MISS
        }

        when (judgement) {
            Judgement.PERFECT, Judgement.GOOD -> {
                successfulTapStreak++
                playShortClickConfirmSound()
            }

            else -> {
                successfulTapStreak = 0
                playShortClickSound()
            }
        }

        updateOffsetDisplay()
        updateTapFeedback(error)
        updateStreakDisplay(judgement)

        showJudgement(judgement)
        triggerRipple(judgement)
        punchCircle()
    }

    private enum class Judgement(@field:IdRes val label: Int, val color: Color3) {
        PERFECT(string.opt_offset_calibration_judgement_perfect, Color3(0x6ECFFF)),
        GOOD(string.opt_offset_calibration_judgement_good, Color3(0x64DC28)),
        MEH(string.opt_offset_calibration_judgement_meh, Color3(0xc8b46e)),
        MISS(string.opt_offset_calibration_judgement_miss, Color3(0xFF4444))
    }

    /** Pop-in judgement badge above the hit circle: scale 0.7 → 1.1 → fade out. */
    private fun showJudgement(judgement: Judgement) {
        judgementText.apply {
            text = StringTable.get(judgement.label)
            color = judgement.color
            scale = 0.7f
            alpha = 1f

            scaleTo(1.1f, 0.1f, Easing.OutQuad).after {
                scaleTo(1f, 0.05f)
                fadeOut(0.45f, Easing.InQuad)
            }
        }
    }

    /** Expanding outline ring that bursts outward and fades – colored by judgement. */
    private fun triggerRipple(judgement: Judgement) {
        rippleCircle.apply {
            color = judgement.color
            scale = 1f
            alpha = 0.75f

            scaleTo(1.5f, 0.2f)
            fadeOut(0.2f)
        }
    }

    /** Brief scale-up of the whole circle group – the classic osu! hit punch. */
    private fun punchCircle() {
        circleContainer.apply {
            scale = 1f
            scaleTo(1.12f, 0.08f, Easing.OutQuad).after {
                scaleTo(1f, 0.12f, Easing.InQuad)
            }
        }
    }


    private fun updateStreakDisplay(judgement: Judgement? = null) {
        streakText.apply {
            when {
                successfulTapStreak >= 10 -> {
                    text = StringTable.format(string.opt_offset_calibration_streak, successfulTapStreak)
                    color = Color3(0xFFAA00)

                    // tiny pulse on milestone
                    if (judgement != null && successfulTapStreak % 10 == 0) {
                        scaleTo(1.3f, 0.1f, Easing.OutQuad).after {
                            scaleTo(1f, 0.1f, Easing.InQuad)
                        }
                    }
                }

                successfulTapStreak >= 3 -> {
                    text = StringTable.format(string.opt_offset_calibration_streak_combo, successfulTapStreak)
                    color = Color3(0x88FF88)
                }

                else -> text = ""
            }
        }
    }

    private fun updateTapFeedback(lastError: Double? = null) {
        if (lastError != null) {
            val absErr = abs(lastError).roundToInt()

            val label = StringTable.get(when {
                absErr < judgementHitWindow.greatWindow -> string.opt_offset_calibration_feedback_perfect
                lastError > 0 -> string.opt_offset_calibration_feedback_late
                else -> string.opt_offset_calibration_feedback_early
            })

            val detail =
                if (absErr < 16) label
                else "$label (${if (lastError > 0) "+" else ""}${lastError.roundToInt()} ms)"

            tapFeedbackText.text = "$detail  •  ${tapOffsets.size} ${StringTable.get(string.opt_offset_calibration_feedback_tap_count)}"
            tapFeedbackText.color = when {
                absErr < judgementHitWindow.greatWindow -> Color3(0x88FF88)
                absErr < judgementHitWindow.okWindow -> Color3(0xFFFF88)
                else -> Color3(0xFF8888)
            }
        } else {
            tapFeedbackText.text = if (tapOffsets.isNotEmpty()) "${tapOffsets.size} ${StringTable.get(string.opt_offset_calibration_feedback_tap_count)}" else ""
            tapFeedbackText.color = Color3(0xAAAAAA)
        }
    }

    // -------------------------------------------------------------------------
    // Offset / BPM helpers
    // -------------------------------------------------------------------------

    private fun changeOffset(delta: Int) {
        tapOffsets.clear()
        pendingOffset = (pendingOffset + delta).coerceIn(OFFSET_MIN, OFFSET_MAX)
        updateOffsetDisplay()
        updateTapFeedback()
        playShortClickSound()
    }

    private fun changeBpm(delta: Int) {
        currentBpm = (currentBpm + delta).coerceIn(30, 300)
        beatTimer = 0f
        metronomeTime = 0.0
        updateBpmDisplay()
        playShortClickSound()
    }

    private fun showOffsetInputDialog() {
        mainThread {
            PromptDialog().apply {
                setTitle(StringTable.get(com.osudroid.resources.R.string.opt_offset_title))
                setMessage(StringTable.get(com.osudroid.resources.R.string.opt_offset_summary))
                setInput(pendingOffset.toString())
                setInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED)

                addButton("OK") { dialog ->
                    dialog as PromptDialog

                    val newValue = dialog.input?.toIntOrNull() ?: pendingOffset
                    pendingOffset = newValue.coerceIn(OFFSET_MIN, OFFSET_MAX)

                    updateThread {
                        tapOffsets.clear()
                        updateOffsetDisplay()
                        updateTapFeedback()
                    }

                    dismiss()
                }

                addButton("Cancel") { dialog ->
                    dialog.dismiss()
                }

                show()
            }
        }
    }

    private fun showBpmInputDialog() {
        mainThread {
            PromptDialog().apply {
                setTitle("BPM")
                setInput(currentBpm.toString())
                setInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED)

                addButton("OK") { dialog ->
                    dialog as PromptDialog

                    val newValue = dialog.input?.toIntOrNull() ?: currentBpm

                    updateThread {
                        changeBpm(newValue - currentBpm)
                    }

                    dismiss()
                }

                addButton("Cancel") { dialog ->
                    dialog.dismiss()
                }

                show()
            }
        }
    }

    private fun updateOffsetDisplay() {
        offsetValueText.text = formatOffset(pendingOffset)
    }

    private fun updateBpmDisplay() {
        bpmValueText.text = currentBpm.toString()
    }

    private fun formatOffset(ms: Int) = when {
        ms > 0 -> "+${ms} ms"
        ms < 0 -> "$ms ms"
        else -> "0 ms"
    }

    private fun playShortClickSound() {
        ResourceManager.getInstance().getSound("click-short")?.play()
    }

    private fun playShortClickConfirmSound() {
        ResourceManager.getInstance().getSound("click-short-confirm")?.play()
    }

    private fun applyOffset() {
        Config.setOffset(pendingOffset.toFloat())
        Config.setInt("offset", pendingOffset)
    }

    private fun computePendingOffset(): Int {
        if (tapOffsets.isEmpty()) {
            return 0
        }

        val unstableRate = tapOffsets.standardDeviation()
        var offset = tapOffsets.median()

        if (unstableRate >= 90) {
            // A demonstrative graph of this algorithm is embedded in https://github.com/ppy/osu/discussions/30521.
            // This prevents high unstable rate from suggesting potentially invalid offsets.
            offset *= exp(-0.0116 * (unstableRate - 90))
        }

        return offset.roundToInt().coerceIn(OFFSET_MIN, OFFSET_MAX)
    }
}
