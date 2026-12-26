package com.osudroid.ui.v1

import com.reco1l.verktex.ui.container.LinearContainer.Orientation

import com.osudroid.ui.OsuColors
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
import com.reco1l.framework.Color4
import com.reco1l.framework.math.Vec4
import com.reco1l.framework.math.roundBy
import com.osudroid.GameMode
import com.osudroid.beatmaps.DroidHitWindow
import com.osudroid.beatmaps.HitWindow
import com.osudroid.beatmaps.PreciseDroidHitWindow
import com.osudroid.beatmaps.hitobjects.HitObject
import com.osudroid.beatmaps.sections.BeatmapDifficulty
import com.osudroid.mods.Mod
import com.osudroid.mods.ModPrecise
import com.osudroid.utils.CircleSizeCalculator
import com.osudroid.utils.applyMods
import com.osudroid.utils.calculateRate
import kotlin.math.roundToInt
import ru.nsu.ccfit.zuev.osu.GlobalManager
import ru.nsu.ccfit.zuev.osu.ResourceManager

/**
 * A [Scene] containing a [Modal] that shows the attributes of a beatmap, adjusted for the given mods.
 *
 * @param difficulty The base [BeatmapDifficulty] of the beatmap.
 * @param mods The [Mod]s to adjust the [BeatmapDifficulty] with.
 */
open class BeatmapAttributeDisplay(difficulty: BeatmapDifficulty, mods: Iterable<Mod>) : Scene() {
    override val showsSceneBelow
        get() = true

    private val modal = BeatmapAttributeModal()
    private val modalCard = modal.card[0] as LinearContainer

    init {
        // Drawn under the display's cutouts.
        padding = Padding.Zero


        +(modal)

        val nonRateAdjustedDifficulty = difficulty.clone()
        val rateAdjustedDifficulty = difficulty.clone()

        nonRateAdjustedDifficulty.applyMods(GameMode.Droid, mods, false)
        rateAdjustedDifficulty.applyMods(GameMode.Droid, mods, true)

        // CS

        addAttribute(
            "CS (Circle Size)",
            "Affects the size of hit circles and sliders.",
            difficulty.difficultyCS,
            rateAdjustedDifficulty.difficultyCS,
            arrayOf(
                Metric(
                    "Hit circle radius",
                    (HitObject.OBJECT_RADIUS * CircleSizeCalculator.droidCSToDroidScale(rateAdjustedDifficulty.difficultyCS))
                        .roundBy(1)
                        .toString()
                )
            )
        )

        // AR

        val approachTime = BeatmapDifficulty.difficultyRangeInt(
            rateAdjustedDifficulty.ar.toDouble(),
            HitObject.PREEMPT_MAX,
            HitObject.PREEMPT_MID,
            HitObject.PREEMPT_MIN
        )

        addAttribute(
            "AR (Approach Rate)",
            "Affects how early objects appear on screen relative to their hit time.",
            difficulty.ar,
            rateAdjustedDifficulty.ar,
            arrayOf(Metric("Approach time", "${approachTime}ms"))
        )

        // OD
        // For OD, we want to display rate-affected hit window values in a different way, because they are not
        // accurately represented by the OD value itself.
        val isPrecise = mods.any { it is ModPrecise }
        val rate = mods.calculateRate(Double.POSITIVE_INFINITY)

        val hitWindow =
            if (isPrecise) PreciseDroidHitWindow(nonRateAdjustedDifficulty.od)
            else DroidHitWindow(nonRateAdjustedDifficulty.od)

        addAttribute(
            "OD (Overall Difficulty)",
            "Affects timing requirements for hit circles and spin speed requirements for spinners.",
            difficulty.od,
            rateAdjustedDifficulty.od,
            arrayOf(
                Metric("GREAT hit window", "±${(hitWindow.greatWindow / rate).roundBy(2)}ms", OsuColors.blue),
                Metric("OK hit window", "±${(hitWindow.okWindow / rate).roundBy(2)}ms", OsuColors.green),
                Metric("MEH hit window", "±${(hitWindow.mehWindow / rate).roundBy(2)}ms", OsuColors.yellow),
                Metric("MISS hit window", "±${(HitWindow.MISS_WINDOW / rate).roundBy(2)}ms", OsuColors.red),
                Metric("RPM required to clear spinners", (2 + 12 * nonRateAdjustedDifficulty.od).roundToInt().toString())
            ),
            if (isPrecise) arrayOf("Hit windows are being adjusted by the Precise mod.") else emptyArray()
        )

        // HP

        addAttribute(
            "HP (Health Drain)",
            "Affects the harshness of health drain and the health penalties for missing.",
            difficulty.hp,
            rateAdjustedDifficulty.hp
        )
    }

    /**
     * Shows the attributes over the current scene.
     */
    fun show() {
        Verktex.pushScene(this)
        modal.show()
    }

    private fun addAttribute(name: String, description: String, originalValue: Float, adjustedValue: Float,
                             metrics: Array<Metric> = emptyArray(), additionalInfo: Array<String> = emptyArray()) {
        modalCard += LinearContainer().apply {
            orientation = Orientation.Vertical
            spacing = 10f.px
            +LinearContainer().apply {
                orientation = Orientation.Vertical
                spacing = 5f.px
                +Text().apply {
                    font = ResourceManager.getInstance().getFont("font")
                    text = name
                    color = themed { palette.accent }
                }

                +Text().apply {
                    font = ResourceManager.getInstance().getFont("smallFont")
                    text = description
                    color = themed { palette.accent }
                }
            }

            +LinearContainer().apply {
                orientation = Orientation.Vertical

                metrics.forEach { metric ->
                    +Text().apply {
                        font = ResourceManager.getInstance().getFont("smallFont")
                        text = "${metric.name}: ${metric.value}"
                        color = themed { metric.color?.let { c -> Color3(c.red, c.green, c.blue) } ?: palette.accent.scale(0.8f) }
                    }
                }
            }

            if (originalValue != adjustedValue || additionalInfo.isNotEmpty()) {
                +LinearContainer().apply {
                    orientation = Orientation.Vertical

                    if (originalValue != adjustedValue) {
                        +Text().apply {
                            font = ResourceManager.getInstance().getFont("smallFont")
                            text = "This value is being adjusted by mods (${originalValue.roundBy(2)} ➜ ${adjustedValue.roundBy(2)})."
                            color = themed { palette.accent.scale(0.6f) }
                        }
                    }

                    additionalInfo.forEach { info ->
                        +Text().apply {
                            font = ResourceManager.getInstance().getFont("smallFont")
                            text = info
                            color = themed { palette.accent.scale(0.6f) }
                        }
                    }
                }
            }
        }
    }

    private inner class BeatmapAttributeModal : Modal(
        ScrollableContainer().apply {
            scrollAxes = Axis.Y
            width = fill(0.8f)
            height = fill(0.75f)
            anchor = Anchor.Center
            origin = Anchor.Center
            // A modal only gives a background to its own card.
            background = Background.Color(themed { palette.surface })
            radius = themed { CornerRadius(radius.xl) }
            clipping = ClipMode.Bounds

            +LinearContainer().apply {
                orientation = Orientation.Vertical
                padding = Padding(20f.px)
                spacing = 25f.px
            }
        }
    ) {
        override fun onHidden() {
            super.onHidden()
            if (Verktex.scene === this@BeatmapAttributeDisplay) {
                Verktex.popScene()
            }
        }
    }

    private data class Metric(val name: String, val value: String, val color: Color4? = null)
}