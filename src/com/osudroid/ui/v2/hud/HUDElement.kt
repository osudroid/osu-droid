package com.osudroid.ui.v2.hud

import android.graphics.PointF
import com.osudroid.ui.v2.hud.elements.*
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
import com.osudroid.ui.v2.hud.editor.HUDElementOverlay
import com.osudroid.beatmaps.constants.HitObjectType
import com.osudroid.beatmaps.hitobjects.HitObject
import kotlin.math.abs
import kotlin.reflect.KClass
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.game.GameScene
import ru.nsu.ccfit.zuev.osu.scoring.StatisticV2


/**
 * List all the elements that can be added to the HUD.
 */
@Suppress("EnumEntryName")
enum class HUDElements(val type: KClass<out HUDElement>) {

    accuracy_counter(HUDAccuracyCounter::class),
    combo_counter(HUDComboCounter::class),
    health_bar(HUDHealthBar::class),
    pie_song_progress(HUDPieSongProgress::class),
    pp_counter(HUDPPCounter::class),
    score_counter(HUDScoreCounter::class),
    ur_counter(HUDUnstableRateCounter::class),
    avg_offset_counter(HUDAverageOffsetCounter::class),
    hit_error_meter(HUDBarHitErrorMeter::class),
    color_hit_error_meter(HUDColorHitErrorMeter::class),
    aim_error_meter(HUDAimErrorMeter::class),
    linear_song_progress(HUDLinearSongProgress::class),
    great_counter(HUDGreatCounter::class),
    ok_counter(HUDOkCounter::class),
    meh_counter(HUDMehCounter::class),
    miss_counter(HUDMissCounter::class),
    bpm_counter(HUDBPMCounter::class),
    notes_per_second_counter(HUDNotesPerSecondCounter::class),
    taps_per_second_counter(HUDTapsPerSecondCounter::class),
    back_button(HUDBackButton::class),
    leaderboard(HUDLeaderboard::class);

    companion object {
        operator fun get(type: KClass<out HUDElement>) = entries.first { it.type == type }
        operator fun get(name: String) = entries.find { it.name == name }
    }
}


abstract class HUDElement : Container(), IGameplayEvents {

    /**
     * Returns the name of this element.
     */
    open val name
        get() = HUDElements[this::class].name.replace('_', ' ').capitalize()

    /**
     * Indicates whether the element is selected.
     */
    val isSelected
        get() = (parent as? GameplayHUD)?.selected == this

    /**
     * Whether this [HUDElement] should be shown.
     */
    open val shouldBeShown = !Config.isHideInGameUI()

    /**
     * The overlay for this element to be used in edit mode.
     */
    var editorOverlay: HUDElementOverlay? = null

    /**
     * The restore data of the element.
     */
    var restoreData: HUDElementSkinData? = null


    protected var isInEditMode = false
        private set


    private var connectionLine: Line? = null

    // The opacity of the background shown in edit mode, which upstream faded as a box of its own.
    private val editBackgroundAlpha = animatableFloat({ editBackgroundOpacity }) {
        editBackgroundOpacity = it
        background = Background.Color(EDIT_BACKGROUND_COLOR.alpha(it))
    }

    private var editBackgroundOpacity = 0f


    //region Skinning

    /**
     * Sets the skin data of the element.
     */
    open fun setSkinData(data: HUDElementSkinData?) {
        if (data == null) {
            return
        }

        anchor = data.anchor
        origin = data.origin
        // The old engine scaled and rotated components around their origin.
        scaleOrigin = data.origin
        rotationOrigin = data.origin
        scale = data.scale
        setPosition(data.position.x, data.position.y)

        // When the element is restored it's usually selected so we need to update the connection line.
        if (isSelected) {
            editorOverlay?.updateOutline()
            updateConnectionLine()
        }
    }

    /**
     * Creates a [HUDElementSkinData] object with the current element's skin data.
     */
    open fun getSkinData() = HUDElementSkinData(
        type = this::class,
        anchor = anchor,
        origin = origin,
        scale = (scaleX + scaleY) / 2f,
        position = position
    )

    /**
     * Restores the element to its original state before any changes were made.
     */
    fun restore() {
        setSkinData(restoreData)
    }

    //endregion

    //region Element events

    /**
     * Sets the edit mode of the element.
     */
    open fun setEditMode(value: Boolean) {
        isInEditMode = value

        if (value) {
            editBackgroundAlpha.value = 0.15f
            editorOverlay = HUDElementOverlay(this)

            parent!!.plusAssign(editorOverlay!!)
        } else {
            connectionLine?.removeSelf()
            editorOverlay?.removeSelf()

            connectionLine = null
            background = Background.None
            editorOverlay = null
        }
    }

    /**
     * Called when the selection state of the element changes.
     */
    open fun onSelectionStateChange(isSelected: Boolean) {

        animate(editBackgroundAlpha, if (isSelected) 0.5f else 0.15f, 0.1f)

        editorOverlay?.clearTransforms()
        editorOverlay?.fadeTo(if (isSelected) 1f else 0f, 0.1f)

        if (isSelected) {
            updateConnectionLine()
        } else {
            wasSelected = false
        }

        connectionLine?.clearTransforms()
        connectionLine?.fadeTo(if (isSelected) 1f else 0f, 0.1f)
    }

    //endregion

    //region Gameplay events

