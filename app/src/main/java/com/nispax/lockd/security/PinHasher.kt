package com.nispax.lockd.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2 verifier for a Lockd PIN. The plaintext PIN is never persisted. */
object PinHasher {
    private const val SALT_BYTES = 16
    private const val HASH_BYTES = 32
    private const val ITERATIONS = 180_000
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    data class Verifier(val salt: ByteArray, val hash: ByteArray)

    fun create(pin: CharArray): Verifier {
        require(pin.size in 4..12 && pin.all { it in '0'..'9' }) {
            "PIN must contain 4–12 digits"
        }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        return Verifier(salt, derive(pin, salt))
    }

    fun verify(pin: CharArray, salt: ByteArray, expectedHash: ByteArray): Boolean {
        if (pin.size !in 4..12 || !pin.all { it in '0'..'9' }) return false
        if (salt.size != SALT_BYTES || expectedHash.size != HASH_BYTES) return false
        val actual = derive(pin, salt)
        return MessageDigest.isEqual(actual, expectedHash)
    }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, ITERATIONS, HASH_BYTES * 8)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
