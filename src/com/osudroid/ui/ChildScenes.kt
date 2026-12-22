@file:JvmName("ChildScenes")

package com.osudroid.ui

import com.reco1l.verktex.data.Padding
import com.reco1l.verktex.ui.Scene
import java.util.WeakHashMap

// The child scene of each scene. Read and changed on the update thread, as the tree is.
private val childScenes = WeakHashMap<Scene, Scene>()

/**
 * Shows [child] over this scene, as AndEngine's `setChildScene` did: it's added on top of the scene's content and
 * takes the presses nothing of it takes, so nothing under it gets them. A previous child scene is removed first.
 */
fun Scene.setChildScene(child: Scene) {
    clearChildScene()
    child.isInterceptingInput = true
    childScenes[this] = child
    this += child
}

/**
 * The scene shown over this one with [setChildScene], or null.
 */
val Scene.childScene: Scene?
    get() = childScenes[this]?.takeIf { it.parent === this }

/**
 * Whether a scene is shown over this one with [setChildScene].
 */
fun Scene.hasChildScene() = childScene != null

/**
 * Removes the scene shown over this one with [setChildScene], if any.
 */
fun Scene.clearChildScene() {
    val child = childScenes.remove(this) ?: return
    if (child.parent === this) {
        this -= child
    }
}

/**
 * The scene this one is shown over with [setChildScene], or null.
 */
val Scene.parentScene: Scene?
    get() = (parent as? Scene)?.takeIf { childScenes[it] === this }

/**
 * A scene of the game, with the `show` and `back` of AndEngine's scenes: [show] makes it the current scene, and [back]
 * removes its child scene and takes it away from the scene it's shown over, if it's a child scene.
 */
open class BaseScene : Scene() {

    init {
        // Drawn under the display's cutouts, as the old engine's scenes were.
        padding = Padding.Zero
    }

    /**
     * Makes this scene the current one. Child scenes override it to show themselves over the current scene instead.
     */
    open fun show() {
        setScene(this)
    }

    /**
     * Removes this scene's child scene, and this scene from the scene it's shown over.
     */
    open fun back() {
        clearChildScene()
        parentScene?.clearChildScene()
    }
}
