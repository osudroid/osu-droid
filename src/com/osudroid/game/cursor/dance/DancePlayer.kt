package com.osudroid.game.cursor.dance

/** Answers where the cursor is at a time, keeping the track computed a little ahead of the queries. */
class DancePlayer(private val generator: DanceGenerator) {
    fun positionAt(timeMs: Double, out: FloatArray) {
        val track = generator.track

        val jumpedForward = timeMs > track.endTime + DanceTuning.RESTART_GAP_MS && !generator.isFinished
        val jumpedBack = timeMs < track.startTime && !generator.startsAtBeginning

        if (jumpedForward || jumpedBack) generator.restart(timeMs)

        while (!generator.isFinished && track.endTime < timeMs + DanceTuning.LOOKAHEAD_MS) {
            generator.advance()
        }

        track.positionAt(timeMs, out)
    }
}
