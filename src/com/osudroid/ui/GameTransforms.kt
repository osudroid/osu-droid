@file:JvmName("GameTransforms")

package com.osudroid.ui

import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.TransformSequence
import com.reco1l.verktex.ui.transformSequence
import com.reco1l.verktex.ui.transformsAt
import java.util.function.Consumer

// The old engine's sequences of modifiers, for the Java code that began them: Verktex's transform sequences, built
// by a block it calls with them.

/**
 * Kept transforms placed at [time] on the component's clock, as the old engine's `beginAbsoluteSequence`: the state
 * they give depends only on the time, so gameplay can seek.
 */
fun beginAbsoluteSequence(component: Component, time: Float, block: Consumer<TransformSequence>): TransformSequence =
    component.transformsAt(time) { block.accept(this) }

/**
 * Running transforms starting now, as the old engine's `beginModifierSequence`.
 */
fun beginSequence(component: Component, block: Consumer<TransformSequence>): TransformSequence =
    component.transformSequence { block.accept(this) }

/**
 * Running transforms starting after [delay] seconds, as the old engine's `beginDelayedSequence`.
 */
fun beginDelayedSequence(component: Component, delay: Float, block: Consumer<TransformSequence>): TransformSequence =
    component.transformSequence(delay) { block.accept(this) }
