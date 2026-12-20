package com.osudroid.game.cursor.dance

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Walks through the targets and appends the cursor path to [track], at most twice [DanceTuning.MAX_CHUNK_MS] per step. */
class DanceGenerator(
    private val targets: Array<DanceTarget>,
    private val bounds: DanceBounds,
    private val standardDiameter: Float,
    private val startX: Float,
    private val startY: Float
) {
    val track = DanceTrack(trackCapacity(targets))

    var isFinished = false
        private set

    /** Whether the track begins before the first target. */
    var startsAtBeginning = true
        private set

    private val follower = DanceFollower(bounds)
    private val guide = DanceGuide()
    private val gap = DanceGap()
    private val point = FloatArray(2)

    private val bufferSize = (2 * DanceTuning.MAX_CHUNK_MS / DanceTuning.STEP_MS).toInt() + 2
    private val times = DoubleArray(bufferSize)
    private val guideX = FloatArray(bufferSize)
    private val guideY = FloatArray(bufferSize)
    private val outX = FloatArray(bufferSize)
    private val outY = FloatArray(bufferSize)

    private var next = 0
    private var mode = MODE_NONE
    private var gapStart = 0.0
    private var gapEnd = 0.0
    private var ball: SliderBall? = null

    // Velocity at the end of the previous curve.
    private var exitVx = 0f
    private var exitVy = 0f

    // Where and how the cursor joins the orbit of the spinner ahead.
    private var orbitAngle = 0f
    private var orbitDirection = 1
    private var orbitPeriod = 0f
    private var entryX = 0f
    private var entryY = 0f

    init {
        restart()
    }

    fun restart(timeMs: Double = Double.NEGATIVE_INFINITY) {
        track.clear()
        mode = MODE_NONE
        ball = null
        exitVx = 0f
        exitVy = 0f
        isFinished = false

        val limit = timeMs - DanceTuning.RESTART_MARGIN_MS
        var resume = -1

        for (i in targets.indices) {
            val target = targets[i]
            if (target.endsObject && target.endTime <= limit) resume = i
        }

        if (resume < 0) {
            follower.reset(startX, startY)
            startsAtBeginning = true
            next = 0

            if (targets.isEmpty()) {
                track.add(0.0, startX, startY)
                isFinished = true
            } else {
                track.add(targets[0].time - DanceTuning.LEAD_IN_MS, startX, startY)
            }
            return
        }

        val target = targets[resume]
        val offset = if (target.kind == DanceTargetKind.Spinner) DanceTuning.SPINNER_RADIUS else 0f
        val x = bounds.clampX(target.x + offset)
        val y = bounds.clampY(target.y)
        follower.reset(x, y)
        track.add(target.endTime, x, y)
        startsAtBeginning = false
        next = resume + 1
    }

    fun advance(): Boolean {
        if (isFinished) return false

        if (mode == MODE_NONE) {
            if (next >= targets.size) {
                isFinished = true
                return false
            }

            val target = targets[next]
            val now = track.endTime

            if (target.time <= now) {
                if (target.kind == DanceTargetKind.Spinner) {
                    aimAtOrbit(target, follower.x, follower.y, true)
                    follower.moveTo(bounds.clampX(entryX), bounds.clampY(entryY))
                } else {
                    follower.moveTo(bounds.clampX(target.x), bounds.clampY(target.y))
                }
                finishApproach(target)
                return true
            }

            follower.moveTo(follower.x, follower.y)
            gapStart = now
            gapEnd = target.time

            val ball = target.ball
            if ((target.kind == DanceTargetKind.SliderTick || target.kind == DanceTargetKind.SliderEnd) && ball != null) {
                startSliderDance(target, ball)
            } else {
                chooseMove(target)
            }
        }

        emitPiece()
        return true
    }

    fun generateAll() {
        restart()
        while (!isFinished) advance()
    }

    private fun chooseMove(target: DanceTarget) {
        fillGap(target)

        if (target.kind == DanceTargetKind.Spinner) {
            approachOrbit(target)
            return
        }

        val pattern =
            if (target.startsObject) DancePatterns.classify(targets, next, standardDiameter) else DancePattern.Flow

        DanceMoves.forPattern(pattern, gap, guide, bounds)

        if (pattern != DancePattern.Break && pattern != DancePattern.Stack &&
            gapEnd - gapStart >= DanceTuning.LONG_WAIT_MS
        ) {
            guide.easeWait = true
        }

        mode = MODE_MOVE
    }

    private fun approachOrbit(target: DanceTarget) {
        aimAtOrbit(target, gap.x0, gap.y0, false)
        gap.x1 = entryX
        gap.y1 = entryY

        if (DancePatterns.classify(targets, next, standardDiameter) == DancePattern.Break) {
            DanceMoves.flight(gap, guide, bounds)
        } else {
            val speed = orbitDirection * 2f * PI_F * DanceTuning.SPINNER_RADIUS / orbitPeriod
            DanceMoves.flowInto(gap, guide, -speed * sin(orbitAngle), speed * cos(orbitAngle))
            if (gapEnd - gapStart >= DanceTuning.LONG_WAIT_MS) guide.easeWait = true
        }

        mode = MODE_MOVE
    }

    private fun aimAtOrbit(target: DanceTarget, px: Float, py: Float, teleport: Boolean) {
        orbitDirection = if (target.turn < 0) -1 else 1
        orbitPeriod = DanceMoves.orbitPeriod(target.beatLength)
        orbitAngle = DanceMoves.orbitEntryAngle(px, py, target.x, target.y, orbitDirection, teleport)
        entryX = target.x + DanceTuning.SPINNER_RADIUS * cos(orbitAngle)
        entryY = target.y + DanceTuning.SPINNER_RADIUS * sin(orbitAngle)
    }

    private fun startSliderDance(target: DanceTarget, ball: SliderBall) {
        fillGap(target)
        DanceMoves.flow(gap, guide)
        this.ball = ball
        mode = MODE_SLIDER
    }

    private fun fillGap(target: DanceTarget) {
        gap.x0 = follower.x
        gap.y0 = follower.y
        gap.t0 = gapStart
        // An unclamped target lets the cursor reach the edge early and wait there.
        gap.x1 = bounds.clampX(target.x)
        gap.y1 = bounds.clampY(target.y)
        gap.t1 = gapEnd
        gap.vx = exitVx
        gap.vy = exitVy

        gap.hasNext = next + 1 < targets.size
        if (gap.hasNext) {
            val successor = targets[next + 1]
            gap.nx = successor.x
            gap.ny = successor.y
            gap.tn = successor.time
        }

        gap.turn = target.turn.coerceIn(-1, 1)
        gap.diameter = standardDiameter
    }

    private fun startSpin(target: DanceTarget) {
        val now = track.endTime

        if (target.endTime <= now) {
            next++
            return
        }

        follower.moveTo(follower.x, follower.y)
        gapStart = now
        gapEnd = target.endTime
        guide.setOrbit(
            target.x, target.y, DanceTuning.SPINNER_RADIUS, orbitAngle, orbitDirection, orbitPeriod,
            (gapEnd - gapStart).toFloat()
        )
        mode = MODE_SPIN
    }

    private fun emitPiece() {
        val pieceStart = track.endTime
        // The landing ramp acts only in the last piece, so that piece is never short.
        val pieceEnd =
            if (gapEnd - pieceStart <= 2 * DanceTuning.MAX_CHUNK_MS) gapEnd else pieceStart + DanceTuning.MAX_CHUNK_MS
        val span = gapEnd - gapStart
        var count = 0
        var k = 1

        while (true) {
            val t = pieceStart + k * DanceTuning.STEP_MS
            if (t > pieceEnd - DanceTuning.STEP_MS / 4) break
            times[count++] = t
            k++
        }
        times[count++] = pieceEnd

        for (i in 0 until count) {
            guide.positionAt(((times[i] - gapStart) / span).toFloat(), point)
            guideX[i] = point[0]
            guideY[i] = point[1]
        }

        val gapDone = pieceEnd == gapEnd
        follower.follow(guideX, guideY, times, count, pieceStart, gapDone && mode != MODE_SPIN, outX, outY)

        val ball = ball
        if (mode == MODE_SLIDER && ball != null) leash(ball, count)

        // A leashed cursor follows the slider ball out of the field.
        for (i in 0 until count) {
            outX[i] = bounds.clampX(outX[i])
            outY[i] = bounds.clampY(outY[i])
            track.add(times[i], outX[i], outY[i])
        }

        if (mode == MODE_SLIDER) follower.moveTo(outX[count - 1], outY[count - 1])

        if (!gapDone) return

        exitVx = guide.exitVx
        exitVy = guide.exitVy
        this.ball = null

        val spun = mode == MODE_SPIN
        mode = MODE_NONE
        if (spun) next++ else finishApproach(targets[next])
    }

    private fun leash(ball: SliderBall, count: Int) {
        val radius = DanceTuning.SLIDER_LEASH_RATIO * ball.radius

        for (i in 0 until count) {
            ball.positionAt(times[i], point)
            val dx = outX[i] - point[0]
            val dy = outY[i] - point[1]
            val distance = sqrt(dx * dx + dy * dy)

            if (distance > radius) {
                val s = radius / distance
                outX[i] = point[0] + dx * s
                outY[i] = point[1] + dy * s
            }
        }
    }

    private fun finishApproach(target: DanceTarget) {
        if (target.kind == DanceTargetKind.Spinner) {
            startSpin(target)
        } else {
            next++
        }
    }

    private companion object {
        const val MODE_NONE = 0
        const val MODE_MOVE = 1
        const val MODE_SLIDER = 2
        const val MODE_SPIN = 3

        const val PI_F = PI.toFloat()

        // Enough points for the whole map, so the list does not grow during play.
        fun trackCapacity(targets: Array<DanceTarget>): Int {
            if (targets.isEmpty()) return 1

            var end = targets[0].endTime
            for (target in targets) end = maxOf(end, target.endTime)

            val span = end - (targets[0].time - DanceTuning.LEAD_IN_MS)
            val points = span / DanceTuning.STEP_MS +
                2.0 * targets.size + DanceTuning.TRACK_MARGIN_POINTS

            return if (points > 0.0) minOf(points, DanceTuning.MAX_TRACK_POINTS.toDouble()).toInt() else 1
        }
    }
}
