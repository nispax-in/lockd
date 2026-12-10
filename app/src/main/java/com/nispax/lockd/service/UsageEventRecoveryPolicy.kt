package com.nispax.lockd.service

/**
 * Chooses the history window used to rebuild the foreground package after a Usage Access
 * service start. Replaying history while the display is off or keyguard is showing can
 * incorrectly resurrect the last app that was used before the device was locked.
 */
internal object UsageEventRecoveryPolicy {
    const val LOOKBACK_MILLIS = 24L * 60L * 60L * 1000L

    fun initialQueryStartTime(
        now: Long,
        isStickyRecovery: Boolean,
        isInteractive: Boolean,
        isKeyguardLocked: Boolean
    ): Long {
        if (!isStickyRecovery || !isInteractive || isKeyguardLocked) return now
        return (now - LOOKBACK_MILLIS).coerceAtLeast(0L)
    }
}
