package com.nispax.lockd.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAccessRecoveryAlarmPolicyTest {
    @Test fun schedulesTheNextRecoveryCheckFiveMinutesLater() {
        assertEquals(
            420_000L,
            UsageAccessRecoveryAlarmPolicy.nextTriggerAt(120_000L)
        )
    }

    @Test fun recoveryRequiresConsentProtectionAndBothMonitoringPermissions() {
        assertTrue(
            UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                disclosureAccepted = true,
                protectionEnabled = true,
                monitoringPermissionsReady = true
            )
        )
        assertFalse(
            UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                disclosureAccepted = false,
                protectionEnabled = true,
                monitoringPermissionsReady = true
            )
        )
        assertFalse(
            UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                disclosureAccepted = true,
                protectionEnabled = false,
                monitoringPermissionsReady = true
            )
        )
        assertFalse(
            UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                disclosureAccepted = true,
                protectionEnabled = true,
                monitoringPermissionsReady = false
            )
        )
    }
}
