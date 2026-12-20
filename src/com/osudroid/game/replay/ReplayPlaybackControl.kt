package com.osudroid.game.replay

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

/**
 * Controls playback of gameplay when replaying.
 */
class ReplayPlaybackControl : Card() {
    /**
     * Controls for playback rate.
     */
    val rateControl = ReplayPlaybackRate()

    /**
     * Controls for seeking.
     */
    val seekControl = ReplayPlaybackSeek()

    init {
        width = fill()
        title = "Playback"

        content.apply {
            +seekControl
            +rateControl
        }
    }
}
