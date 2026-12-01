package com.nispax.lockd.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSessionTest {
    @Test fun unlockIsScopedToOnePackage() {
        LockSession.clear()
        LockSession.unlock("com.example.chat")
        assertTrue(LockSession.isUnlocked("com.example.chat"))
        assertFalse(LockSession.isUnlocked("com.example.mail"))
        LockSession.clear("com.example.mail")
        assertTrue(LockSession.isUnlocked("com.example.chat"))
        LockSession.clear("com.example.chat")
        assertFalse(LockSession.isUnlocked("com.example.chat"))
    }
}
