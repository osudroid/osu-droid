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
import kotlin.math.sign

@Deprecated("Use ScrollableContainer instead.")
abstract class ScrollableList : Container()
{

    var isScroll = false
        private set

    private var percentShow = -1f
    private var maxY = 100500f
    private var pointerId = -1
    private var initialY = -1f
    private var touchY: Float? = null
    private var secPassed = 0f
    private var tapTime = 0f

    protected var velocityY = 0f
    protected var camY = -146f
    protected var itemHeight = 0f

    init {
        width = fill()
        height = fill()
    }

    /**
     * Scrolls the list with a pointer event given to one of its items, as AndEngine's scroll detector did.
     */
    fun handleScrolling(event: PointerEvent)
    {
        onScroll(event)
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
                isScroll = false
            }

            if (abs(velocityY) <= Utils.toRes(500) * secondsElapsed)
            {
                velocityY = 0f
                isScroll = false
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

    private fun onScroll(event: PointerEvent)
    {
        when (event.action)
        {
            PointerEvent.Action.Down ->
            {
                velocityY = 0f
                touchY = event.y
                pointerId = event.pointerId
                tapTime = secPassed
                initialY = touchY!!
                isScroll = true
            }

            PointerEvent.Action.Move -> if (pointerId == -1 || pointerId == event.pointerId)
            {
                isScroll = true
                if (initialY == -1f)
                {
                    velocityY = 0f
                    touchY = event.y
                    pointerId = event.pointerId
                    tapTime = secPassed
                    initialY = touchY!!
                }
                val dy = event.y - touchY!!
                camY -= dy
                touchY = event.y

                if (camY <= -146)
                {
                    camY = -146f
                    velocityY = 0f
                }
                else if (camY >= maxY)
                {
                    camY = maxY
                    velocityY = 0f
                }
            }

            else -> if (pointerId == -1 || pointerId == event.pointerId)
            {
                touchY = null

                if (secPassed - tapTime < 0.001f || initialY == -1f)
                {
                    velocityY = 0f
                    isScroll = false
                }
                else
                {
                    velocityY = (initialY - event.y) / (secPassed - tapTime)
                    isScroll = true
                }
                pointerId = -1
                initialY = -1f
            }
        }
    }
}
