package com.nispax.lockd.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.content.res.ColorStateList
import android.view.inputmethod.InputMethodManager
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nispax.lockd.LockActivity
import com.nispax.lockd.data.PinCheckResult
import com.nispax.lockd.data.LockdSettings
import com.nispax.lockd.data.LockdSystemPackages
import com.nispax.lockd.lockdRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/** Reads package identifiers only. Window text and accessibility node trees are never requested. */
class AppLockAccessibilityService : AccessibilityService(), LockShieldController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val packageEvents = Channel<String>(capacity = Channel.UNLIMITED)
    private lateinit var windowManager: WindowManager
    private var shield: View? = null
    private var shieldPackage: String? = null
    @Volatile private var lastQueuedPackage: String? = null
    @Volatile private var activePackageForRetry: String? = null
    @Volatile private var authenticationEpoch: Long = 0L
    @Volatile private var monitoringEnabled: Boolean = false
    private val foregroundTracker by lazy { ForegroundTracker(packageName) }
    private val homePackages: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(home, 0).mapNotNull { it.activityInfo?.packageName }.toSet()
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
                foregroundTracker.reset()
                lastQueuedPackage = null
                authenticationEpoch++
                scope.launch { lockdRepository.clearAllBackgroundGracePeriods() }
                removeShield()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        LockShieldBridge.attach(this)
        ContextCompat.registerReceiver(
            this, screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        scope.launch {
            lockdRepository.settings
                .catch { error ->
                    Log.e(TAG, "Could not read monitoring consent; failing closed", error)
                    emit(LockdSettings(protectionEnabled = false))
                }
                .collect { settings ->
                    monitoringEnabled = settings.disclosureAccepted && settings.protectionEnabled
                    if (!monitoringEnabled) {
                        LockSession.clear()
                        lockdRepository.clearAllBackgroundGracePeriods()
                        foregroundTracker.reset()
                        lastQueuedPackage = null
                        withContext(Dispatchers.Main) { removeShield() }
                    }
                }
        }
        scope.launch {
            for (packageName in packageEvents) {
                try {
                    processPackageEvent(packageName)
                } catch (error: Exception) {
                    Log.e(TAG, "Could not process app transition", error)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!monitoringEnabled) return
        event ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString()?.takeIf(String::isNotBlank) ?: return
        if (packageName != lastQueuedPackage) {
            lastQueuedPackage = packageName
            packageEvents.trySend(packageName)
        }
    }

    private suspend fun processPackageEvent(packageName: String) {
        if (!monitoringEnabled) return
        when (val transition = foregroundTracker.observe(packageName, homePackages, transientPackages)) {
            ForegroundTracker.Result.Ignored -> return
            is ForegroundTracker.Result.Home -> {
                backgroundPackageIfUnlocked(transition.previousPackage)
                withContext(Dispatchers.Main) { removeShield() }
                return
            }
            is ForegroundTracker.Result.AppChanged -> backgroundPackageIfUnlocked(transition.previousPackage)
            is ForegroundTracker.Result.SameApp -> Unit
        }

        if (!lockdRepository.isLocked(packageName)) {
            lockdRepository.clearBackgroundGracePeriod(packageName)
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        if (LockSession.isUnlocked(packageName)) {
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        if (lockdRepository.consumeBackgroundGracePeriod(packageName)) {
            LockSession.unlock(packageName)
            withContext(Dispatchers.Main) { removeShield() }
            return
        }
        withContext(Dispatchers.Main) {
            showShield(packageName)
            launchLockActivity(packageName)
        }
    }

    private suspend fun backgroundPackageIfUnlocked(packageName: String?) {
        if (packageName.isNullOrBlank()) return
        if (LockSession.isUnlocked(packageName) && lockdRepository.isLocked(packageName)) {
            lockdRepository.recordAppBackgrounded(packageName)
        }
        LockSession.clear(packageName)
    }

    private fun showShield(packageName: String) {
        if (shield != null && shieldPackage == packageName) return
        if (shield != null) removeShield()
        activePackageForRetry = packageName
        authenticationEpoch++
        val appLabel = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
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
            text = "$appLabel is locked"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
        }
        val subtitle = TextView(this).apply {
            text = "Authenticate to continue"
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
        val biometric = TextView(this).apply {
            text = "Use biometrics / device screen lock"
            setTextColor(Color.LTGRAY)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(16))
            isClickable = true
            isFocusable = true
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
        root.addView(biometric, LinearLayout.LayoutParams(-1, -2))
        root.addView(goHome, LinearLayout.LayoutParams(-1, dp(48)))

        unlock.setOnClickListener {
            val enteredPin = pinInput.text?.toString().orEmpty()
            val target = activePackageForRetry ?: return@setOnClickListener
            val verificationEpoch = authenticationEpoch
            if (enteredPin.length !in 4..12) {
                error.text = "Enter your 4–12 digit Lockd PIN."
                return@setOnClickListener
            }
            unlock.isEnabled = false
            scope.launch {
                val result = try {
                    lockdRepository.verifyPin(enteredPin.toCharArray())
                } catch (failure: Exception) {
                    Log.e(TAG, "PIN verification failed", failure)
                    null
                }
                withContext(Dispatchers.Main) {
                    if (verificationEpoch != authenticationEpoch || activePackageForRetry != target || shield == null) {
                        return@withContext
                    }
                    when (result) {
                        PinCheckResult.Success -> {
                            LockSession.unlock(target)
                            removeShield()
                        }
                        is PinCheckResult.Invalid -> {
                            error.text = if (result.retryAfterMillis > 0) "Too many attempts. Wait ${result.retryAfterMillis / 1000}s." else "Incorrect PIN."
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
        biometric.setOnClickListener {
            activePackageForRetry?.let(::launchLockActivity)
        }
        goHome.setOnClickListener { performGlobalAction(GLOBAL_ACTION_HOME) }

        val params = WindowManager.LayoutParams(
            -1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.OPAQUE
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        try {
            windowManager.addView(root, params)
            shield = root
            shieldPackage = packageName
            root.requestFocus()
        } catch (_: WindowManager.BadTokenException) {
            shield = null
        } catch (_: SecurityException) {
            shield = null
        }
    }

    override fun hidePrivacyShield() = removeShield()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun removeShield() {
        if (!::windowManager.isInitialized) return
        shield?.let { view ->
            try { windowManager.removeView(view) } catch (_: IllegalArgumentException) { }
        }
        shield = null
        shieldPackage = null
        activePackageForRetry = null
        authenticationEpoch++
    }

    private fun launchLockActivity(packageName: String) {
        activePackageForRetry = packageName
        val intent = LockActivity.createIntent(this, packageName).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }
        try { startActivity(intent) } catch (_: RuntimeException) {
            // Keep the shield visible. Tapping it retries the transition.
        }
    }

    override fun onInterrupt() {
        LockSession.clear()
        scope.launch { lockdRepository.clearAllBackgroundGracePeriods() }
        foregroundTracker.reset()
        lastQueuedPackage = null
        authenticationEpoch++
        removeShield()
    }

    override fun onDestroy() {
        try { unregisterReceiver(screenReceiver) } catch (_: IllegalArgumentException) { }
        removeShield()
        scope.launch { lockdRepository.clearAllBackgroundGracePeriods() }
        foregroundTracker.reset()
        lastQueuedPackage = null
        authenticationEpoch++
        packageEvents.close()
        scope.cancel()
        monitoringEnabled = false
        LockShieldBridge.detach(this)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LockdAppLockService"
    }
}
