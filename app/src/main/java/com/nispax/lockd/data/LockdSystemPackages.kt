package com.nispax.lockd.data

/** System control surfaces that Lockd must never intercept or offer as lock targets. */
object LockdSystemPackages {
    val excluded = setOf(
        "com.nispax.lockd",
        "com.nispax.lockd.debug",
        "com.android.settings",
        "com.android.systemui",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )
}
