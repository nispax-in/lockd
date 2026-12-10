package com.nispax.lockd.service

internal object UsageAccessRecoveryAlarmPolicy {
    const val RECOVERY_INTERVAL_MILLIS = 5 * 60 * 1000L

    fun nextTriggerAt(nowElapsedRealtime: Long): Long =
        nowElapsedRealtime + RECOVERY_INTERVAL_MILLIS

    fun shouldRestoreProtection(
        disclosureAccepted: Boolean,
        protectionEnabled: Boolean,
        monitoringPermissionsReady: Boolean
    ): Boolean = disclosureAccepted && protectionEnabled && monitoringPermissionsReady
}
