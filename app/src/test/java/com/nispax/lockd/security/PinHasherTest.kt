package com.nispax.lockd.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test fun verifierAcceptsCorrectPinAndRejectsWrongPin() {
        val verifier = PinHasher.create("735194".toCharArray())
        assertTrue(PinHasher.verify("735194".toCharArray(), verifier.salt, verifier.hash))
        assertFalse(PinHasher.verify("735195".toCharArray(), verifier.salt, verifier.hash))
    }

    @Test fun eachPinUsesAnIndependentSalt() {
        val first = PinHasher.create("735194".toCharArray())
        val second = PinHasher.create("735194".toCharArray())
        assertFalse(first.salt.contentEquals(second.salt))
        assertFalse(first.hash.contentEquals(second.hash))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTooShortPin() { PinHasher.create("123".toCharArray()) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonNumericPin() { PinHasher.create("12a456".toCharArray()) }
}
