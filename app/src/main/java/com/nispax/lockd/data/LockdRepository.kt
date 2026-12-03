package com.nispax.lockd.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nispax.lockd.security.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lockdDataStore by preferencesDataStore(name = "lockd_settings")

private object Keys {
    val lockedPackages = stringSetPreferencesKey("locked_packages")
    val pinSalt = stringPreferencesKey("pin_salt")
    val pinHash = stringPreferencesKey("pin_hash")
    val failedAttempts = intPreferencesKey("failed_attempts")
    val lockoutUntil = longPreferencesKey("lockout_until")
    val disclosureAccepted = booleanPreferencesKey("accessibility_disclosure_accepted")
    val protectionEnabled = booleanPreferencesKey("protection_enabled")
    val relockTimeoutMillis = longPreferencesKey("relock_timeout_ms")
    val backgroundedPackages = stringSetPreferencesKey("backgrounded_package_grace")
}

data class LockdSettings(
    val lockedPackages: Set<String> = emptySet(),
    val hasPin: Boolean = false,
    val disclosureAccepted: Boolean = false,
    val protectionEnabled: Boolean = true,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long = 0L,
    val relockTimeoutMillis: Long = RelockTimeouts.DEFAULT_MILLIS
)

sealed interface PinCheckResult {
    data object Success : PinCheckResult
    data class Invalid(val retryAfterMillis: Long) : PinCheckResult
    data class LockedOut(val retryAfterMillis: Long) : PinCheckResult
}

class LockdRepository(private val context: Context) {
    private val store: DataStore<Preferences> = context.lockdDataStore

    val settings: Flow<LockdSettings> = store.data.map { p ->
        LockdSettings(
            lockedPackages = p[Keys.lockedPackages].orEmpty(),
            hasPin = p[Keys.pinSalt] != null && p[Keys.pinHash] != null,
            disclosureAccepted = p[Keys.disclosureAccepted] ?: false,
            protectionEnabled = p[Keys.protectionEnabled] ?: true,
            failedAttempts = p[Keys.failedAttempts] ?: 0,
            lockoutUntilMillis = p[Keys.lockoutUntil] ?: 0L,
            relockTimeoutMillis = p[Keys.relockTimeoutMillis] ?: RelockTimeouts.DEFAULT_MILLIS
        )
    }

    suspend fun setPin(pin: CharArray) {
        try {
            val verifier = PinHasher.create(pin)
            store.edit { p ->
                p[Keys.pinSalt] = encode(verifier.salt)
                p[Keys.pinHash] = encode(verifier.hash)
                p[Keys.failedAttempts] = 0
                p[Keys.lockoutUntil] = 0L
            }
        } finally { pin.fill('\u0000') }
    }

    suspend fun verifyPin(pin: CharArray, nowMillis: Long = System.currentTimeMillis()): PinCheckResult {
        var result: PinCheckResult = PinCheckResult.Invalid(0L)
        try {
            store.edit { p ->
                val until = p[Keys.lockoutUntil] ?: 0L
                if (nowMillis < until) {
                    result = PinCheckResult.LockedOut(until - nowMillis)
                    return@edit
                }
                val salt = decodeOrNull(p[Keys.pinSalt])
                val hash = decodeOrNull(p[Keys.pinHash])
                if (salt == null || hash == null) {
                    result = PinCheckResult.Invalid(0L)
                    return@edit
                }
                if (PinHasher.verify(pin, salt, hash)) {
                    p[Keys.failedAttempts] = 0
                    p[Keys.lockoutUntil] = 0L
                    result = PinCheckResult.Success
                } else {
                    val attempts = (p[Keys.failedAttempts] ?: 0) + 1
                    val delayMs = if (attempts < 5) 0L else {
                        val exponent = (attempts - 5).coerceAtMost(7)
                        (30_000L * (1L shl exponent)).coerceAtMost(60L * 60L * 1000L)
                    }
                    p[Keys.failedAttempts] = attempts
                    p[Keys.lockoutUntil] = if (delayMs > 0) nowMillis + delayMs else 0L
                    result = PinCheckResult.Invalid(delayMs)
                }
            }
        } finally { pin.fill('\u0000') }
        return result
    }

    suspend fun setLocked(packageName: String, locked: Boolean) {
        if (packageName.isBlank() || packageName in LockdSystemPackages.excluded || packageName == context.packageName) return
        store.edit { p ->
            val updated = p[Keys.lockedPackages].orEmpty().toMutableSet()
            val backgrounded = p[Keys.backgroundedPackages].orEmpty().toMutableSet()
            if (locked) {
                updated.add(packageName)
            } else {
                updated.remove(packageName)
                backgrounded.removeAll { it.startsWith("$packageName|") }
            }
            p[Keys.lockedPackages] = updated
            p[Keys.backgroundedPackages] = backgrounded
        }
    }

