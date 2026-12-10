package com.nispax.lockd.service

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.content.res.ColorStateList
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.InputFilter
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.biometric.BiometricManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.nispax.lockd.LockActivity
import com.nispax.lockd.MainActivity
import com.nispax.lockd.R
import com.nispax.lockd.data.LockdSystemPackages
import com.nispax.lockd.data.PinCheckResult
import com.nispax.lockd.lockdRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first

/**
 * Usage Access prototype. Polls only app foreground-transition events; it never reads screen
 * text, accessibility nodes, notifications or input contents.
 */
class UsageAccessMonitoringService : Service(), LockShieldController {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var settingsJob: Job? = null
    private var pollingJob: Job? = null
    @Volatile private var monitoringEnabled = false
    private lateinit var windowManager: WindowManager
    private var shield: View? = null
    private var shieldPackage: String? = null
    @Volatile private var activePackage: String? = null
    @Volatile private var authenticationEpoch = 0L
    private var lastQueriedUntil = 0L
    @Volatile private var eventReducer: UsageForegroundEventReducer? = null

    private val usageStatsManager by lazy {
        getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    }

    private val homePackages: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(home, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
    }

    private val transientPackages: Set<String> by lazy {
        buildSet {
            addAll(LockdSystemPackages.excluded)
            val inputMethods = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            addAll(inputMethods.enabledInputMethodList.map { it.packageName })
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                LockSession.clear()
                activePackage = null
                eventReducer?.reset()
                authenticationEpoch++
                serviceScope.launch {
                    lockdRepository.clearAllBackgroundGracePeriods()
                    withContext(Dispatchers.Main) { removeShield() }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        LockShieldBridge.attach(this)
        createNotificationChannel()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY restarts have no original Intent. Rebuild foreground state from UsageEvents
        // and invalidate process-local authentication/grace state before monitoring resumes.
        val isAlarmRecovery = intent?.action == UsageAccessRecoveryAlarm.ACTION_RESTART_MONITOR
        val shouldRecoverForegroundState = intent == null || isAlarmRecovery
        if (shouldRecoverForegroundState) {
            Log.i(TAG, if (isAlarmRecovery) {
                "Restoring protection after the delayed recovery alarm"
            } else {
                "Restoring protection after a system-initiated service restart"
            })
            LockSession.clear()
            activePackage = null
            eventReducer?.reset()
        }

        // Stop actions are handled by LockActivity and require Lockd authentication.
        // A legacy notification PendingIntent may still target this service after an update;
        // it falls through to refresh the notification instead of bypassing authentication.

        if (!UsageAccessPermission.isReady(this)) {
            UsageAccessRecoveryAlarm.cancel(this)
            stopSelf()
            return START_NOT_STICKY
        }

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), serviceType)

        // Arm one one-shot watchdog while the user-enabled monitoring service is active.
        // The receiver re-arms it only after rechecking consent, protection and permissions.
        serviceScope.launch {
            val settings = lockdRepository.settings.first()
            if (UsageAccessRecoveryAlarmPolicy.shouldRestoreProtection(
                    disclosureAccepted = settings.disclosureAccepted,
                    protectionEnabled = settings.protectionEnabled,
                    monitoringPermissionsReady = UsageAccessPermission.isReady(this@UsageAccessMonitoringService)
                )
            ) {
                if (!UsageAccessRecoveryAlarm.scheduleNext(this@UsageAccessMonitoringService)) {
                    Log.w(TAG, "Delayed restart is unavailable; grant Alarms & reminders access")
                }
            } else {
                UsageAccessRecoveryAlarm.cancel(this@UsageAccessMonitoringService)
            }
        }

        if (settingsJob == null) {
            settingsJob = serviceScope.launch {
                lockdRepository.settings.collect { settings ->
                    val enabled = settings.disclosureAccepted && settings.protectionEnabled
                    monitoringEnabled = enabled
                    if (enabled && UsageAccessPermission.isReady(this@UsageAccessMonitoringService)) {
                        if (!UsageAccessRecoveryAlarm.scheduleNext(this@UsageAccessMonitoringService)) {
                            Log.w(TAG, "Delayed restart is unavailable; exact-alarm access is not granted")
                        }
                    } else {
                        UsageAccessRecoveryAlarm.cancel(this@UsageAccessMonitoringService)
                    }
                    if (!enabled) {
                        lockdRepository.clearAllBackgroundGracePeriods()
                        LockSession.clear()
                        withContext(Dispatchers.Main) { removeShield() }
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }

        if (pollingJob == null) {
            val now = System.currentTimeMillis()
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            lastQueriedUntil = UsageEventRecoveryPolicy.initialQueryStartTime(
                now = now,
                shouldRecoverForegroundState = shouldRecoverForegroundState,
                isInteractive = powerManager.isInteractive,
                isKeyguardLocked = keyguardManager.isKeyguardLocked
            )
            pollingJob = serviceScope.launch {
                // A fresh monitoring session must never inherit a previous background grace
                // window, whether Android restarted the service or the user re-enabled it.
                lockdRepository.clearAllBackgroundGracePeriods()
                var recoveringForegroundState = shouldRecoverForegroundState
                while (isActive) {
                    if (monitoringEnabled) {
                        if (!UsageAccessPermission.isReady(this@UsageAccessMonitoringService)) {
                            Log.w(TAG, "Usage or overlay access was revoked; stopping protection")
                            lockdRepository.clearAllBackgroundGracePeriods()
                            UsageAccessRecoveryAlarm.cancel(this@UsageAccessMonitoringService)
                            stopSelf()
                            break
                        }
                        try {
                            val recoveryQueryCompleted = pollUsageEvents(
                                recoverForegroundState = recoveringForegroundState
                            )
                            if (recoveryQueryCompleted) recoveringForegroundState = false
                        } catch (error: SecurityException) {
                            Log.e(TAG, "Usage event access failed; stopping protection", error)
                            UsageAccessRecoveryAlarm.cancel(this@UsageAccessMonitoringService)
                            stopSelf()
                            break
                        } catch (error: RuntimeException) {
                            Log.e(TAG, "Usage event query failed", error)
                        }
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
        return START_STICKY
    }

    private suspend fun pollUsageEvents(recoverForegroundState: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        val begin = lastQueriedUntil
        if (now <= begin) return false
        val events = usageStatsManager.queryEvents(begin, now) ?: return false
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            UsageEvents.Event.MOVE_TO_FOREGROUND
        }
        val reducer = getOrCreateReducer(foregroundType)
        val recoveryState = if (recoverForegroundState) UsageEventRecoveryState() else null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val transition = reducer.onEvent(event.eventType, event.packageName) ?: continue
            if (recoveryState != null) recoveryState.apply(transition) else processTransition(transition)
        }
        lastQueriedUntil = now
        // Rebuild history silently and evaluate only the final foreground package.
        if (recoveryState != null) {
            activePackage = recoveryState.foregroundPackage
            processForegroundPackage(activePackage)
        }
        return true
    }

    private fun getOrCreateReducer(foregroundType: Int): UsageForegroundEventReducer {
        return eventReducer ?: synchronized(this) {
            eventReducer ?: UsageForegroundEventReducer(
                ownPackage = packageName,
                homePackages = homePackages,
                transientPackages = transientPackages,
                foregroundEventType = foregroundType
            ).also { eventReducer = it }
        }
    }

    private suspend fun processTransition(transition: ForegroundTracker.Result) {
        when (transition) {
            ForegroundTracker.Result.Ignored -> return
            is ForegroundTracker.Result.Home -> {
                backgroundPackageIfUnlocked(transition.previousPackage)
                activePackage = null
                withContext(Dispatchers.Main) { removeShield() }
                return
            }
            is ForegroundTracker.Result.AppChanged -> {
                backgroundPackageIfUnlocked(transition.previousPackage)
                activePackage = transition.currentPackage
            }
            is ForegroundTracker.Result.SameApp -> activePackage = transition.packageName
        }

        processForegroundPackage(activePackage)
    }

    private suspend fun processForegroundPackage(packageName: String?) {
        val target = packageName
        if (target == null) {
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        if (!lockdRepository.isLocked(target)) {
            lockdRepository.clearBackgroundGracePeriod(target)
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        if (LockSession.isUnlocked(target)) {
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        if (lockdRepository.consumeBackgroundGracePeriod(target)) {
            LockSession.unlock(target)
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        withContext(Dispatchers.Main) { showShield(target) }
    }

    private suspend fun backgroundPackageIfUnlocked(packageName: String?) {
        if (packageName.isNullOrBlank()) return
        if (LockSession.isUnlocked(packageName) && lockdRepository.isLocked(packageName)) {
            lockdRepository.recordAppBackgrounded(packageName)
        }
        LockSession.clear(packageName)
    }

    private fun showShield(targetPackage: String) {
        if (shield != null && shieldPackage == targetPackage) return
        removeShield()
        activePackage = targetPackage
        authenticationEpoch++
        val epoch = authenticationEpoch
        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(targetPackage, 0)).toString()
        }.getOrDefault("protected app")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(8, 9, 11))
            setPadding(dp(28), dp(28), dp(28), dp(28))
            isFocusableInTouchMode = true
        }
        val brand = TextView(this).apply {
            text = "LOCKD"
            setTextColor(Color.WHITE)
            textSize = 12f
            letterSpacing = 0.32f
            gravity = Gravity.CENTER
        }
        val heading = TextView(this).apply {
            text = "${appLabel} is locked"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
        }
        val subtitle = TextView(this).apply {
            text = "Enter your Lockd PIN to continue"
            setTextColor(Color.LTGRAY)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(24))
        }
        val pinInput = EditText(this).apply {
            hint = "Lockd PIN"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            textSize = 18f
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(12))
            isSingleLine = true
            backgroundTintList = ColorStateList.valueOf(Color.GRAY)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        val error = TextView(this).apply {
            setTextColor(Color.rgb(225, 139, 139))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        val unlock = Button(this).apply {
            text = "UNLOCK"
            isAllCaps = false
        }
        val useBiometrics = TextView(this).apply {
            text = "Use biometrics"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
            setOnClickListener { openLockActivity(targetPackage, startWithBiometric = true) }
        }
        val forgotPin = TextView(this).apply {
            text = "Forgot PIN?"
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
            setOnClickListener { openLockActivity(targetPackage, startRecovery = true) }
        }
        val goHome = Button(this).apply {
            text = "Go to Home"
            isAllCaps = false
        }

        root.addView(brand, LinearLayout.LayoutParams(-1, -2))
        root.addView(heading, LinearLayout.LayoutParams(-1, -2))
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2))
        root.addView(pinInput, LinearLayout.LayoutParams(-1, dp(58)))
        root.addView(error, LinearLayout.LayoutParams(-1, -2))
        root.addView(unlock, LinearLayout.LayoutParams(-1, dp(52)))
        if (BiometricManager.from(this).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            ) == BiometricManager.BIOMETRIC_SUCCESS
        ) {
            root.addView(useBiometrics, LinearLayout.LayoutParams(-1, dp(48)))
        }
        root.addView(forgotPin, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(goHome, LinearLayout.LayoutParams(-1, dp(48)))

        unlock.setOnClickListener {
            val enteredPin = pinInput.text?.toString().orEmpty()
            val target = activePackage ?: return@setOnClickListener
            if (enteredPin.length !in 4..12) {
                error.text = "Enter your 4–12 digit Lockd PIN."
                return@setOnClickListener
            }
            unlock.isEnabled = false
            serviceScope.launch {
                val result = try {
                    lockdRepository.verifyPin(enteredPin.toCharArray())
                } catch (failure: Exception) {
                    Log.e(TAG, "PIN verification failed", failure)
                    null
                }
                withContext(Dispatchers.Main) {
                    if (epoch != authenticationEpoch || target != activePackage || shield == null) {
                        return@withContext
                    }
                    when (result) {
                        PinCheckResult.Success -> {
                            LockSession.unlock(target)
                            removeShield()
                        }
                        is PinCheckResult.Invalid -> {
                            error.text = if (result.retryAfterMillis > 0) {
                                "Too many attempts. Wait ${result.retryAfterMillis / 1000}s."
                            } else {
                                "Incorrect PIN."
                            }
                            pinInput.text?.clear()
                            unlock.isEnabled = true
                        }
                        is PinCheckResult.LockedOut -> {
                            error.text = "Try again in ${(result.retryAfterMillis / 1000).coerceAtLeast(1)}s."
                            pinInput.text?.clear()
                            unlock.isEnabled = true
                        }
                        null -> {
                            error.text = "Could not verify PIN. Try again."
                            unlock.isEnabled = true
                        }
                    }
                }
            }
        }
        goHome.setOnClickListener {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(home) }
        }

        val params = WindowManager.LayoutParams(
            -1,
            -1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        try {
            windowManager.addView(root, params)
            shield = root
            shieldPackage = targetPackage
            root.requestFocus()
        } catch (failure: WindowManager.BadTokenException) {
            Log.e(TAG, "Could not add lock shield", failure)
            shield = null
            shieldPackage = null
        } catch (failure: SecurityException) {
            Log.e(TAG, "Overlay access is unavailable", failure)
            shield = null
            shieldPackage = null
        }
    }

    private fun openLockActivity(
        targetPackage: String,
        startWithBiometric: Boolean = false,
        startRecovery: Boolean = false
    ) {
        if (targetPackage.isBlank() || targetPackage != activePackage) return
        removeShield()
        val intent = LockActivity.createIntent(
            this,
            targetPackage,
            startWithBiometric = startWithBiometric,
            startRecovery = startRecovery
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure { failure ->
                Log.e(TAG, "Could not open Lockd authentication screen", failure)
                showShield(targetPackage)
            }
    }

    private fun removeShield() {
        shield?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: IllegalArgumentException) {
            } catch (_: WindowManager.BadTokenException) {
            }
        }
        shield = null
        shieldPackage = null
        authenticationEpoch++
    }

    override fun hidePrivacyShield() = removeShield()

    override fun restorePrivacyShieldIfNeeded() {
        serviceScope.launch {
            val target = activePackage ?: return@launch
            if (!lockdRepository.isLocked(target) || LockSession.isUnlocked(target)) return@launch
            withContext(Dispatchers.Main) {
                if (target == activePackage && shield == null) showShield(target)
            }
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lockd protection",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows when Lockd is actively protecting selected apps."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_lockd)
        .setContentTitle("Lockd protection is active")
        .setContentText("Monitoring selected apps on this device")
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            R.drawable.ic_lockd,
            "Stop protection",
            PendingIntent.getActivity(
                this,
                1,
                LockActivity.createStopProtectionIntent(this),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Keep user-enabled protection running when the app's UI task is swiped away.
    }

    override fun onDestroy() {
        isRunning = false
        monitoringEnabled = false
        removeShield()
        settingsJob?.cancel()
        pollingJob?.cancel()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
        }
        LockSession.clear()
        LockShieldBridge.detach(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        private const val TAG = "LockdUsageAccess"
        private const val CHANNEL_ID = "lockd_protection"
        private const val NOTIFICATION_ID = 8102
        private const val POLL_INTERVAL_MS = 350L
    }
}
