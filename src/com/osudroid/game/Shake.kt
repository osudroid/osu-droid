package com.osudroid.game

import com.edlplan.framework.easing.Easing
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

/**
 * The duration of a single shake, in seconds. This is the value osu!lazer uses for hit circles and sliders.
 */
const val DEFAULT_SHAKE_DURATION = 0.03f

/**
 * Shakes this [Component] horizontally, mirroring osu!lazer's `DrawableExtensions.Shake`.
 *
 * The shake animates [Component.translationX] using the [com.rian.andengine.modifier.UniversalModifier] system. As
 * the translation is independent of [Component.x], it does not interfere with code that positions the
 * [Component] itself.
 *
 * Calling this while the [Component] is already shaking restarts the shake.
 *
 * @param magnitude The displacement of the shake, in pixels.
 * @param shakeDuration The duration of a single shake, in seconds. The whole animation takes 4 times as long.
 */
@JvmOverloads
fun Component.shake(magnitude: Float, shakeDuration: Float = DEFAULT_SHAKE_DURATION) {
    // Finish any running shake so the translation is back at its resting value before a new one starts.
    finishModifiers(false, ModifierType.TranslateX)

    beginModifierSequence {
        translateToX(magnitude, shakeDuration / 2, Easing.OutSine)
        then().translateToX(-magnitude, shakeDuration, Easing.InOutSine)
        then().translateToX(magnitude, shakeDuration, Easing.InOutSine)
        then().translateToX(-magnitude, shakeDuration, Easing.InOutSine)
        then().translateToX(0f, shakeDuration / 2, Easing.InSine)
    }
}
