package com.osudroid.beatmaps.hitobjects

import com.osudroid.beatmaps.parser.sections.BeatmapSectionParser.Companion.FIRST_LAZER_VERSION
import com.osudroid.math.Precision.almostEquals
import com.osudroid.math.Vector2
import com.osudroid.utils.PathApproximation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlin.math.sqrt

/**
 * Represents the path of a [Slider].
 */
class SliderPath @JvmOverloads constructor(
    /**
     * The path type of the [Slider].
     */
    val pathType: SliderPathType,

    /**
     * The control points (anchor points) of this [SliderPath].
     */
    val controlPoints: List<Vector2>,

    /**
     * The user-set distance of this [SliderPath].
     *
     * If non-`null`, [distance] will match this value, and this [SliderPath]
     * will be shortened/lengthened to match this length.
     */
    val expectedDistance: Double?,

    /**
     * The format version of the beatmap that this [SliderPath] belongs to.
     */
    val formatVersion: Int = 14,

    /**
     * The [CoroutineScope] to use for job cancellation.
     */
    scope: CoroutineScope? = null
) {
    /**
     * The calculated path of this [SliderPath].
     */
    val calculatedPath: List<Vector2>
        field = mutableListOf<Vector2>()

    /**
     * The cumulative length of this [SliderPath].
     */
    val cumulativeLength: List<Double>
        field = mutableListOf<Double>()

    /**
     * The distance of this [SliderPath] after lengthening/shortening to account for [expectedDistance].
     */
    val distance
        get() = cumulativeLength.lastOrNull() ?: 0.0

    /**
     * Any additional length of the path which was optimized out during piecewise approximation,
     * but should still be considered as part of [calculateLength].
     *
     * This is a hack for Catmull paths.
     */
    private var optimizedLength = 0.0

    init {
        calculatePath(scope)
        calculateLength(scope)
    }

    /**
     * Computes the position on the [Slider] at a given progress that ranges from 0
     * (beginning of the path) to 1 (end of the path).
     *
     * @param progress Ranges from 0 (beginning of the path) to 1 (end of the path).
     */
    fun positionAt(progress: Double) =
        progressToDistance(progress).let { interpolateVertices(indexOfDistance(it), it) }

    /**
     * Computes the slider path until a given progress that ranges from 0 (beginning of the slider) to 1 (end of the
     * slider).
     *
     * @param p0 Start progress. Ranges from 0 (beginning of the slider) to 1 (end of the slider).
     * @param p1 End progress. Ranges from 0 (beginning of the slider) to 1 (end of the slider).
     * @param scope The [CoroutineScope] to use for job cancellation.
     * @return The computed path between the two ranges.
     */
    @JvmOverloads
    fun getPathToProgress(p0: Double, p1: Double, scope: CoroutineScope? = null): MutableList<Vector2> {
        val d0 = progressToDistance(p0)
        val d1 = progressToDistance(p1)

        val startEstimate = indexOfDistance(d0)
        val endEstimate = indexOfDistance(d1)

        val estimatedSize =
            if (endEstimate >= startEstimate) endEstimate - startEstimate + 3
            else startEstimate - endEstimate + 3

        val path = ArrayList<Vector2>(estimatedSize)

        var i = 0

        while (i < calculatedPath.size && cumulativeLength[i] < d0) {
            scope?.ensureActive()
            i++
        }

        path.add(interpolateVertices(i, d0))

        while (i < calculatedPath.size && cumulativeLength[i] <= d1) {
            scope?.ensureActive()
            path.add(calculatedPath[i++])
        }

        path.add(interpolateVertices(i, d1))

        return path
    }

    /**
     * Calculates the path of this [SliderPath].
     */
    private fun calculatePath(scope: CoroutineScope?) {
        calculatedPath.clear()

        if (controlPoints.isEmpty()) {
            return
        }

        calculatedPath.add(controlPoints[0])
        var spanStart = 0

        for (i in controlPoints.indices) {
            scope?.ensureActive()

            if (isSegmentEnd(i)) {
                val spanEnd = i + 1
                val cpSpan = controlPoints.subList(spanStart, spanEnd)

                // A segment with only 1 control point comes from more than 2 equal consecutive control points.
                // That point is already in the path.
                if (cpSpan.size > 1) {
                    val subPath = calculateSubPath(cpSpan, scope)

                    // Skip the first point if it is the same as the last point of the previous segment.
                    val skipFirst = subPath.isNotEmpty() && calculatedPath.last() == subPath[0]

                    for (j in (if (skipFirst) 1 else 0) until subPath.size) {
                        calculatedPath.add(subPath[j])
                    }
                }

                spanStart = spanEnd
            }
        }
    }

    /**
     * Calculates the cumulative length and distance of this [SliderPath].
     */
    private fun calculateLength(scope: CoroutineScope?) {
        cumulativeLength.clear()
        cumulativeLength.add(0.0)

        var calculatedLength = optimizedLength

        for (i in 0 until calculatedPath.size - 1) {
            scope?.ensureActive()

            calculatedLength += calculatedPath[i + 1].getDistance(calculatedPath[i]).toDouble()
            cumulativeLength.add(calculatedLength)
        }

        if (expectedDistance != null && calculatedLength != expectedDistance) {
            // In osu!stable, if the last two path points of a slider are equal, extension is not performed.
            if (calculatedPath.size >= 2 &&
                calculatedPath.last() == calculatedPath[calculatedPath.size - 2] &&
                expectedDistance > calculatedLength
            ) {
                return
            }

            // The last length is always incorrect.
            cumulativeLength.removeAt(cumulativeLength.size - 1)
            var pathEndIndex = calculatedPath.size - 1

            if (calculatedLength > expectedDistance) {
                // The path will be shortened further, in which case we should trim any more unnecessary lengths and their associated path segments
                while (cumulativeLength.isNotEmpty() && cumulativeLength.last() >= expectedDistance) {
                    scope?.ensureActive()
                    cumulativeLength.removeAt(cumulativeLength.size - 1)
                    calculatedPath.removeAt(pathEndIndex--)
                }
            }

            if (pathEndIndex <= 0) {
                // The expected distance is negative or zero
                cumulativeLength.add(0.0)
                return
            }

            // The direction of the segment to shorten or lengthen.
            // Use scalar math to avoid temporary Vector2 allocations in this hot path.
            val previousPoint = calculatedPath[pathEndIndex - 1]
            val endPoint = calculatedPath[pathEndIndex]

            val lengthSquared = endPoint.getDistanceSquared(previousPoint)
            val inverseLength = if (lengthSquared == 0f) 0f else 1f / sqrt(lengthSquared)
            val extension = (expectedDistance - cumulativeLength.last()).toFloat()

            calculatedPath[pathEndIndex] = Vector2(
                previousPoint.x + (endPoint.x - previousPoint.x) * inverseLength * extension,
                previousPoint.y + (endPoint.y - previousPoint.y) * inverseLength * extension
            )

            cumulativeLength.add(expectedDistance)
        }
    }

    private fun calculateSubPath(subControlPoints: List<Vector2>, scope: CoroutineScope?) =
        when (pathType) {
            SliderPathType.Linear -> PathApproximation.approximateLinear(subControlPoints)

            SliderPathType.PerfectCurve ->
                if (subControlPoints.size == 3) PathApproximation.approximateCircularArc(subControlPoints, scope)
                else PathApproximation.approximateBezier(subControlPoints, scope)

            SliderPathType.Catmull ->
                optimizeCatmullPath(PathApproximation.approximateCatmull(subControlPoints, scope), scope)

            else -> PathApproximation.approximateBezier(subControlPoints, scope)
        }

    /**
     * Simplifies a Catmull path by only keeping points that are more than 6 osu!pixels apart.
     *
     * osu!stable does this to all paths when drawing them, but it only matters for Catmull paths, which form
     * "bulbs" around equal consecutive control points. The removed length is added to [optimizedLength] so
     * that the simplification does not cause the path to be lengthened.
     */
    private fun optimizeCatmullPath(subPath: List<Vector2>, scope: CoroutineScope?): List<Vector2> {
        // Each control point pair is approximated to this many points.
        val pointsPerKnot = PathApproximation.CATMULL_DETAIL * 2
        val optimizedPath = ArrayList<Vector2>(subPath.size)

        var lastStart: Vector2? = null
        var lengthSinceStart = 0.0

        for (i in subPath.indices) {
            scope?.ensureActive()

            val point = subPath[i]
            val start = lastStart

            if (start == null) {
                optimizedPath.add(point)
                lastStart = point
                continue
            }

            val distanceFromStart = start.getDistance(point)
            lengthSinceStart += subPath[i - 1].getDistance(point)

            // Keep the point if it is far enough from the start, or if it is the last point of a knot or the path.
            if (distanceFromStart > 6 || (i + 1) % pointsPerKnot == 0 || i == subPath.size - 1) {
                optimizedPath.add(point)
                optimizedLength += lengthSinceStart - distanceFromStart

                lastStart = null
                lengthSinceStart = 0.0
            }
        }

        return optimizedPath
    }

    /**
     * Converts a progress value that ranges from 0 (beginning of the path) to 1 (end of the path) to a distance along the path.
     */
    private fun progressToDistance(progress: Double) = progress.coerceIn(0.0, 1.0) * distance

    /**
     * Interpolates vertices of the [SliderPath] at a certain point.
     */
    private fun interpolateVertices(i: Int, d: Double): Vector2 {
        if (calculatedPath.isEmpty()) {
            return Vector2(0f)
        }

        if (i <= 0) {
            return calculatedPath[0]
        }

        if (i >= calculatedPath.size) {
            return calculatedPath[calculatedPath.size - 1]
        }

        val p0 = calculatedPath[i - 1]
        val p1 = calculatedPath[i]
        val d0 = cumulativeLength[i - 1]
        val d1 = cumulativeLength[i]

        // Avoid division by and almost-zero number in case two points are extremely close to each other.
        if (almostEquals(d0, d1)) {
            return p0
        }

        val w = (d - d0) / (d1 - d0)
        val t = w.toFloat()

        return Vector2(
            p0.x + (p1.x - p0.x) * t,
            p0.y + (p1.y - p0.y) * t
        )
    }

    /**
     * Binary searches the cumulative length array and returns the
     * index at which the index of the array is more than [d].
     *
     * @param d The distance to search.
     * @return The index.
     */
    private fun indexOfDistance(d: Double): Int {
        if (cumulativeLength.isEmpty() || d < cumulativeLength[0]) {
            return 0
        }

        if (d >= cumulativeLength[cumulativeLength.size - 1]) {
            return cumulativeLength.size
        }

        var l = 0
        var r = cumulativeLength.size - 2

        while (l <= r) {
            val pivot = l + (r - l shr 1)
            val length = cumulativeLength[pivot]

            when {
                length < d -> l = pivot + 1
                length > d -> r = pivot - 1
                else -> return pivot
            }
        }

        return l
    }

    /**
     * Determines whether the control point at an index ends a segment of this [SliderPath].
     */
    private fun isSegmentEnd(index: Int) = when {
        index == controlPoints.size - 1 -> true

        // The last control point of each segment is not allowed to start a new implicit segment.
        index == controlPoints.size - 2 -> false

        // Legacy Catmull sliders don't support multiple segments, so adjacent Catmull segments should be treated as one.
        // More importantly, this is not applied to the first control point, which may duplicate the slider path's
        // position resulting in a duplicate (0,0) control point in the resultant list.
        pathType == SliderPathType.Catmull && formatVersion < FIRST_LAZER_VERSION -> false

        // Keep progressing while an implicit segment doesn't need to be started.
        else -> controlPoints[index] == controlPoints[index + 1]
    }
}
