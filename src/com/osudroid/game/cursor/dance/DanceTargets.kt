package com.osudroid.game.cursor.dance

import com.osudroid.beatmaps.DroidPlayableBeatmap
import com.osudroid.beatmaps.hitobjects.HitCircle
import com.osudroid.beatmaps.hitobjects.HitObject
import com.osudroid.beatmaps.hitobjects.Slider
import com.osudroid.beatmaps.hitobjects.Spinner
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderRepeat
import com.osudroid.beatmaps.hitobjects.sliderobject.SliderTick
import com.osudroid.utils.CircleSizeCalculator
import kotlin.math.ceil

object DanceTargets {
    fun fromBeatmap(beatmap: DroidPlayableBeatmap): Array<DanceTarget> {
        val builder = Builder(beatmap)

        for (obj in beatmap.hitObjects.objects) {
            val position = obj.gameplayStackedPosition
            val x = position.x
            val y = position.y

            if (!obj.startTime.isFinite() || !x.isFinite() || !y.isFinite()) {
                continue
            }

            when (obj) {
                is HitCircle -> builder.add(DanceTargetKind.Circle, obj.startTime, x, y)

                is Slider -> builder.addSlider(obj, x, y)

                is Spinner -> {
                    if (obj.endTime.isFinite() && obj.endTime > obj.startTime) {
                        builder.add(DanceTargetKind.Spinner, obj.startTime, x, y, obj.endTime)
                    }
                }

                else -> Unit
            }
        }

        // Stable, so targets sharing a time keep the order of their objects.
        builder.targets.sortBy { it.time }

        return builder.targets.toTypedArray()
    }

    fun standardDiameter(cs: Float) = 2 * HitObject.OBJECT_RADIUS * CircleSizeCalculator.standardCSToStandardScale(cs)

    fun safeBeatLength(msPerBeat: Double) =
        if (msPerBeat.isFinite() && msPerBeat > 0.0) msPerBeat else DanceTuning.DEFAULT_BEAT_MS

    private class Builder(beatmap: DroidPlayableBeatmap) {
        val targets = ArrayList<DanceTarget>(beatmap.hitObjects.objects.size * 2)

        private val timing = beatmap.controlPoints.timing
        private val breaks = beatmap.events.breaks
        private var previous: DanceTarget? = null

        fun add(
            kind: DanceTargetKind,
            time: Double,
            x: Float,
            y: Float,
            endTime: Double = time,
            ball: SliderBall? = null
        ) {
            val beatLength = safeBeatLength(timing.controlPointAt(time).msPerBeat)
            val prev = previous
            val afterBreak = kind.startsObject && prev != null && breaks.any { it.startTime >= prev.time && it.endTime <= time }
            val target = DanceTarget(kind, time, x, y, endTime, ball, beatLength, afterBreak)

            targets.add(target)
            previous = target
        }

        fun addSlider(slider: Slider, x: Float, y: Float) {
            val startTime = slider.startTime
            val duration = slider.duration

            if (!duration.isFinite() || duration <= 0.0) {
                add(DanceTargetKind.Circle, startTime, x, y)
                return
            }

            val ball = createBall(slider, x, y)
            val end = slider.curvePositionAt(1.0)
            val ticks = ArrayList<DanceTarget>()

            for (nested in slider.nestedHitObjects) {
                val time = nested.startTime

                if (nested !is SliderTick && nested !is SliderRepeat) {
                    continue
                }

                val curve = slider.curvePositionAt((time - startTime) / duration)
                val tick = DanceTarget(DanceTargetKind.SliderTick, time, x + curve.x, y + curve.y, time, ball)

                if (!tick.time.isFinite() || !tick.x.isFinite() || !tick.y.isFinite()) {
                    ticks.clear()
                    ticks.add(tick)
                    break
                }

                if (time > startTime && time < slider.endTime) {
                    ticks.add(tick)
                }
            }

            val broken = ball == null || !(x + end.x).isFinite() || !(y + end.y).isFinite() ||
                ticks.any { !it.time.isFinite() || !it.x.isFinite() || !it.y.isFinite() }

            if (broken) {
                add(DanceTargetKind.Circle, startTime, x, y)
                return
            }

            add(DanceTargetKind.SliderHead, startTime, x, y)

            for (tick in ticks) {
                add(DanceTargetKind.SliderTick, tick.time, tick.x, tick.y, ball = ball)
            }

            add(DanceTargetKind.SliderEnd, slider.endTime, x + end.x, y + end.y, ball = ball)
        }

        // Every reversal must land on a sample, otherwise interpolation cuts the tip.
        private fun ballSampleCount(slider: Slider): Int {
            val spans = slider.spanCount
            var sections = maxOf(1, ceil(slider.spanDuration / DanceTuning.BALL_SAMPLE_MS).toInt())

            if (spans.toLong() * sections + 1 > DanceTuning.BALL_MAX_SAMPLES) {
                sections = maxOf(1, (DanceTuning.BALL_MAX_SAMPLES - 1) / spans)
            }

            return minOf(spans.toLong() * sections + 1, DanceTuning.BALL_MAX_SAMPLES.toLong()).toInt()
        }

        private fun createBall(slider: Slider, x: Float, y: Float): SliderBall? {
            val count = ballSampleCount(slider)
            val xs = FloatArray(count)
            val ys = FloatArray(count)

            for (i in 0 until count) {
                val curve = slider.curvePositionAt(i / (count - 1).toDouble())

                xs[i] = x + curve.x
                ys[i] = y + curve.y

                if (!xs[i].isFinite() || !ys[i].isFinite()) {
                    return null
                }
            }

            return SliderBall(slider.startTime, slider.endTime, slider.gameplayRadius.toFloat(), xs, ys)
        }
    }
}
