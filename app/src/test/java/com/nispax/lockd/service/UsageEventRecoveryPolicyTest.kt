package com.nispax.lockd.service

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageEventRecoveryPolicyTest {
    @Test fun replaysEnoughHistoryToRecoverLongRunningForegroundApps() {
        val now = 1_800_000_000_000L

        assertEquals(
            now - UsageEventRecoveryPolicy.LOOKBACK_MILLIS,
            UsageEventRecoveryPolicy.initialQueryStartTime(
                now = now,
                isStickyRecovery = true,
                isInteractive = true,
                isKeyguardLocked = false
            )
        )
    }

    @Test fun doesNotReplayHistoryForAnOrdinaryServiceStart() {
        val now = 1_800_000_000_000L
        assertEquals(now, UsageEventRecoveryPolicy.initialQueryStartTime(
            now = now, isStickyRecovery = false, isInteractive = true, isKeyguardLocked = false
        ))
    }

    @Test fun doesNotReplayStaleForegroundHistoryWhileScreenIsOff() {
        val now = 1_800_000_000_000L

        assertEquals(
            now,
            UsageEventRecoveryPolicy.initialQueryStartTime(
                now = now,
                isStickyRecovery = true,
                isInteractive = false,
                isKeyguardLocked = false
            )
        )
    }

    @Test fun doesNotReplayStaleForegroundHistoryWhileKeyguardIsShowing() {
        val now = 1_800_000_000_000L

        assertEquals(
            now,
            UsageEventRecoveryPolicy.initialQueryStartTime(
                now = now,
                isStickyRecovery = true,
                isInteractive = true,
                isKeyguardLocked = true
            )
        )
    }

    @Test fun clampsHistoryStartAtUnixEpoch() {
        assertEquals(
            0L,
            UsageEventRecoveryPolicy.initialQueryStartTime(
                now = 100L,
                isStickyRecovery = true,
                isInteractive = true,
                isKeyguardLocked = false
            )
        )
    }
}
