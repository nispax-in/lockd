package com.nispax.lockd

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.nispax.lockd.data.PinCheckResult
import com.nispax.lockd.service.LockShieldBridge
import com.nispax.lockd.service.LockSession
import com.nispax.lockd.ui.LockScreen
import com.nispax.lockd.ui.PinRecoveryScreen
import com.nispax.lockd.ui.theme.LockdTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LockActivity : FragmentActivity() {
    private var targetPackage: String = ""
    private var appLabel by mutableStateOf("Protected app")
    private var errorMessage by mutableStateOf<String?>(null)
    private var recoveryScreenVisible by mutableStateOf(false)
    private var recoveryWarningMessage by mutableStateOf<String?>(null)
    private var stopProtectionMode = false
    private var launchBiometricOnResume = false
    private var launchRecoveryOnResume = false
    private var authenticationEpoch: Long = 0L
    private var activeBiometricPrompt: BiometricPrompt? = null

    private val deviceCredentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                showPinRecoveryScreen(warning = null)
            } else {
                errorMessage = "Device verification was cancelled. Your Lockd PIN is unchanged."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        applyIntent(intent)
        if (targetPackage.isBlank() && !stopProtectionMode) {
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (stopProtectionMode) {
                    finish()
                } else {
                    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(home)
                    finish()
                }
            }
        })

        setContent {
            LockdTheme {
                key(targetPackage + stopProtectionMode) {
                    if (recoveryScreenVisible) {
                        PinRecoveryScreen(
                            warningMessage = recoveryWarningMessage,
                            errorMessage = errorMessage,
                            onSaveNewPin = ::saveNewPin,
                            onRemovePin = ::removeLockdPin,
                            onCancel = {
                                recoveryScreenVisible = false
                                recoveryWarningMessage = null
                                errorMessage = null
                            }
                        )
                    } else {
                        LockScreen(
                            appLabel = appLabel,
                            errorMessage = errorMessage,
                            biometricAvailable = biometricAvailable(),
                            isStopProtection = stopProtectionMode,
                            onSubmitPin = ::verifyPin,
                            onBiometric = ::showBiometricPrompt,
                            onForgotPin = ::beginPinRecovery
                        )
                    }
                }
            }
        }
    }

    private fun applyIntent(newIntent: Intent) {
        stopProtectionMode = newIntent.getBooleanExtra(EXTRA_STOP_PROTECTION, false)
        targetPackage = newIntent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        appLabel = if (stopProtectionMode) "Lockd" else resolveAppLabel(targetPackage)
        launchBiometricOnResume = newIntent.getBooleanExtra(EXTRA_START_BIOMETRIC, false)
        launchRecoveryOnResume = newIntent.getBooleanExtra(EXTRA_START_RECOVERY, false)
        recoveryScreenVisible = false
        recoveryWarningMessage = null
        errorMessage = null
    }

    override fun onResume() {
        super.onResume()
        LockShieldBridge.hide()
        consumePendingLaunchAction()
    }

    private fun consumePendingLaunchAction() {
        if (!launchBiometricOnResume && !launchRecoveryOnResume) return
        val startBiometric = launchBiometricOnResume
        val startRecovery = launchRecoveryOnResume
        launchBiometricOnResume = false
        launchRecoveryOnResume = false
        window.decorView.post {
            if (isFinishing || isDestroyed) return@post
            when {
                startRecovery -> beginPinRecovery()
                startBiometric -> showBiometricPrompt()
            }
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations && recoveryScreenVisible) {
            recoveryScreenVisible = false
            recoveryWarningMessage = null
            errorMessage = "Recovery was closed. Verify again to continue."
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authenticationEpoch++
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        applyIntent(intent)
        if (targetPackage.isBlank() && !stopProtectionMode) {
            finish()
            return
        }
        consumePendingLaunchAction()
    }

    private fun resolveAppLabel(packageName: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault("Protected app")

    private fun biometricAuthenticators(): Int = BiometricManager.Authenticators.BIOMETRIC_STRONG

    private fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(biometricAuthenticators()) ==
            BiometricManager.BIOMETRIC_SUCCESS

    private fun showBiometricPrompt() {
        if (!biometricAvailable()) {
            errorMessage = "No enrolled strong biometric is available. Use your Lockd PIN."
            return
        }
        activeBiometricPrompt?.cancelAuthentication()
        val promptTarget = targetPackage
        val promptEpoch = authenticationEpoch
        lateinit var prompt: BiometricPrompt
        prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                    if (promptEpoch == authenticationEpoch && promptTarget == targetPackage) {
                        completeAuthentication(promptTarget)
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                    if (promptEpoch == authenticationEpoch &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        errorMessage = errString.toString()
                    }
                }
            }
        )
        activeBiometricPrompt = prompt
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (stopProtectionMode) "Confirm to stop protection" else "Unlock $appLabel")
            .setSubtitle("Verify with your enrolled biometric")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Use Lockd PIN")
            .build()
        runCatching { prompt.authenticate(info) }
            .onFailure {
                if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                errorMessage = "Biometric authentication is unavailable. Use your Lockd PIN."
            }
    }

    private fun beginPinRecovery() {
        val keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguard.isDeviceSecure) {
            showPinRecoveryScreen(
                warning = "This device has no secure screen lock. Anyone with physical access to it can reset or remove your Lockd PIN."
            )
            return
        }

        errorMessage = null
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            showDeviceCredentialPrompt()
        } else {
            @Suppress("DEPRECATION")
            val confirmationIntent = keyguard.createConfirmDeviceCredentialIntent(
                "Recover Lockd",
                "Confirm your device screen lock to reset or remove your Lockd PIN."
            )
            if (confirmationIntent == null) {
                errorMessage = "Android could not open device-lock verification. Your Lockd PIN is unchanged."
                return
            }
            runCatching { deviceCredentialLauncher.launch(confirmationIntent) }
                .onFailure {
                    errorMessage = "Android could not start device-lock verification. Your Lockd PIN is unchanged."
                }
        }
    }

    private fun showDeviceCredentialPrompt() {
        val promptEpoch = authenticationEpoch
        lateinit var prompt: BiometricPrompt
        prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                    if (promptEpoch == authenticationEpoch) showPinRecoveryScreen(warning = null)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                    if (promptEpoch == authenticationEpoch) {
                        errorMessage = "Device verification was cancelled or failed. Your Lockd PIN is unchanged."
                    }
                }
            }
        )
        activeBiometricPrompt = prompt
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verify your device lock")
            .setSubtitle("Confirm your phone's PIN, pattern or password to recover Lockd.")
            .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        runCatching { prompt.authenticate(info) }
            .onFailure {
                if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                errorMessage = "Android could not start device-lock verification. Your Lockd PIN is unchanged."
            }
    }

    private fun showPinRecoveryScreen(warning: String?) {
        recoveryWarningMessage = warning
        errorMessage = null
        recoveryScreenVisible = true
    }

    private fun saveNewPin(pin: String) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { lockdRepository.setPin(pin.toCharArray()) }
                recoveryScreenVisible = false
                recoveryWarningMessage = null
                errorMessage = null
                Toast.makeText(
                    this@LockActivity,
                    "Lockd PIN reset. Enter your new PIN to continue.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {
                errorMessage = "Could not save the new Lockd PIN. Try again."
            }
        }
    }

    private fun removeLockdPin() {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    lockdRepository.removePinAndDisableProtection()
                }
                LockSession.clear()
                LockShieldBridge.hide()
                stopUsageAccessServiceIfNeeded()
                finish()
            } catch (_: Exception) {
                errorMessage = "Could not remove the Lockd PIN. Your existing credential is unchanged."
            }
        }
    }

    private fun verifyPin(pin: String) {
        val submittedTarget = targetPackage
        val submittedEpoch = authenticationEpoch
        lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    lockdRepository.verifyPin(pin.toCharArray())
                }
            } catch (failure: Exception) {
                errorMessage = "Could not verify PIN. Try again."
                return@launch
            }
            if (submittedEpoch != authenticationEpoch || submittedTarget != targetPackage) return@launch
            when (result) {
                PinCheckResult.Success -> completeAuthentication(submittedTarget)
                is PinCheckResult.Invalid -> errorMessage = if (result.retryAfterMillis > 0) {
                    "Too many attempts. Try again in ${result.retryAfterMillis / 1000}s."
                } else "Incorrect PIN."
                is PinCheckResult.LockedOut -> errorMessage =
                    "Try again in ${(result.retryAfterMillis / 1000).coerceAtLeast(1)}s."
            }
        }
    }

    private fun completeAuthentication(expectedTarget: String = targetPackage) {
        if (stopProtectionMode) {
            stopProtection()
        } else {
            unlockTarget(expectedTarget)
        }
    }

    private fun stopProtection() {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    lockdRepository.setProtectionEnabled(false)
                }
                LockSession.clear()
                LockShieldBridge.hide()
                stopUsageAccessServiceIfNeeded()
                finish()
            } catch (_: Exception) {
                errorMessage = "Could not stop protection. It is still active."
            }
        }
    }

    private fun stopUsageAccessServiceIfNeeded() {
        if (!BuildConfig.USAGE_ACCESS_BACKEND) return
        stopService(
            Intent().setClassName(
                this,
                "com.nispax.lockd.service.UsageAccessMonitoringService"
            )
        )
    }

    private fun unlockTarget(expectedTarget: String = targetPackage) {
        if (expectedTarget.isBlank() || expectedTarget != targetPackage) return
        LockSession.unlock(expectedTarget)
        LockShieldBridge.hide()
        finish()
    }

    override fun onDestroy() {
        authenticationEpoch++
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        if (isFinishing && !isChangingConfigurations) {
            LockShieldBridge.restoreIfNeeded()
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PACKAGE = "com.nispax.lockd.extra.PROTECTED_PACKAGE"
        private const val EXTRA_STOP_PROTECTION = "com.nispax.lockd.extra.STOP_PROTECTION"
        private const val EXTRA_START_BIOMETRIC = "com.nispax.lockd.extra.START_BIOMETRIC"
        private const val EXTRA_START_RECOVERY = "com.nispax.lockd.extra.START_RECOVERY"

        fun createIntent(
            context: Context,
            packageName: String,
            startWithBiometric: Boolean = false,
            startRecovery: Boolean = false
        ): Intent = Intent(context, LockActivity::class.java)
            .putExtra(EXTRA_PACKAGE, packageName)
            .putExtra(EXTRA_START_BIOMETRIC, startWithBiometric)
            .putExtra(EXTRA_START_RECOVERY, startRecovery)

        fun createStopProtectionIntent(context: Context): Intent =
            Intent(context, LockActivity::class.java)
                .putExtra(EXTRA_STOP_PROTECTION, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
