package com.osudroid.analytics

import org.junit.Assert
import org.junit.Test

class ScoreSubmissionReasonsTest {
    private fun resolve(
        wantsOnline: Boolean = true,
        isOnline: Boolean = true,
        isMultiplayer: Boolean = false,
        submitsOnMultiplayer: Boolean = true,
        hasUnrankedMod: Boolean = false,
        isSliderLockRemoved: Boolean = false
    ) = resolveScoreSubmissionSkipReason(
        wantsOnline, isOnline, isMultiplayer, submitsOnMultiplayer, hasUnrankedMod, isSliderLockRemoved
    )

    @Test
    fun `Test each condition gives its skip reason`() {
        Assert.assertNull(resolve())
        Assert.assertNull(resolve(wantsOnline = false))
        Assert.assertNull(resolve(submitsOnMultiplayer = false))
        Assert.assertEquals(ScoreSubmissionSkipReason.OnlineModeOff, resolve(wantsOnline = false, isOnline = false))
        Assert.assertEquals(ScoreSubmissionSkipReason.NotLoggedIn, resolve(isOnline = false))
        Assert.assertEquals(
            ScoreSubmissionSkipReason.MultiplayerSubmitOff,
            resolve(isMultiplayer = true, submitsOnMultiplayer = false)
        )
        Assert.assertEquals(ScoreSubmissionSkipReason.UnrankedMod, resolve(hasUnrankedMod = true))
        Assert.assertEquals(ScoreSubmissionSkipReason.SliderLockRemoved, resolve(isSliderLockRemoved = true))
    }

    @Test
    fun `Test the first matching condition wins`() {
        Assert.assertEquals(
            ScoreSubmissionSkipReason.NotLoggedIn,
            resolve(isOnline = false, isMultiplayer = true, submitsOnMultiplayer = false, hasUnrankedMod = true)
        )
        Assert.assertEquals(
            ScoreSubmissionSkipReason.UnrankedMod,
            resolve(hasUnrankedMod = true, isSliderLockRemoved = true)
        )
    }
}
