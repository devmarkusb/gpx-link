package org.cismypa.gpxlink

/**
 * Decides when a full-screen interstitial may be shown.
 *
 * Full-screen ads pay far more than the banner, but they interrupt the user, so this policy
 * makes them rare and predictable. There are two triggers and one shared spacing rule:
 *
 *  - **Foreground return** (see [noteBackground] / [shouldShowOnForegroundReturn]): only after the
 *    app has been in the background for at least [MIN_BACKGROUND_MS], and then only every second
 *    such return. Never on a cold start, never when returning from an interstitial overlay, and
 *    never when returning from an external UI we launched ourselves (file picker, purchase flow).
 *  - **User action** (see [shouldShowOnAction]): e.g. before opening the GPX file picker, and only
 *    after [ACTIONS_PER_INTERSTITIAL] user actions since the last shown interstitial.
 *  - **Shared spacing**: at most one interstitial per [MIN_GAP_MS] across both triggers, and none
 *    within [AD_CLICK_GUARD_MS] after the user clicked an ad (returning from an ad click must not
 *    land on an interstitial).
 *
 * All times are `SystemClock.elapsedRealtime()`-based (monotonic, not wall-clock). State is
 * in-memory only: after process death the app behaves like a cold start, which is the more
 * conservative direction.
 */
class InterstitialPolicy(
    private val minGapMs: Long = MIN_GAP_MS,
    private val minBackgroundMs: Long = MIN_BACKGROUND_MS,
    private val adClickGuardMs: Long = AD_CLICK_GUARD_MS,
) {
    private var lastShownAtMs: Long? = null
    private var lastAdClickAtMs: Long? = null
    private var backgroundSinceMs: Long? = null
    private var backgroundWasAdOverlay = false
    private var externalUiOpen = false
    private var qualifyingReturns = 0
    private var actionsSinceLastInterstitial = 0

    /** The user clicked a banner ad; a full screen ad must not greet them when they come back. */
    fun noteAdClicked(nowMs: Long) {
        lastAdClickAtMs = nowMs
    }

    /** An interstitial was actually shown at [nowMs]; starts the shared spacing window. */
    fun noteInterstitialShown(nowMs: Long) {
        lastShownAtMs = nowMs
        actionsSinceLastInterstitial = 0
    }

    /** The user initiated an action which may be eligible for an interstitial. */
    fun noteAction() {
        actionsSinceLastInterstitial =
            (actionsSinceLastInterstitial + 1).coerceAtMost(ACTIONS_PER_INTERSTITIAL)
    }

    /** The app is handing the screen to an external UI (file picker, purchase flow). */
    fun noteExternalUiOpened() {
        externalUiOpen = true
    }

    /**
     * The activity stopped at [nowMs]. [whileAdShowing] must be true when the stop is the
     * interstitial overlay itself, so the return from that overlay is not counted as a return.
     */
    fun noteBackground(nowMs: Long, whileAdShowing: Boolean) {
        backgroundSinceMs = nowMs
        backgroundWasAdOverlay = whileAdShowing
    }

    /**
     * True when the app is returning to the foreground and a return interstitial may be shown now.
     * Call exactly once per [android.app.Activity.onStart]; a "yes" is consumed either way, so a
     * missing ad only costs this slot, never the next one.
     */
    fun shouldShowOnForegroundReturn(nowMs: Long): Boolean {
        val sinceMs = backgroundSinceMs ?: return false
        backgroundSinceMs = null
        val fromAdOverlay = backgroundWasAdOverlay
        backgroundWasAdOverlay = false
        val fromExternalUi = externalUiOpen
        externalUiOpen = false
        if (fromAdOverlay || fromExternalUi) return false
        if (nowMs - sinceMs < minBackgroundMs) return false
        qualifyingReturns += 1
        if (qualifyingReturns % 2 != 0) return false
        return spacingOk(nowMs)
    }

    /** True when a user-action interstitial (e.g. before the file picker) may be shown now. */
    fun shouldShowOnAction(nowMs: Long): Boolean =
        actionsSinceLastInterstitial >= ACTIONS_PER_INTERSTITIAL && spacingOk(nowMs)

    private fun spacingOk(nowMs: Long): Boolean {
        val shownAtMs = lastShownAtMs
        if (shownAtMs != null && nowMs - shownAtMs < minGapMs) return false
        val clickedAtMs = lastAdClickAtMs
        return clickedAtMs == null || nowMs - clickedAtMs >= adClickGuardMs
    }

    companion object {
        /** At most one interstitial per this interval, whichever trigger asks for it. */
        const val MIN_GAP_MS = 90_000L

        /** At most one action-triggered interstitial per this many user actions. */
        const val ACTIONS_PER_INTERSTITIAL = 2

        /** A foreground return only counts after this long in the background. */
        const val MIN_BACKGROUND_MS = 60_000L

        /** No interstitial within this interval after the user clicked an ad. */
        const val AD_CLICK_GUARD_MS = 60_000L
    }
}
