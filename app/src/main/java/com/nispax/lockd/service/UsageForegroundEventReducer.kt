package com.nispax.lockd.service

/**
 * Converts the foreground-transition subset of UsageEvents into the same package-state
 * transitions used by the Accessibility backend. Background/pause events are deliberately
 * ignored; transient system surfaces do not clear an app's temporary unlock session.
 */
class UsageForegroundEventReducer(
    ownPackage: String,
    private val homePackages: Set<String>,
    private val transientPackages: Set<String>,
    private val foregroundEventType: Int
) {
    private val tracker = ForegroundTracker(ownPackage)

    fun onEvent(eventType: Int, packageName: String?): ForegroundTracker.Result? {
        if (eventType != foregroundEventType) return null
        val validPackage = packageName?.takeIf(String::isNotBlank) ?: return null
        return tracker.observe(validPackage, homePackages, transientPackages)
    }

    fun reset(): String? = tracker.reset()
}
