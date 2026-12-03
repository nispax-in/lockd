package com.nispax.lockd.service

/** Pure state reducer for noisy Android window transition events. */
class ForegroundTracker(private val ownPackage: String) {
    private var lastRealPackage: String? = null

    sealed interface Result {
        data object Ignored : Result
        data class Home(val previousPackage: String?) : Result
        data class AppChanged(val previousPackage: String?, val currentPackage: String) : Result
        data class SameApp(val packageName: String) : Result
    }

    @Synchronized fun observe(packageName: String, homePackages: Set<String>, transientPackages: Set<String>): Result {
        if (packageName == ownPackage || packageName in homePackages) {
            val previous = lastRealPackage
            lastRealPackage = null
            return Result.Home(previous)
        }
        if (packageName in transientPackages) return Result.Ignored
        val previous = lastRealPackage
        if (previous == packageName) return Result.SameApp(packageName)
        lastRealPackage = packageName
        return Result.AppChanged(previous, packageName)
    }

    @Synchronized fun reset(): String? {
        val previous = lastRealPackage
        lastRealPackage = null
        return previous
    }
}
