package com.nispax.lockd.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundTrackerTest {
    private val homes = setOf("com.android.launcher3")
    private val transients = setOf("com.android.systemui", "com.android.inputmethod.latin")

    @Test fun ignoresTransientWindowChangesWithoutLosingForegroundState() {
        val tracker = ForegroundTracker("com.nispax.lockd")
        assertEquals(ForegroundTracker.Result.AppChanged(null, "com.chat"), tracker.observe("com.chat", homes, transients))
        assertEquals(ForegroundTracker.Result.Ignored, tracker.observe("com.android.systemui", homes, transients))
        assertEquals(ForegroundTracker.Result.SameApp("com.chat"), tracker.observe("com.chat", homes, transients))
    }

    @Test fun homeTransitionEndsTemporaryUnlockSessionBoundary() {
        val tracker = ForegroundTracker("com.nispax.lockd")
        tracker.observe("com.chat", homes, transients)
        assertEquals(ForegroundTracker.Result.Home("com.chat"), tracker.observe("com.android.launcher3", homes, transients))
        assertEquals(ForegroundTracker.Result.AppChanged(null, "com.mail"), tracker.observe("com.mail", homes, transients))
    }

    @Test fun activitySwitchReportsPreviousPackageExactlyOnce() {
        val tracker = ForegroundTracker("com.nispax.lockd")
        tracker.observe("com.chat", homes, transients)
        assertEquals(ForegroundTracker.Result.AppChanged("com.chat", "com.mail"), tracker.observe("com.mail", homes, transients))
        assertEquals(ForegroundTracker.Result.SameApp("com.mail"), tracker.observe("com.mail", homes, transients))
    }

    @Test fun openingLockdEndsThePreviousAppForegroundSession() {
        val tracker = ForegroundTracker("com.nispax.lockd")
        tracker.observe("com.chat", homes, transients)
        assertEquals(ForegroundTracker.Result.Home("com.chat"), tracker.observe("com.nispax.lockd", homes, transients))
        assertEquals(ForegroundTracker.Result.AppChanged(null, "com.chat"), tracker.observe("com.chat", homes, transients))
    }
}
