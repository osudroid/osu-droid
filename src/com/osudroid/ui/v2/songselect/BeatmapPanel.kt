package com.osudroid.ui.v2.songselect

import com.osudroid.data.BeatmapInfo
import com.osudroid.ui.v2.StarRatingBadge
import com.osudroid.ui.v2.modmenu.ModMenu
import com.osudroid.ui.v2.songselect.legacy.LegacySkin
import com.reco1l.andengine.*
import com.reco1l.andengine.component.*
import com.reco1l.andengine.container.*
import com.reco1l.andengine.shape.*
import com.reco1l.andengine.sprite.*
import com.reco1l.andengine.text.*
import com.reco1l.andengine.theme.*
import com.reco1l.andengine.ui.*
import com.reco1l.framework.Interpolation
import com.reco1l.framework.math.Vec4
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager

/**
 * A single difficulty entry shown below an expanded [BeatmapSetPanel].
 *
 * Panels are pooled by the [BeatmapCarrousel] and rebound with [bind] whenever a set expands.
 */
@Suppress("LeakingThis")
open class BeatmapPanel : UIClickableContainer() {

    /**
     * The set panel this panel is currently listed under.
     */
    lateinit var beatmapSetPanel: BeatmapSetPanel
        private set

    /**
     * The beatmap this panel currently shows.
     */
    lateinit var beatmapInfo: BeatmapInfo
        private set

    private var isExpanded = false

    /**
     * Whether the panel is inside the carousel's visible area, off-screen panels are not updated.
     */
    var isOnScreen = true

    /**
     * The width before the carousel arc inset is applied, animated between collapsed and expanded.
     */
    private var baseWidth = -1f

    private var arcInset = 0f

    private val selectionIndicator: UIContainer
    private lateinit var versionText: UIText
    private lateinit var creatorText: UIText
    private lateinit var starRatingBadge: StarRatingBadge
    private lateinit var difficultyStars: DifficultyStars

    /**
     * Moved aside by the selection strip, like the cover of a [BeatmapSetPanel].
     */
    private val backgroundBox = UIBox().apply {
        cornerRadius = Radius.XL
        height = FillParent
    }

    private val borderBox = UIBox().apply {
        cornerRadius = Radius.XL
        paintStyle = PaintStyle.Outline
        lineWidth = BeatmapSetPanel.BORDER_WIDTH
    }

    /**
     * The item background of the skin, shown instead of the [backgroundBox] with the legacy look.
     */
    private val legacyBackground = UIShapedSprite().apply {
        height = FillParent
        // Crop draws the texture quad larger than the bounds, so clip the overflow.
        clipToBounds = true
        isVisible = false
        shape = UIBox().apply {
            cornerRadius = Radius.XL
            color = Colors.Black
        }
    }

    private var isLegacy = false

    /**
     * The [LegacySkin.version] and the selection the panel is drawn for.
     */
    private var legacyVersion = -1
    private var legacySelection = false

    /**
     * Animated from 0 to 1 while the difficulty gets selected, drives the selection strip and the background.
     */
    private var selectionProgress = 0f

    /**
     * Selection progress of the current background color, negative to force an update.
     */
    private var backgroundSelection = -1f


    override var applyTheme: ThemeApplier = {
        backgroundSelection = -1f
        borderBox.color = if (isExpanded) LegacySkin.selectedDifficultyColor else LegacySkin.difficultyColor.copy(alpha = 0.3f)
    }


