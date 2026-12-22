package com.osudroid.ui

import com.reco1l.verktex.data.Color3
import com.reco1l.verktex.data.Colors
import com.reco1l.verktex.data.fill
import com.reco1l.verktex.graphics.Texture
import com.reco1l.verktex.input.InputEvent
import com.reco1l.verktex.ui.InteractionState
import com.reco1l.verktex.ui.Sprite
import com.reco1l.verktex.ui.container.ClickableContainer

/**
 * A button that is one of the skin's textures, such as those of the main menu, song select and the results. It's as
 * large as [sprite]'s texture unless it's given a size, which the sprite fills.
 */
open class SpriteButton(val sprite: Sprite) : ClickableContainer() {

    constructor(texture: Texture.Region?) : this(Sprite(texture))

    /**
     * The texture of the button.
     */
    var textureRegion: Texture.Region? by sprite::textureRegion

    /**
     * Whether the button takes presses, otherwise they go to what's under it.
     */
    var isEnabled = true

    /**
     * Whether the button is darker while it's pressed.
     */
    var isDarkenedWhenPressed = false

    override val tracksInteractionState
        get() = true

    init {
        sprite.width = fill()
        sprite.height = fill()
        +sprite
    }

    override fun onInputEvent(event: InputEvent): Boolean {
        return isEnabled && super.onInputEvent(event)
    }

    override fun onInteractionStateChanged(state: InteractionState) {
        if (isDarkenedWhenPressed) {
            color = if (state == InteractionState.Pressed) PRESSED_COLOR else Colors.White
        }
    }

    companion object {
        private val PRESSED_COLOR = Color3(0.7f, 0.7f, 0.7f)
    }
}
