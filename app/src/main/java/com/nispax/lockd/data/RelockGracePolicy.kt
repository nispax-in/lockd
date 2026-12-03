package com.nispax.lockd.data

/**
 * Pure timeout policy. Android elapsedRealtime is monotonic within one boot; the boot marker
 * prevents a value persisted before reboot from being interpreted as a current-session time.
 */
object RelockGracePolicy {
    fun isWithinWindow(
        backgroundedAtElapsed: Long,
        nowElapsed: Long,
        recordedBootCount: Int,
        currentBootCount: Int,
        timeoutMillis: Long
    ): Boolean {
        if (timeoutMillis <= 0L || currentBootCount < 0) return false
        if (recordedBootCount != currentBootCount) return false
        if (backgroundedAtElapsed < 0L || nowElapsed < backgroundedAtElapsed) return false
        return nowElapsed - backgroundedAtElapsed < timeoutMillis
    }
}

object RelockTimeouts {
    const val IMMEDIATELY = 0L
    const val FIFTEEN_SECONDS = 15_000L
    const val THIRTY_SECONDS = 30_000L
    const val DEFAULT_MILLIS = 60_000L
    const val TWO_MINUTES = 120_000L
    const val FIVE_MINUTES = 300_000L
    const val TEN_MINUTES = 600_000L

    val SUPPORTED_MILLIS = setOf(
        IMMEDIATELY,
        FIFTEEN_SECONDS,
        THIRTY_SECONDS,
        DEFAULT_MILLIS,
        TWO_MINUTES,
        FIVE_MINUTES,
        TEN_MINUTES
    )
}