    init {
        width = FillParent
        anchor = Anchor.TopRight
        origin = Anchor.TopRight
        cullingMode = CullingMode.CameraBounds
        foreground = borderBox

        onActionUp = {
            if (SongSelect.selectedBeatmap == beatmapInfo && beatmapSetPanel.selectedPanel == this) {
                ResourceManager.getInstance().getSound("menuhit")?.play()

                GlobalManager.getInstance().gameScene.setOldScene(SongSelect)
                GlobalManager.getInstance().gameScene.startGame(beatmapInfo, null, ModMenu.enabledMods)
            } else {
                ResourceManager.getInstance().getSound("menuclick")?.play()
            }

            beatmapSetPanel.selectedPanel = this
        }

        onActionLongPress = {
            beatmapSetPanel.boundData?.let { BeatmapOptionsDialog(it).show() }
        }

        // Accent fill, uncovered as a strip on the left edge when selected.
        selectionIndicator = container {
            width = FillParent
            height = FillParent
            alpha = 0f
            background = UIBox().apply {
                cornerRadius = Radius.XL
                applyTheme = { color = LegacySkin.selectedDifficultyColor }
            }

            container {
                width = SELECTION_INDICATOR_WIDTH
                height = FillParent

                +FontAwesomeIcon(Icon.CaretRight).apply {
                    anchor = Anchor.Center
                    origin = Anchor.Center
                    iconSize = 10f
                    applyTheme = { color = LegacySkin.contrastOf(LegacySkin.selectedDifficultyColor) }
                }
            }
        }

        +backgroundBox
        +legacyBackground

        linearContainer {
            orientation = Orientation.Vertical
            padding = Vec4(SELECTION_INDICATOR_WIDTH + 4f.srem, 2f.srem, 4f.srem, 2f.srem)
            spacing = 0.5f.srem

            linearContainer {
                orientation = Orientation.Horizontal
                spacing = 1.25f.srem

                versionText = text {
                    font = ResourceManager.getInstance().getFont("torusBold")
                    applyTheme = { color = textColor(it) }
                }

                text {
                    text = "mapped by"
                    font = ResourceManager.getInstance().getFont("torusBold")
                    applyTheme = { color = textColor(it) * 0.6f }
                }

                creatorText = text {
                    font = ResourceManager.getInstance().getFont("torusBold")
                    applyTheme = { color = textColor(it) * 0.8f }
                }
            }

            linearContainer {
                orientation = Orientation.Horizontal
                spacing = 2f.srem

                starRatingBadge = StarRatingBadge().apply {
                    sizeVariant = SizeVariant.Small
                }
                +starRatingBadge

                // Skinnable star row like the legacy song menu.
                difficultyStars = DifficultyStars().apply {
                    anchor = Anchor.CenterLeft
                    origin = Anchor.CenterLeft
                }
                +difficultyStars
            }
        }
    }

    /**
     * Shows [beatmapInfo] under [beatmapSetPanel] and resets the state left over from the previous use.
     */
    fun bind(beatmapSetPanel: BeatmapSetPanel, beatmapInfo: BeatmapInfo) {
        this.beatmapSetPanel = beatmapSetPanel
        this.beatmapInfo = beatmapInfo

        versionText.text = beatmapInfo.version
        creatorText.text = beatmapInfo.creator.takeUnless { it.isEmpty() } ?: "Unknown"
        updateStarRating()
        starRatingBadge.applyColorsInstantly()

        isExpanded = false
        isOnScreen = true
        baseWidth = -1f
        arcInset = 0f
        selectionProgress = 0f
        selectionIndicator.alpha = 0f
        selectionIndicator.isVisible = false
        borderBox.color = LegacySkin.difficultyColor.copy(alpha = 0.3f)
        borderBox.lineWidth = BeatmapSetPanel.BORDER_WIDTH
    }

    private fun textColor(theme: Theme) = when {
        !isLegacy -> theme.accentColor
        isExpanded -> LegacySkin.selectedTextColor
        else -> LegacySkin.textColor
    }

    /**
     * Draws the panel with the look of the theme or the legacy look of the skin, whose colors depend on the
     * selection.
     */
    private fun updateLegacyLook() {
        if (legacyVersion == LegacySkin.version && legacySelection == isExpanded) {
            return
        }

        val isSkinChanged = legacyVersion != LegacySkin.version
        legacyVersion = LegacySkin.version
        legacySelection = isExpanded
        isLegacy = LegacySkin.isEnabled

        legacyBackground.isVisible = isLegacy
        legacyBackground.textureRegion = LegacySkin.itemBackground
        legacyBackground.color = if (isExpanded) LegacySkin.selectedDifficultyColor else LegacySkin.difficultyColor
        backgroundBox.isVisible = !isLegacy
        backgroundSelection = -1f

        if (isSkinChanged) {
            LegacySkin.reapplyColors(this)
        } else {
            forEach { LegacySkin.reapplyColors(it) }
        }
    }

