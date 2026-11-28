package com.reco1l.andengine

import android.app.Activity
import android.view.*
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.reco1l.andengine.component.*
import com.reco1l.andengine.ui.*
import com.rian.andengine.HUD
import com.rian.andengine.timing.IClockProvider
import com.rian.andengine.timing.PresentedFrameClock
import com.rian.andengine.timing.ThrottledFrameClock
import org.andengine.engine.Engine
import org.andengine.engine.options.EngineOptions
import org.andengine.entity.IEntity
import org.andengine.entity.scene.*
import org.andengine.graphics.DrawContext
import org.andengine.graphics.view.PresentedFrameBatch
import org.andengine.input.touch.*
import org.andengine.util.annotation.GLThread
import kotlin.math.*
import org.andengine.engine.camera.Camera

class UIEngine(val context: Activity, options: EngineOptions) : Engine(options),
    IClockProvider<ThrottledFrameClock> {
    override val clock = ThrottledFrameClock()

    /**
     * Measures the rate at which frames are presented to the display.
     */
    val presentedClock = PresentedFrameClock()

    /**
     * The global HUD used for overlays (menus, dialogs, etc).
     */
    val overlay = HUD().also { it.updateClock(clock) }

    /**
     * The resource manager for loading and accessing UI resources (fonts, textures, etc).
     */
    val resources = UIResourceManager(context)

    /**
     * The current focused entity.
     */
    var focusedEntity: UIComponent? = null
        set(value) {
            if (value != null && value !is IFocusable) {
                throw IllegalArgumentException("value must be an instance of IFocusable")
            }

            if (field != value) {
                (field as? IFocusable)?.onBlur()
                field = value

                if (value != null) {
                    value.onFocus()

                    val (_, sceneY) = value.convertLocalToSceneCoordinates(0f, value.height)
                    val (_, surfaceY) = camera.convertSceneToSurfaceCoordinates(0f, sceneY, false)

                    focusedEntitySurfacePositionY = surfaceY
                }
            }
        }


    private var focusedEntitySurfacePositionY = 0f


    init {
        current = this
        camera.hud = overlay
    }


    override fun onDrawScene(drawContext: DrawContext, pCamera: Camera) {
        UIComponent.invalidateSizeCache()
        val focusedEntity = focusedEntity

        if (focusedEntity != null) {

            if (focusedEntity is UITextInput) {

                val keyboardHeight = ViewCompat.getRootWindowInsets(context.window.decorView)
                    ?.getInsets(WindowInsetsCompat.Type.ime())
                    ?.bottom
                    ?.toFloat() ?: 0f

                val offset = max(0f, focusedEntitySurfacePositionY - (surfaceHeight - keyboardHeight))

                val (_, sceneOffset) = camera.convertSurfaceToSceneCoordinates(0f, offset)

                // Current scene isn't supposed to have any other position rather than 0,0
                // so we assume it is safe to override the position.
                scene.setPosition(0f, -sceneOffset)
                scene.childScene?.setPosition(0f, -sceneOffset)
                overlay.setPosition(0f, -sceneOffset)
            }

        } else {
            scene.setPosition(0f, 0f)
            scene.childScene?.setPosition(0f, 0f)
            overlay.setPosition(0f, 0f)
        }

        super.onDrawScene(drawContext, pCamera)
    }


    /**
     * Called when the skin is changed.
     */
    fun onSkinChange() {
        val scene = scene ?: return

        fun IEntity.propagateSkinChange() {

            if (this is ISkinnable) {
                onSkinChanged()
            }

            forEach { it.propagateSkinChange() }
        }

        scene.propagateSkinChange()
    }

    /**
     * Called when the theme is changed.
     */
    fun onThemeChange(theme: Theme) {
        val scene = scene ?: return

        fun IEntity.propagateThemeChange() {

            if (this is UIComponent) {
                onThemeChanged(theme)
            }

            if (this is Scene) {
                childScene?.propagateThemeChange()
            }

            forEach { it.propagateThemeChange() }
        }

        scene.propagateThemeChange()
    }

    /**
     * Called when a key is pressed.
     */
    fun onKeyPress(keyCode: Int, event: KeyEvent): Boolean {

        fun IEntity.propagateKeyPress(keyCode: Int, event: KeyEvent): Boolean {

            if (this is UIComponent && onKeyPress(keyCode, event)) {
                return true
            }

            for (i in childCount - 1 downTo 0) {
                if (getChildByIndex(i).propagateKeyPress(keyCode, event)) {
                    return true
                }
            }

            return false
        }

        if (overlay.propagateKeyPress(keyCode, event)) {
            return true
        }

        val scene = scene ?: return false

        if (scene.childScene?.propagateKeyPress(keyCode, event) == true) {
            return true
        }

        return scene.propagateKeyPress(keyCode, event)
    }


    override fun onTouchHUD(camera: Camera, event: TouchEvent): Boolean {

        if (checkFocusedEntityBounds(event)) {
            return true
        }

        return super.onTouchHUD(camera, event)
    }


    override fun onTouchScene(scene: Scene, event: TouchEvent): Boolean {

        if (checkFocusedEntityBounds(event)) {
            return true
        }

        return super.onTouchScene(scene, event)
    }

    @GLThread
    override fun onPresentedFrames(pBatch: PresentedFrameBatch) {
        if (pBatch.wasReset) {
            presentedClock.reset()
        }

        for (i in 0 until pBatch.count) {
            presentedClock.onFramePresented(pBatch.presentTimes[i])
        }

        presentedClock.isAvailable = pBatch.isAvailable
    }

    override fun onUpdate(pNanosecondsElapsed: Long) {
        UIComponent.invalidateSizeCache()
        clock.processFrame()

        super.onUpdate((clock.elapsedFrameTime * 1e9).toLong())
    }

    override fun setScene(scene: Scene?) {
        mScene?.onDetached()
        super.setScene(scene)
        scene?.onAttached()
    }

    /**
     * Checks whether a [TouchEvent] starts outside the bounds of [focusedEntity] and blurs [focusedEntity] if so.
     *
     * @param event The [TouchEvent] to check against the [focusedEntity]'s bounds.
     * @return `true` if [focusedEntity] exists and was blurred, `false` otherwise.
     */
    private fun checkFocusedEntityBounds(event: TouchEvent): Boolean {
        val focusedEntity = focusedEntity

        // Only a new touch blurs.
        if (focusedEntity != null && event.isActionDown) {
            val (left, top) = focusedEntity.convertLocalToSceneCoordinates(0f, 0f)
            val (right, bottom) = focusedEntity.convertLocalToSceneCoordinates(focusedEntity.width, focusedEntity.height)

            if (event.x < left || event.x > right || event.y < top || event.y > bottom) {
                (focusedEntity as IFocusable).blur()
                return true
            }
        }

        return false
    }

    companion object {

        @JvmStatic
        lateinit var current: UIEngine
            private set

    }
}