    suspend fun isLocked(packageName: String): Boolean {
        if (packageName.isBlank() || packageName in LockdSystemPackages.excluded || packageName == context.packageName) return false
        val p = store.data.first()
        return (p[Keys.disclosureAccepted] == true) &&
            (p[Keys.protectionEnabled] ?: true) &&
            packageName in (p[Keys.lockedPackages] ?: emptySet()) &&
            p[Keys.pinHash] != null && p[Keys.pinSalt] != null
    }

    suspend fun setRelockTimeoutMillis(timeoutMillis: Long) {
        val safeTimeout = timeoutMillis.takeIf(RelockTimeouts.SUPPORTED_MILLIS::contains)
            ?: RelockTimeouts.DEFAULT_MILLIS
        store.edit { p ->
            p[Keys.relockTimeoutMillis] = safeTimeout
            // A policy change invalidates pending grace windows instead of extending one silently.
            p[Keys.backgroundedPackages] = emptySet()
        }
    }

    /** Record the time a previously authenticated protected app left the foreground. */
    suspend fun recordAppBackgrounded(packageName: String) {
        if (packageName.isBlank() || packageName == context.packageName) return
        val bootCount = currentBootCount()
        if (bootCount < 0) return // Fail closed if Android cannot provide a boot marker.
        val elapsed = SystemClock.elapsedRealtime()
        store.edit { p ->
            val records = p[Keys.backgroundedPackages].orEmpty().toMutableSet()
            records.removeAll { it.startsWith("$packageName|") }
            records.add("$packageName|$bootCount|$elapsed")
            p[Keys.backgroundedPackages] = records
        }
    }

    /**
     * Consumes one package's pending grace record. It is valid only on the same boot and
     * strictly before the configured timeout; wall-clock changes cannot extend the window.
     */
    suspend fun consumeBackgroundGracePeriod(packageName: String): Boolean {
        if (packageName.isBlank() || packageName == context.packageName) return false
        val nowElapsed = SystemClock.elapsedRealtime()
        val bootCount = currentBootCount()
        var allowed = false
        store.edit { p ->
            val records = p[Keys.backgroundedPackages].orEmpty().toMutableSet()
            val record = records.firstOrNull { it.startsWith("$packageName|") }
            records.removeAll { it.startsWith("$packageName|") }
            p[Keys.backgroundedPackages] = records

            val parts = record?.split('|', limit = 3).orEmpty()
            val recordedBoot = parts.getOrNull(1)?.toIntOrNull() ?: -1
            val backgroundedAt = parts.getOrNull(2)?.toLongOrNull() ?: -1L
            val timeout = p[Keys.relockTimeoutMillis] ?: RelockTimeouts.DEFAULT_MILLIS
            allowed = RelockGracePolicy.isWithinWindow(
                backgroundedAtElapsed = backgroundedAt,
                nowElapsed = nowElapsed,
                recordedBootCount = recordedBoot,
                currentBootCount = bootCount,
                timeoutMillis = timeout
            )
        }
        return allowed
    }

    suspend fun clearBackgroundGracePeriod(packageName: String) {
        if (packageName.isBlank()) return
        store.edit { p ->
            val records = p[Keys.backgroundedPackages].orEmpty()
                .filterNot { it.startsWith("$packageName|") }
                .toSet()
            p[Keys.backgroundedPackages] = records
        }
    }

    suspend fun clearAllBackgroundGracePeriods() {
        store.edit { it[Keys.backgroundedPackages] = emptySet() }
    }

    suspend fun setDisclosureAccepted(accepted: Boolean) {
        store.edit { p ->
            p[Keys.disclosureAccepted] = accepted
            if (!accepted) p[Keys.backgroundedPackages] = emptySet()
        }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        store.edit { p ->
            p[Keys.protectionEnabled] = enabled
            if (!enabled) p[Keys.backgroundedPackages] = emptySet()
        }
    }

    /** Removes only the Lockd credential and disables protection; the protected-app list is retained. */
    suspend fun removePinAndDisableProtection() {
        store.edit { p ->
            p.remove(Keys.pinSalt)
            p.remove(Keys.pinHash)
            p[Keys.failedAttempts] = 0
            p[Keys.lockoutUntil] = 0L
            p[Keys.protectionEnabled] = false
            p[Keys.backgroundedPackages] = emptySet()
        }
    }

    suspend fun revokeMonitoringConsent() {
        store.edit { p ->
            p[Keys.protectionEnabled] = false
            p[Keys.disclosureAccepted] = false
            p[Keys.backgroundedPackages] = emptySet()
        }
    }

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decodeOrNull(value: String?): ByteArray? = try {
        value?.let { Base64.decode(it, Base64.NO_WRAP) }
    } catch (_: IllegalArgumentException) { null }
}

