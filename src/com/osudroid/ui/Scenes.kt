@file:JvmName("Scenes")

package com.osudroid.ui

import com.reco1l.verktex.Verktex
import com.reco1l.verktex.ui.Scene

/**
 * Shows [scene] in place of the current one, as the old engine's `Engine.setScene`: the game moves between scenes
 * without a stack to go back through. Nothing happens if it's the current scene already.
 */
fun setScene(scene: Scene) {
    if (Verktex.scene !== scene) {
        Verktex.replaceScene(scene)
    }
}
