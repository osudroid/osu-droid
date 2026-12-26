package com.reco1l.osu.ui.entity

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
import ru.nsu.ccfit.zuev.osu.Config
import ru.nsu.ccfit.zuev.osu.Utils
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

@Deprecated("Use ScrollableContainer instead.")
abstract class ScrollableList : Container()
{

    private var percentShow = -1f
    private var maxY = 100500f
    private var pointerId = -1
    private var initialY = 0f
    private var touchY = 0f
    private var secPassed = 0f
    private var tapTime = 0f

    protected var velocityY = 0f
    protected var camY = -146f
    protected var itemHeight = 0f

    init {
        width = fill()
        height = fill()
    }

    override fun onUpdate(clock: FrameClock)
    {
        super.onUpdate(clock)
        val secondsElapsed = clock.elapsedFrameTime

        secPassed += secondsElapsed

        if (childCount == 0)
            return

        if (percentShow == -1f)
        {
            var y = -camY

            for (i in 0 until childCount)
            {
                val sprite = get(i)

                sprite.setPosition(sprite.position.x, y)
                y += sprite.bounds.height + 5f
            }

            y += camY
            camY += velocityY * secondsElapsed
            maxY = y - 0.8f * (Config.getRES_HEIGHT() - 110 - (itemHeight - 32))

            if (camY <= -146 && velocityY < 0 || camY > maxY && velocityY > 0)
            {
                camY -= velocityY * secondsElapsed
                velocityY = 0f
            }

            if (abs(velocityY) <= Utils.toRes(500) * secondsElapsed)
            {
                velocityY = 0f
            }
            else velocityY -= Utils.toRes(10) * secondsElapsed * sign(velocityY)
        }
        else
        {
            percentShow += secondsElapsed * 4

            if (percentShow > 1)
                percentShow = 1f

            for (i in 0 until childCount)
            {
                val sprite = get(i)
                sprite.setPosition(-160f, 146 + 0.8f * percentShow * i * (sprite.bounds.height + 5f))
            }

            if (percentShow == 1f)
                percentShow = -1f
        }
    }

    /**
     * Scrolls the list with a press on one of its items once it's dragged, the item letting the press go then.
     */
    override fun onInputEvent(event: InputEvent): Boolean
    {
        val consumed = super.onInputEvent(event)

        if (event !is PointerEvent)
            return consumed

        if (event.action == PointerEvent.Action.Down)
        {
            if (consumed && pointerId == -1)
            {
                velocityY = 0f
                touchY = event.y
                initialY = event.y
                tapTime = secPassed
                pointerId = event.pointerId
            }
            return consumed
        }

        if (event.pointerId != pointerId)
            return consumed

        if (event.action == PointerEvent.Action.Move)
        {
            if (!consumed)
            {
                camY = max(-146f, min(camY - (event.y - touchY), maxY))
                touchY = event.y
            }
            return true
        }

        // Released: the list goes on with the speed of the drag, unless the press was a tap.
        if (!consumed && secPassed - tapTime >= 0.001f)
            velocityY = (initialY - event.y) / (secPassed - tapTime)

        pointerId = -1
        return consumed
    }
}