    /**
     * Shows the star rating of the current difficulty algorithm.
     */
    fun updateStarRating() {
        starRatingBadge.rating = beatmapInfo.getStarRating().toDouble()
        difficultyStars.rating = beatmapInfo.getStarRating()
    }

    override fun onManagedUpdate(deltaTimeSec: Float) {

        if (!isOnScreen) {
            return
        }

        updateLegacyLook()

        val accentColor = if (isExpanded) LegacySkin.selectedDifficultyColor else LegacySkin.difficultyColor
        val targetBorderColor = if (isExpanded) accentColor else accentColor.copy(alpha = 0.3f)
        val targetBorderWidth = if (isExpanded) BeatmapSetPanel.SELECTED_BORDER_WIDTH else BeatmapSetPanel.BORDER_WIDTH
        val targetWidth = if (isExpanded) parent.innerWidth else parent.innerWidth - 2f.rem

        selectionProgress = Interpolation.floatLerpWithSnap(deltaTimeSec, 0.1f, selectionProgress, if (isExpanded) 1f else 0f, 0.05f)
        selectionIndicator.alpha = selectionProgress
        // Transparent entities are still drawn.
        selectionIndicator.isVisible = selectionProgress > 0f

        // Brighter when selected, and opaque so the accent fill doesn't shine through.
        if (backgroundSelection != selectionProgress) {
            backgroundSelection = selectionProgress
            val brightness = BACKGROUND_BRIGHTNESS + (SELECTED_BACKGROUND_BRIGHTNESS - BACKGROUND_BRIGHTNESS) * selectionProgress
            val alpha = BACKGROUND_ALPHA + (1f - BACKGROUND_ALPHA) * selectionProgress
            backgroundBox.color = (accentColor * brightness).copy(alpha = alpha)
        }

        borderBox.color = Interpolation.colorLerpWithSnap(deltaTimeSec, 0.1f, borderBox.color, targetBorderColor)
        borderBox.lineWidth = Interpolation.floatLerpWithSnap(deltaTimeSec, 0.1f, borderBox.lineWidth, targetBorderWidth, 0.5f)
        if (baseWidth < 0f) {
            baseWidth = targetWidth
        }
        baseWidth = Interpolation.floatLerpWithSnap(deltaTimeSec, 0.1f, baseWidth, targetWidth, 0.5f)
        width = baseWidth - arcInset
        updateBackgroundBounds()

        super.onManagedUpdate(deltaTimeSec)
    }

    override fun onSizeChanged() {
        super.onSizeChanged()
        updateBackgroundBounds()
    }

    private fun updateBackgroundBounds() {
        backgroundBox.x = SELECTION_INDICATOR_WIDTH * selectionProgress
        backgroundBox.width = width - backgroundBox.x
        legacyBackground.x = backgroundBox.x
        legacyBackground.width = backgroundBox.width
    }

    /**
     * Sets the inset of the carousel arc, see [BeatmapCarrousel]. Applied to the right-anchored width.
     */
    fun setArcInset(inset: Float) {
        if (arcInset != inset) {
            arcInset = inset

            if (baseWidth >= 0f) {
                width = baseWidth - inset
            }
        }
    }


    fun expand() {
        isExpanded = true
    }

    fun collapse() {
        isExpanded = false
    }


    companion object {
        private const val BACKGROUND_BRIGHTNESS = 0.1f
        private const val SELECTED_BACKGROUND_BRIGHTNESS = 0.2f
        private const val BACKGROUND_ALPHA = 0.6f

        private val SELECTION_INDICATOR_WIDTH
            get() = .75f.rem
    }

}
