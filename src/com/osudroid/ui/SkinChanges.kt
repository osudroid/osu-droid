package com.osudroid.ui

import com.reco1l.verktex.Verktex
import com.reco1l.verktex.ui.Component
import com.reco1l.verktex.ui.container.Container

/**
 * Tells the components of the current scene that the skin changed, as `UIEngine.onSkinChange` did.
 */
object SkinChanges {

    /**
     * Calls [ISkinnable.onSkinChanged] of every component of the current scene, on the update thread.
     */
    @JvmStatic
    fun notifySkinChanged() {
        Verktex.scheduleOnUpdate { Verktex.scene.propagateSkinChange() }
    }

    private fun Component.propagateSkinChange() {
        if (this is ISkinnable) {
            onSkinChanged()
        }

        if (this is Container) {
            for (i in 0 until childCount) {
                this[i].propagateSkinChange()
            }
        }
    }
}
