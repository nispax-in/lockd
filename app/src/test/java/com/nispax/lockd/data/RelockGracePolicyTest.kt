package com.nispax.lockd.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelockGracePolicyTest {
    @Test fun allowsReturnStrictlyInsideConfiguredWindow() {
        assertTrue(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 10_000L,
                nowElapsed = 69_999L,
                recordedBootCount = 42,
                currentBootCount = 42,
                timeoutMillis = RelockTimeouts.DEFAULT_MILLIS
            )
        )
    }

    @Test fun expiresAtTheExactTimeoutBoundary() {
        assertFalse(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 10_000L,
                nowElapsed = 70_000L,
                recordedBootCount = 42,
                currentBootCount = 42,
                timeoutMillis = RelockTimeouts.DEFAULT_MILLIS
            )
        )
    }

    @Test fun immediateLockNeverGrantsGrace() {
        assertFalse(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 10_000L,
                nowElapsed = 10_001L,
                recordedBootCount = 42,
                currentBootCount = 42,
                timeoutMillis = RelockTimeouts.IMMEDIATELY
            )
        )
    }

    @Test fun aRebootInvalidatesTheSavedGraceRecord() {
        assertFalse(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 10_000L,
                nowElapsed = 10_001L,
                recordedBootCount = 42,
                currentBootCount = 43,
                timeoutMillis = RelockTimeouts.DEFAULT_MILLIS
            )
        )
    }

    @Test fun invalidOrRegressedMonotonicTimesFailClosed() {
        assertFalse(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 20_000L,
                nowElapsed = 10_000L,
                recordedBootCount = 42,
                currentBootCount = 42,
                timeoutMillis = RelockTimeouts.DEFAULT_MILLIS
            )
        )
        assertFalse(
            RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = 10_000L,
                nowElapsed = 10_001L,
                recordedBootCount = 42,
                currentBootCount = -1,
                timeoutMillis = RelockTimeouts.DEFAULT_MILLIS
            )
        )
    }
}