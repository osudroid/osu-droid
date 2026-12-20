package com.osudroid.mods

import com.reco1l.verktex.math.Easing

import com.reco1l.framework.math.roundBy
import com.osudroid.mods.settings.*
import com.osudroid.utils.isInstanceOfAny

/**
 * Represents the Approach Different mod.
 */
class ModApproachDifferent : Mod() {
    override val name = "Approach Different"
    override val acronym = "AD"
    override val description = "Never trust the approach circles..."
    override val type = ModType.Fun

    override fun isCompatibleWith(other: Mod) =
        !other.isInstanceOfAny(ModHidden::class, ModFreezeFrame::class) && super.isCompatibleWith(other)

    override val isRelevant
        get() = scale != 3f || style != AnimationStyle.Linear

    /**
     * The initial size of the approach circle, relative to hit circles.
     */
    var scale by FloatModSetting(
        name = "Initial size",
        key = "scale",
        valueFormatter = { it.roundBy(1).toString() },
        defaultValue = 3f,
        minValue = 1.5f,
        maxValue = 10f,
        step = 0.1f,
        precision = 1
    )

    /**
     * The animation style of the approach circles.
     */
    var style by EnumModSetting(
        name = "Animation style",
        key = "style",
        valueFormatter = { it.name },
        defaultValue = AnimationStyle.Gravity,
    )

    /**
     * The [Easing] to apply to the approach circle animation.
     */
    val easing
        get() = when (style) {
            AnimationStyle.Linear -> Easing.None
            AnimationStyle.Gravity -> Easing.InBack
            AnimationStyle.InOut1 -> Easing.InOutCubic
            AnimationStyle.InOut2 -> Easing.InOutQuint
            AnimationStyle.Accelerate1 -> Easing.InQuad
            AnimationStyle.Accelerate2 -> Easing.InCubic
            AnimationStyle.Accelerate3 -> Easing.InQuint
            AnimationStyle.Decelerate1 -> Easing.OutQuad
            AnimationStyle.Decelerate2 -> Easing.OutCubic
            AnimationStyle.Decelerate3 -> Easing.OutQuint
            AnimationStyle.BounceIn -> Easing.InBounce
            AnimationStyle.BounceOut -> Easing.OutBounce
            AnimationStyle.BounceInOut -> Easing.InOutBounce
        }

    enum class AnimationStyle {
        Linear,
        Gravity,
        InOut1,
        InOut2,
        Accelerate1,
        Accelerate2,
        Accelerate3,
        Decelerate1,
        Decelerate2,
        Decelerate3,
        BounceIn,
        BounceOut,
        BounceInOut;
    }
}