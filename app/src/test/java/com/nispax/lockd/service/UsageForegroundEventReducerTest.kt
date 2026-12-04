package com.nispax.lockd.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageForegroundEventReducerTest {
    private val reducer = UsageForegroundEventReducer(
        ownPackage = "com.nispax.lockd.usage",
        homePackages = setOf("com.motorola.launcher3"),
        transientPackages = setOf("com.android.systemui", "com.google.android.inputmethod.latin"),
        foregroundEventType = 1
    )

    @Test fun ignoresPauseEventsAndBlankPackageNames() {
        assertNull(reducer.onEvent(eventType = 2, packageName = "com.example.chat"))
        assertNull(reducer.onEvent(eventType = 1, packageName = null))
        assertNull(reducer.onEvent(eventType = 1, packageName = " "))
    }

    @Test fun foregroundEventsUseSamePackageStateReducerAsAccessibilityBackend() {
        assertEquals(
            ForegroundTracker.Result.AppChanged(null, "com.example.chat"),
            reducer.onEvent(eventType = 1, packageName = "com.example.chat")
        )
        assertEquals(
            ForegroundTracker.Result.Ignored,
            reducer.onEvent(eventType = 1, packageName = "com.android.systemui")
        )
        assertEquals(
            ForegroundTracker.Result.SameApp("com.example.chat"),
            reducer.onEvent(eventType = 1, packageName = "com.example.chat")
        )
        assertEquals(
            ForegroundTracker.Result.Home("com.example.chat"),
            reducer.onEvent(eventType = 1, packageName = "com.motorola.launcher3")
        )
    }

    @Test fun replayingRecentHistoryRestoresThePackageThatWasForegroundAtServiceRestart() {
        val recovered = UsageForegroundEventReducer(
            ownPackage = "com.nispax.lockd.usage",
            homePackages = setOf("com.motorola.launcher3"),
            transientPackages = setOf("com.android.systemui", "com.google.android.inputmethod.latin"),
            foregroundEventType = 1
        )

        // The first event is deliberately much older than the old two-second startup scan.
        assertEquals(
            ForegroundTracker.Result.AppChanged(null, "com.example.mail"),
            recovered.onEvent(eventType = 1, packageName = "com.example.mail")
        )
        assertEquals(
            ForegroundTracker.Result.Home("com.example.mail"),
            recovered.onEvent(eventType = 1, packageName = "com.motorola.launcher3")
        )
        assertEquals(
            ForegroundTracker.Result.AppChanged(null, "com.example.chat"),
            recovered.onEvent(eventType = 1, packageName = "com.example.chat")
        )
        assertEquals(
            ForegroundTracker.Result.Ignored,
            recovered.onEvent(eventType = 2, packageName = "com.example.chat")
        )
        assertEquals(
            ForegroundTracker.Result.Ignored,
            recovered.onEvent(eventType = 1, packageName = "com.android.systemui")
        )
        assertEquals(
            ForegroundTracker.Result.SameApp("com.example.chat"),
            recovered.onEvent(eventType = 1, packageName = "com.example.chat")
        )
    }

    @Test fun lockdOwnPackageEndsThePreviousProtectedAppSessionWithoutLockingLockd() {
        assertEquals(
            ForegroundTracker.Result.AppChanged(null, "com.example.chat"),
            reducer.onEvent(eventType = 1, packageName = "com.example.chat")
        )
        assertEquals(
            ForegroundTracker.Result.Home("com.example.chat"),
            reducer.onEvent(eventType = 1, packageName = "com.nispax.lockd.usage")
        )
    }
}