    override fun onGameplayUpdate(gameScene: GameScene, secondsElapsed: Float) {}

    override fun onGameplayTouchDown(time: Float) {}

    override fun onHitObjectLifetimeStart(obj: HitObject) {}

    override fun onNoteHit(statistics: StatisticV2) {}

    override fun onBreakStateChange(isBreak: Boolean) {}

    override fun onAccuracyRegister(type: HitObjectType, accuracy: Float) {}

    override fun onAimJudgement(objectPosition: PointF, cursorPosition: PointF, objectRadius: Float) {}

    override fun onSeek() {}

    //endregion

    //region Entity events

    // The finger moving the element, and where it was in the HUD.
    private var dragPointerId = -1
    private var lastDragPosition = Vec2.Zero

    private var wasSelected = false
    private var wasMoved = false


    override fun onInputEvent(event: InputEvent): Boolean {
        return super.onInputEvent(event) || isInEditMode && event is PointerEvent && onEditModeInput(event)
    }

    /**
     * Selects the element with a press and moves it as it's dragged while it's selected.
     */
    private fun onEditModeInput(event: PointerEvent): Boolean {
        val hud = parent as GameplayHUD

        if (event.action == PointerEvent.Action.Down) {
            dragPointerId = event.pointerId
            lastDragPosition = hud.toLocalSpaceFromScene(event.x, event.y)

            wasMoved = false
            wasSelected = hud.selected == this

            hud.selected = this
            return true
        }

        if (event.pointerId != dragPointerId) {
            return false
        }

        if (event.action == PointerEvent.Action.Move) {
            // Preventing from moving the element if it's not selected.
            if (!isSelected) {
                return false
            }

            val dragPosition = hud.toLocalSpaceFromScene(event.x, event.y)
            val delta = dragPosition - lastDragPosition

            move(delta.x, delta.y)
            wasMoved = true
            lastDragPosition = dragPosition
            return true
        }

        dragPointerId = -1

        // Tapped again, the element under it is selected.
        if (wasSelected && isSelected && !wasMoved) {
            hud.forEachElement { element ->

                if (element != this && element.containsScenePoint(event.x, event.y)) {
                    hud.selected = element
                    return@forEachElement
                }
            }
        }
        return true
    }

    override fun onUpdate(clock: FrameClock) {
        super.onUpdate(clock)

        // Upstream updated the line as the scale was set, Verktex's scale can't be overridden.
        if (isSelected && connectionLine != null) {
            updateConnectionLine()
        }
    }

    //endregion

    //region Edit mode

    /**
     * The size of the element with its scale applied.
     */
    val scaledSize: Vec2
        get() = Vec2(bounds.width * scaleX, bounds.height * scaleY)

    /**
     * Where the element's anchor is in the HUD, which its position starts from.
     */
    val anchorPosition: Vec2
        get() = (parent?.let { Vec2(it.bounds.width, it.bounds.height) } ?: Vec2.Zero) * anchor

    private fun applyClosestAnchorOrigin() {

        val drawSize = scaledSize
        val drawPosition = anchorPosition + position - drawSize * origin
        val parentDrawSize = parent!!.let { Vec2(it.bounds.width, it.bounds.height) }

        val relativeTopLeft = drawPosition / parentDrawSize
        val relativeTopRight = (drawPosition + Vec2(drawSize.x, 0f)) / parentDrawSize
        val relativeBottomRight = (drawPosition + drawSize) / parentDrawSize
        val relativeBottomLeft = (drawPosition + Vec2(0f, drawSize.y)) / parentDrawSize

        val closest = Anchor.all.minBy {
            minOf(
                abs(relativeTopLeft.distance(it)),
                abs(relativeTopRight.distance(it)),
                abs(relativeBottomRight.distance(it)),
                abs(relativeBottomLeft.distance(it))
            )
        }

        if (anchor != closest) {
            val previousAnchorOffset = anchorPosition
            anchor = closest
            position -= anchorPosition - previousAnchorOffset
        }

        if (origin != closest) {
            val previousOriginOffset = -(scaledSize * origin)
            val originOffset = -(scaledSize * closest)
            origin = closest
            scaleOrigin = closest
            rotationOrigin = closest
            position -= originOffset - previousOriginOffset
        }
    }

    private fun updateConnectionLine() {

        if (connectionLine == null) {
            connectionLine = Line().apply {
                color = Color3(0xF27272)
                lineWidth = 10f.px
                alpha = 0f
            }
            parent!!.plusAssign(connectionLine!!)
        }

        connectionLine!!.fromPoint = anchorPosition
        connectionLine!!.toPoint = (editorOverlay?.outlinePosition ?: Vec2.Zero) + scaledSize * origin
    }

    override fun onDetached() {
        super.onDetached()
        editorOverlay?.removeSelf()
        connectionLine?.removeSelf()
    }

    /**
     * Moves the element by the specified delta.
     */
    fun move(deltaX: Float, deltaY: Float) {
        setPosition(position.x + deltaX, position.y + deltaY)
        applyClosestAnchorOrigin()
        updateConnectionLine()
    }

    /**
     * Removes the element from the HUD.
     */
    fun remove() {
        setEditMode(false)
        removeSelf()
    }

    //endregion

    private companion object {
        val EDIT_BACKGROUND_COLOR = Color3(0xF27272)
    }
}
