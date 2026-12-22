@file:JvmName("Scenes")

package com.osudroid.ui

import com.reco1l.verktex.Verktex
import com.reco1l.verktex.ui.Scene

/**
 * Shows [scene] in place of the current one and of the menus over it: the game moves between its scenes without a stack
 * to go back through, only its menus are pushed over them. Nothing happens if it's the current scene already.
 */
fun setScene(scene: Scene) {
    if (Verktex.scene !== scene) {
        Verktex.resetScenes(scene)
    }
}
