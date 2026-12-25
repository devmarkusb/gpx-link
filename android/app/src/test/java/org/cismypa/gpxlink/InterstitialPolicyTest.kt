package org.cismypa.gpxlink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterstitialPolicyTest {

    @Test
    fun coldStartNeverShows() {
        val policy = InterstitialPolicy()
        assertFalse(policy.shouldShowOnForegroundReturn(0L))
    }

    @Test
    fun shortBackgroundIsNotAReturn() {
        val policy = InterstitialPolicy()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(InterstitialPolicy.MIN_BACKGROUND_MS - 1))
        // The next return is the first qualifying one, so it is still not shown.
        policy.noteBackground(10_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(10_000L + InterstitialPolicy.MIN_BACKGROUND_MS))
    }

    @Test
    fun everySecondQualifyingReturnShows() {
        val policy = InterstitialPolicy()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(60_000L))
        policy.noteBackground(200_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(260_000L))
        policy.noteBackground(500_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(560_000L))
        policy.noteBackground(800_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(860_000L))
    }

    @Test
    fun returnFromInterstitialOverlayIsNotCounted() {
        val policy = InterstitialPolicy()
        policy.noteInterstitialShown(0L)
        policy.noteBackground(5_000L, whileAdShowing = true)
        assertFalse(policy.shouldShowOnForegroundReturn(10_000L))
        // Without counting the overlay return this is qualifying return #1 (not shown). If the
        // overlay return had counted, this would be #2 and the gap since 0L is satisfied.
        policy.noteBackground(20_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(200_000L))
    }

    @Test
    fun returnFromExternalUiIsNotCountedAndFlagIsCleared() {
        val policy = InterstitialPolicy()
        policy.noteExternalUiOpened()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(120_000L))
        // The external UI flag must not survive the first return.
        policy.noteBackground(200_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(260_000L))
        policy.noteBackground(400_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(460_000L))
    }

    @Test
    fun sharedGapBlocksReturnSlot() {
        val policy = InterstitialPolicy()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(60_000L))
        policy.noteInterstitialShown(70_000L)
        // Qualifying return #2, but an interstitial was shown 80s ago.
        policy.noteBackground(90_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(150_000L))
        // Qualifying return #3 is skipped, #4 has enough spacing again.
        policy.noteBackground(200_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(260_000L))
        policy.noteBackground(400_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(460_000L))
    }

    @Test
    fun actionTriggerRespectsSharedGap() {
        val policy = InterstitialPolicy()
        policy.noteAction()
        assertFalse(policy.shouldShowOnAction(0L))
        policy.noteAction()
        assertTrue(policy.shouldShowOnAction(0L))
        policy.noteInterstitialShown(10_000L)
        policy.noteAction()
        policy.noteAction()
        assertFalse(policy.shouldShowOnAction(10_000L + InterstitialPolicy.MIN_GAP_MS - 1))
        assertTrue(policy.shouldShowOnAction(10_000L + InterstitialPolicy.MIN_GAP_MS))
    }

    @Test
    fun longWaitDoesNotQualifyFirstAction() {
        val policy = InterstitialPolicy()
        policy.noteAction()
        assertFalse(policy.shouldShowOnAction(100_000L))
        policy.noteAction()
        assertTrue(policy.shouldShowOnAction(100_000L))
    }

    @Test
    fun shownInterstitialResetsActionCount() {
        val policy = InterstitialPolicy()
        policy.noteAction()
        policy.noteAction()
        assertTrue(policy.shouldShowOnAction(0L))
        policy.noteInterstitialShown(0L)
        policy.noteAction()
        assertFalse(policy.shouldShowOnAction(InterstitialPolicy.MIN_GAP_MS))
        policy.noteAction()
        assertTrue(policy.shouldShowOnAction(InterstitialPolicy.MIN_GAP_MS))
    }

    @Test
    fun adClickGuardsActionTrigger() {
        val policy = InterstitialPolicy()
        policy.noteAdClicked(0L)
        policy.noteAction()
        policy.noteAction()
        assertFalse(policy.shouldShowOnAction(InterstitialPolicy.AD_CLICK_GUARD_MS - 1))
        assertTrue(policy.shouldShowOnAction(InterstitialPolicy.AD_CLICK_GUARD_MS))
    }

    @Test
    fun adClickGuardsReturnTrigger() {
        val policy = InterstitialPolicy()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(70_000L))
        // Qualifying return #2, but the user clicked an ad 20s ago.
        policy.noteBackground(90_000L, whileAdShowing = false)
        policy.noteAdClicked(200_000L)
        assertFalse(policy.shouldShowOnForegroundReturn(220_000L))
        // #3 is skipped as an odd return, #4 is past the click guard.
        policy.noteBackground(300_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(360_000L))
        policy.noteBackground(400_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(460_000L))
    }

    @Test
    fun missingAdOnlyCostsThatSlot() {
        val policy = InterstitialPolicy()
        policy.noteBackground(0L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(60_000L))
        // Return #2 would show, but the caller had no ad loaded and skips it. #3 is skipped and
        // #4 is the next chance: the slot is consumed, not queued up.
        policy.noteBackground(200_000L, whileAdShowing = false)
        assertTrue(policy.shouldShowOnForegroundReturn(260_000L))
        policy.noteBackground(400_000L, whileAdShowing = false)
        assertFalse(policy.shouldShowOnForegroundReturn(460_000L))
    }
}
