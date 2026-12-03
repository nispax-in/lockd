package com.nispax.lockd

import android.Manifest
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
import androidx.lifecycle.lifecycleScope
import com.nispax.lockd.service.UsageAccessPermission
import com.nispax.lockd.ui.MainScreen
import com.nispax.lockd.ui.theme.LockdTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: LockdViewModel by viewModels()
    private var notificationPermissionRequested = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            startUsageAccessService()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LockdTheme {
                MainScreen(
                    viewModel = viewModel,
                    onOpenMonitoringSettings = ::openMonitoringSettings,
                    onProtectionChanged = ::onProtectionChanged,
                    onRevokeConsent = ::onRevokeConsent
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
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
        val intent = Intent().setClassName(
            this,
            "com.nispax.lockd.service.UsageAccessMonitoringService"
        )
        stopService(intent)
    }
}
