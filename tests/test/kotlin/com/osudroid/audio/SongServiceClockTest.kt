package com.osudroid.audio

import com.osudroid.game.FramedBeatmapClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nsu.ccfit.zuev.audio.Status
import ru.nsu.ccfit.zuev.audio.serviceAudio.SongService

@RunWith(RobolectricTestRunner::class)
class SongServiceClockTest {
    private lateinit var songService: FakeSongService
    private lateinit var clock: SongServiceClock

    @Before
    fun setUp() {
        songService = FakeSongService()
        clock = SongServiceClock(songService)
    }

    @Test
    fun `Test start plays from the beginning when not seeked`() {
        clock.start()

        assertTrue(clock.isRunning)
        assertEquals(0f, clock.currentTime, 0f)
    }

    @Test
    fun `Test start after seeking a song that has never played keeps the position`() {
        clock.seek(9f)
        clock.start()

        assertTrue(clock.isRunning)
        assertEquals(9f, clock.currentTime, 0f)
    }

    @Test
    fun `Test start resumes from the paused position`() {
        clock.start()
        clock.seek(9f)
        clock.stop()
        clock.start()

        assertTrue(clock.isRunning)
        assertEquals(9f, clock.currentTime, 0f)
    }

    @Test
    fun `Test skipping from negative time plays the song from the skip target`() {
        val beatmapClock = FramedBeatmapClock(applyOffsets = true, requireDecoupling = true)

        beatmapClock.changeSource(clock)
        beatmapClock.seek(-0.94f)
        beatmapClock.start()
        beatmapClock.processFrame()

        beatmapClock.seek(9f)
        beatmapClock.processFrame()

        assertTrue(clock.isRunning)
        assertEquals(9f, clock.currentTime, 0f)
        assertEquals(9f, beatmapClock.currentTime, 0.001f)
    }

    /**
     * A [SongService] that emulates how BASS handles positions without loading the native library. Time does not elapse.
     */
    private class FakeSongService : SongService() {
        private var status = Status.STOPPED
        private var positionMs = 0
        private var speed = 1f

        override fun play(restart: Boolean) {
            if (restart && status != Status.PAUSED) {
                positionMs = 0
            }

            status = Status.PLAYING
        }

        override fun pause() {
            if (status == Status.PLAYING) {
                status = Status.PAUSED
            }
        }

        override fun seekTo(time: Int) {
            positionMs = time
        }

        override fun getStatus() = status
        override fun getPositionPrecise() = positionMs.toDouble()
        override fun getLength() = 162_574
        override fun getSpeed() = speed

        override fun setSpeed(speed: Float) {
            this.speed = speed
        }
    }
}
