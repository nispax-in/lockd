package com.nispax.lockd.service

/** One protected-app session. Leaving the app or turning the screen off clears it. */
object LockSession {
    @Volatile private var unlockedPackage: String? = null
    fun unlock(packageName: String) { unlockedPackage = packageName }
    fun isUnlocked(packageName: String): Boolean = unlockedPackage == packageName
    fun clear(packageName: String? = null) {
        if (packageName == null || unlockedPackage == packageName) unlockedPackage = null
    }
}
