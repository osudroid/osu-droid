package com.osudroid.game.cursor.dance

import org.junit.Assert
import org.junit.Test

class DanceTurnTest {
    private val square = listOf(100f to 100f, 300f to 100f, 300f to 300f, 100f to 300f)

    private fun targets(points: List<Pair<Float, Float>>) = Array(points.size) {
        DanceTarget(DanceTargetKind.Circle, it * 300.0, points[it].first, points[it].second)
    }

    private fun run(points: List<Pair<Float, Float>>) = targets(points).also { DanceTurn.apply(it) }

    @Test
    fun squareTurningPositive() {
        val result = run(square + square)

        Assert.assertTrue(result.all { it.turn == 1 })
    }

    @Test
    fun squareTurningNegative() {
        val result = run((square + square).reversed())

        Assert.assertTrue(result.all { it.turn == -1 })
    }

    @Test
    fun straightLineStaysUndecided() {
        val result = run(List(8) { 100f + it * 50f to 200f })

        Assert.assertTrue(result.all { it.turn == 0 })
    }

    @Test
    fun undecidedStretchKeepsTheLastDirection() {
        val result = run(square + square + List(30) { 100f + it * 10f to 200f })

        Assert.assertEquals(1, result.last().turn)
    }

    @Test
    fun directionFlipsWhenTheMapTurnsTheOtherWay() {
        val result = run(square + square + (square + square).reversed())

        Assert.assertEquals(1, result.first().turn)
        Assert.assertEquals(-1, result.last().turn)
    }

    @Test
    fun stackedPointsDoNotCountAsCorners() {
        val result = run((square + square).flatMap { listOf(it, it, it) })

        Assert.assertTrue(result.all { it.turn == 1 })
    }
}
