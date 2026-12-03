package com.nispax.lockd.data

/** System control surfaces and Lockd variants that must never be offered as lock targets. */
object LockdSystemPackages {
    val excluded = setOf(
        "com.nispax.lockd",
        "com.nispax.lockd.debug",
        "com.nispax.lockd.usage",
        "com.android.settings",
        "com.android.systemui",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )
}
