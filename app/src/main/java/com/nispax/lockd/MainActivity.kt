package com.nispax.lockd

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nispax.lockd.service.UsageAccessRecoveryAlarm
import androidx.lifecycle.lifecycleScope
import com.nispax.lockd.service.UsageAccessPermission
import com.nispax.lockd.ui.MainScreen
import com.nispax.lockd.ui.theme.LockdTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: LockdViewModel by viewModels()
    private var notificationPermissionRequested = false
    private var checkedPreviousExit = false
    private var recoveryAlarmAccessGranted by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            startUsageAccessService()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        recoveryAlarmAccessGranted = UsageAccessRecoveryAlarm.canScheduleExactAlarms(this)
        setContent {
            LockdTheme {
                MainScreen(
                    viewModel = viewModel,
                    onOpenMonitoringSettings = ::openMonitoringSettings,
                    onProtectionChanged = ::onProtectionChanged,
                    onRevokeConsent = ::onRevokeConsent,
                    recoveryAlarmAccessGranted = recoveryAlarmAccessGranted,
                    onOpenRecoveryAlarmSettings = ::openRecoveryAlarmSettings
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        showPreviousUserStopNotice()
        viewModel.refreshPermissions()
        recoveryAlarmAccessGranted = UsageAccessRecoveryAlarm.canScheduleExactAlarms(this)
        if (BuildConfig.USAGE_ACCESS_BACKEND) {
            lifecycleScope.launch {
                val settings = lockdRepository.settings.first()
                if (settings.disclosureAccepted && settings.protectionEnabled &&
                    UsageAccessPermission.isReady(this@MainActivity)
                ) {
                    requestNotificationPermissionOrStart()
                } else {
                    stopUsageAccessService()
                }
            }
        }
    }

    /**
     * Android does not notify an app when Task Manager's Stop action kills it. On the next
     * user launch, use the system exit history to explain why protection had to reconnect.
     */
    private fun showPreviousUserStopNotice() {
        if (checkedPreviousExit) return
        checkedPreviousExit = true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        val activityManager = getSystemService(ActivityManager::class.java) ?: return
        val latestExit = runCatching {
            activityManager.getHistoricalProcessExitReasons(packageName, 0, 8)
                .maxByOrNull { it.timestamp }
        }.getOrNull() ?: return

        val preferences = getSharedPreferences(EXIT_HISTORY_PREFERENCES, MODE_PRIVATE)
        val lastHandledTimestamp = preferences.getLong(KEY_LAST_HANDLED_EXIT_TIMESTAMP, 0L)
        if (latestExit.timestamp <= lastHandledTimestamp) return

        preferences.edit()
            .putLong(KEY_LAST_HANDLED_EXIT_TIMESTAMP, latestExit.timestamp)
            .apply()

        if (latestExit.reason == ApplicationExitInfo.REASON_USER_REQUESTED ||
            latestExit.reason == ApplicationExitInfo.REASON_USER_STOPPED
        ) {
            Toast.makeText(
                this,
                "Android previously stopped Lockd. Check that the active Lockd notification is present before opening protected apps.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openMonitoringSettings() {
        if (!BuildConfig.USAGE_ACCESS_BACKEND) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }

        val intent = when {
            !UsageAccessPermission.hasUsageStatsAccess(this) ->
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            !UsageAccessPermission.canDrawOverlays(this) ->
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            else -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        }
        runCatching { startActivity(intent) }
            .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun openRecoveryAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val intent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }
            .onFailure { error ->
                Log.e("LockdMainActivity", "Could not open Alarms & reminders settings", error)
                Toast.makeText(
                    this,
                    "Open Settings → Special app access → Alarms & reminders → Lockd.",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun onProtectionChanged(enabled: Boolean) {
        if (!enabled) {
            // All in-app stop paths share the same Lockd authentication gate.
            startActivity(LockActivity.createStopProtectionIntent(this))
            return
        }

        if (!BuildConfig.USAGE_ACCESS_BACKEND) {
            viewModel.setProtection(true)
            return
        }
        lifecycleScope.launch {
            lockdRepository.setProtectionEnabled(true)
            if (UsageAccessPermission.isReady(this@MainActivity)) {
                requestNotificationPermissionOrStart()
            }
        }
    }

    private fun onRevokeConsent() {
        viewModel.revokeMonitoringConsent()
        if (BuildConfig.USAGE_ACCESS_BACKEND) stopUsageAccessService()
    }

    private fun requestNotificationPermissionOrStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !notificationPermissionRequested
        ) {
            notificationPermissionRequested = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startUsageAccessService()
    }

    private fun startUsageAccessService() {
        if (!BuildConfig.USAGE_ACCESS_BACKEND || !UsageAccessPermission.isReady(this)) return
        val intent = Intent().setClassName(
            this,
            "com.nispax.lockd.service.UsageAccessMonitoringService"
        )
        runCatching { ContextCompat.startForegroundService(this, intent) }
            .onFailure { error ->
                Log.e("LockdMainActivity", "Could not start Usage Access monitoring service", error)
                Toast.makeText(
                    this,
                    "Lockd could not start monitoring. Check the permissions and try again.",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun stopUsageAccessService() {
        if (!BuildConfig.USAGE_ACCESS_BACKEND) return
        UsageAccessRecoveryAlarm.cancel(this)
        val intent = Intent().setClassName(
            this,
            "com.nispax.lockd.service.UsageAccessMonitoringService"
        )
        stopService(intent)
    }

    companion object {
        private const val EXIT_HISTORY_PREFERENCES = "lockd_runtime"
        private const val KEY_LAST_HANDLED_EXIT_TIMESTAMP = "last_handled_exit_timestamp"
    }
}
