package com.nispax.lockd.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log

/**
 * Keeps one five-minute recovery alarm armed while Usage Access protection is enabled.
 * The explicit AlarmManager PendingIntent survives Android's Task Manager Stop action.
 */
object UsageAccessRecoveryAlarm {
    const val ACTION_RECOVER = "com.nispax.lockd.action.RECOVER_USAGE_ACCESS"
    const val ACTION_RESTART_MONITOR = "com.nispax.lockd.action.RESTART_MONITOR_FROM_ALARM"

    private const val TAG = "LockdRecoveryAlarm"
    private const val REQUEST_CODE = 8103
    private const val RECEIVER_CLASS =
        "com.nispax.lockd.service.UsageAccessRecoveryAlarmReceiver"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    /**
     * Sets a non-repeating exact alarm. The receiver re-arms it while protection is enabled.
     * ELAPSED_REALTIME means clock/time-zone changes cannot shift the five-minute interval.
     * It does not wake a sleeping device; Doze/OEM power management can defer its delivery.
     */
    fun scheduleNext(context: Context): Boolean {
        if (!canScheduleExactAlarms(context)) return false
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return try {
            manager.setExact(
                AlarmManager.ELAPSED_REALTIME,
                UsageAccessRecoveryAlarmPolicy.nextTriggerAt(SystemClock.elapsedRealtime()),
                pendingIntent(context)
            )
            true
        } catch (failure: SecurityException) {
            Log.w(TAG, "Exact-alarm access is unavailable; delayed recovery is disabled", failure)
            false
        } catch (failure: RuntimeException) {
            Log.e(TAG, "Could not schedule the recovery alarm", failure)
            false
        }
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { manager.cancel(pendingIntent(context)) }
            .onFailure { Log.w(TAG, "Could not cancel the recovery alarm", it) }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(ACTION_RECOVER).setClassName(context, RECEIVER_CLASS)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
