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

/** Restarts only user-enabled protection after device boot or package replacement. */
class LockdBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val action = intent.action
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val settings = appContext.lockdRepository.settings.first()
                if (!settings.disclosureAccepted || !settings.protectionEnabled ||
                    !UsageAccessPermission.isReady(appContext)
                ) return@launch

                ContextCompat.startForegroundService(
                    appContext,
                    Intent(appContext, UsageAccessMonitoringService::class.java)
                )
                Log.i(TAG, "Restored enabled protection after $action")
            } catch (failure: Exception) {
                Log.e(TAG, "Could not restore protection after $action", failure)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object { const val TAG = "LockdBootReceiver" }
}
