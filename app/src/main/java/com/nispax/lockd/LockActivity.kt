package com.nispax.lockd

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.nispax.lockd.service.AppLockAccessibilityService
import com.nispax.lockd.service.LockSession
import com.nispax.lockd.ui.LockScreen
import com.nispax.lockd.ui.theme.LockdTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LockActivity : FragmentActivity() {
    private var targetPackage: String = ""
    private var appLabel by mutableStateOf("Protected app")
    private var errorMessage by mutableStateOf<String?>(null)
    private var authenticationEpoch: Long = 0L
    private var activeBiometricPrompt: BiometricPrompt? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        if (targetPackage.isBlank()) { finish(); return }
        appLabel = resolveAppLabel(targetPackage)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(home)
                finish()
            }
        })

        setContent {
            LockdTheme {
                key(targetPackage) {
                    LockScreen(
                        appLabel = appLabel,
                        errorMessage = errorMessage,
                        biometricAvailable = biometricAvailable(),
                        onSubmitPin = ::verifyPin,
                        onBiometric = ::showBiometricPrompt
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLockAccessibilityService.hidePrivacyShield()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        authenticationEpoch++
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        errorMessage = null
        appLabel = resolveAppLabel(targetPackage)
        if (targetPackage.isBlank()) finish()
    }

    private fun resolveAppLabel(packageName: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault("Protected app")

    private fun biometricAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

    private fun biometricAvailable(): Boolean =
        BiometricManager.from(this).canAuthenticate(biometricAuthenticators()) == BiometricManager.BIOMETRIC_SUCCESS

    private fun showBiometricPrompt() {
        if (!biometricAvailable()) return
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
                        unlockTarget(promptTarget)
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
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock $appLabel")
            .setSubtitle("Verify to continue")
            .setAllowedAuthenticators(biometricAuthenticators())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            builder.setNegativeButtonText("Use Lockd PIN")
        }
        runCatching { prompt.authenticate(builder.build()) }
            .onFailure {
                if (activeBiometricPrompt === prompt) activeBiometricPrompt = null
                errorMessage = "Biometric authentication is unavailable."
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
                PinCheckResult.Success -> unlockTarget(submittedTarget)
                is PinCheckResult.Invalid -> errorMessage = if (result.retryAfterMillis > 0) {
                    "Too many attempts. Try again in ${result.retryAfterMillis / 1000}s."
                } else "Incorrect PIN."
                is PinCheckResult.LockedOut -> errorMessage =
                    "Try again in ${(result.retryAfterMillis / 1000).coerceAtLeast(1)}s."
            }
        }
    }

    private fun unlockTarget(expectedTarget: String = targetPackage) {
        if (expectedTarget.isBlank() || expectedTarget != targetPackage) return
        LockSession.unlock(expectedTarget)
        AppLockAccessibilityService.hidePrivacyShield()
        finish()
    }


    override fun onDestroy() {
        authenticationEpoch++
        activeBiometricPrompt?.cancelAuthentication()
        activeBiometricPrompt = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PACKAGE = "com.nispax.lockd.extra.PROTECTED_PACKAGE"
        fun createIntent(context: Context, packageName: String): Intent =
            Intent(context, LockActivity::class.java).putExtra(EXTRA_PACKAGE, packageName)
    }
}
