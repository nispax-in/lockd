package com.nispax.lockd.service

/** Keeps only the final foreground package while replaying history after a sticky restart. */
internal class UsageEventRecoveryState {
    var foregroundPackage: String? = null
        private set

    fun apply(transition: ForegroundTracker.Result) {
        when (transition) {
            ForegroundTracker.Result.Ignored -> Unit
            is ForegroundTracker.Result.Home -> foregroundPackage = null
            is ForegroundTracker.Result.AppChanged -> foregroundPackage = transition.currentPackage
            is ForegroundTracker.Result.SameApp -> foregroundPackage = transition.packageName
        }
    }
}
