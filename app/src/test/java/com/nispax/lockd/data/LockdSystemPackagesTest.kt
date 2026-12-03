package com.nispax.lockd.data

import org.junit.Assert.assertTrue
import org.junit.Test

class LockdSystemPackagesTest {
    @Test fun systemControlSurfacesAreNeverLockTargets() {
        assertTrue("com.android.settings" in LockdSystemPackages.excluded)
        assertTrue("com.android.systemui" in LockdSystemPackages.excluded)
        assertTrue("com.android.packageinstaller" in LockdSystemPackages.excluded)
        assertTrue("com.google.android.permissioncontroller" in LockdSystemPackages.excluded)
    }

    @Test fun allLockdInstallVariantsAreNeverLockTargets() {
        assertTrue("com.nispax.lockd" in LockdSystemPackages.excluded)
        assertTrue("com.nispax.lockd.debug" in LockdSystemPackages.excluded)
        assertTrue("com.nispax.lockd.usage" in LockdSystemPackages.excluded)
    }
}
