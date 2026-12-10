package com.nispax.lockd.service

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageEventRecoveryStateTest {
    @Test fun replayKeepsOnlyTheLatestForegroundPackage() {
        val state = UsageEventRecoveryState()
        state.apply(ForegroundTracker.Result.AppChanged(null, "com.example.mail"))
        state.apply(ForegroundTracker.Result.AppChanged("com.example.mail", "com.example.chat"))
        assertEquals("com.example.chat", state.foregroundPackage)
    }

    @Test fun returningHomeClearsTheRecoveredForegroundPackage() {
        val state = UsageEventRecoveryState()
        state.apply(ForegroundTracker.Result.AppChanged(null, "com.example.chat"))
        state.apply(ForegroundTracker.Result.Home("com.example.chat"))
        assertEquals(null, state.foregroundPackage)
    }

    @Test fun ignoredSystemEventsDoNotChangeTheRecoveredForegroundPackage() {
        val state = UsageEventRecoveryState()
        state.apply(ForegroundTracker.Result.AppChanged(null, "com.example.chat"))
        state.apply(ForegroundTracker.Result.Ignored)
        assertEquals("com.example.chat", state.foregroundPackage)
    }
}
