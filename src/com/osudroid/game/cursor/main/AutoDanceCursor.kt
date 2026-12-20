package com.osudroid.game.cursor.main

import com.osudroid.beatmaps.DroidPlayableBeatmap
import com.osudroid.game.cursor.dance.DanceGenerator
import com.osudroid.game.cursor.dance.DancePlayer
import com.osudroid.game.cursor.dance.DanceScreenMapping
import com.osudroid.game.cursor.dance.DanceTargets
import com.osudroid.game.cursor.dance.DanceTuning
import com.osudroid.game.cursor.dance.DanceTurn
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.Constants
import ru.nsu.ccfit.zuev.osu.game.GameObject
import ru.nsu.ccfit.zuev.osu.game.GameObjectListener
import ru.nsu.ccfit.zuev.osu.game.cursor.main.AutoCursor

/** An [AutoCursor] that follows a dance path through the beatmap. */
class AutoDanceCursor(beatmap: DroidPlayableBeatmap) : AutoCursor() {

    private val mapping = DanceScreenMapping(
        Config.getRES_WIDTH().toFloat(),
        Config.getRES_HEIGHT().toFloat(),
        Constants.MAP_ACTUAL_WIDTH.toFloat(),
        Constants.MAP_ACTUAL_HEIGHT.toFloat()
    )

    private val player: DancePlayer

    private val position = FloatArray(2)

    init {
        val targets = DanceTargets.fromBeatmap(beatmap)
        DanceTurn.apply(targets)

        player = DancePlayer(
            DanceGenerator(
                targets,
                mapping.bounds(DanceTuning.SCREEN_INSET),
                DanceTargets.standardDiameter(beatmap.difficulty.difficultyCS),
                256f,
                192f
            )
        )
    }

    override fun moveToObject(obj: GameObject?, secPassed: Float, listener: GameObjectListener) = Unit

    // Sliders and spinners report their own position, the dance decides it instead.
    override fun setPosition(pX: Float, pY: Float, listener: GameObjectListener) = Unit

    override fun update(secondsElapsed: Float, secPassed: Float, listener: GameObjectListener) {
        player.positionAt(secPassed * 1000.0, position)

        val screenX = mapping.toScreenX(position[0])
        val screenY = mapping.toScreenY(position[1])

        setPosition(screenX, screenY)
        listener.onUpdatedAutoCursor(screenX, screenY)

        update(secondsElapsed)
    }
}
