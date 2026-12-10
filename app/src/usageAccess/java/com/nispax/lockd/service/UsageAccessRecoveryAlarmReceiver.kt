package com.nispax.lockd.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.nispax.lockd.lockdRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class UsageAccessRecoveryAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != UsageAccessRecoveryAlarm.ACTION_RECOVER) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = appContext.lockdRepository.settings.first()
                val permissionsReady = UsageAccessPermission.isReady(appContext)
                val shouldRestore = UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                    disclosureAccepted = settings.disclosureAccepted,
                    protectionEnabled = settings.protectionEnabled,
                    monitoringPermissionsReady = permissionsReady
                )
                if (!shouldRestore || !UsageAccessRecoveryAlarm.canScheduleExactAlarms(appContext)) {
                    UsageAccessRecoveryAlarm.cancel(appContext)
                    Log.i(TAG, "Skipping delayed recovery because protection or required access is off")
                    return@launch
                }

                if (UsageAccessMonitoringService.isRunning) {
                    UsageAccessRecoveryAlarm.scheduleNext(appContext)
                    return@launch
                }

                Log.w(TAG, "Five-minute watchdog fired; restoring Usage Access protection")
                val serviceIntent = Intent(
                    appContext,
                    UsageAccessMonitoringService::class.java
                ).setAction(UsageAccessRecoveryAlarm.ACTION_RESTART_MONITOR)
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } catch (failure: Exception) {
                Log.e(TAG, "Delayed Usage Access recovery failed", failure)
                runCatching { UsageAccessRecoveryAlarm.scheduleNext(appContext) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        const val TAG = "LockdRecoveryAlarmReceiver"
    }
}
