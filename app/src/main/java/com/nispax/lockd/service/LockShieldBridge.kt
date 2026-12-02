package com.nispax.lockd.service

import java.lang.ref.WeakReference

/** Small bridge so LockActivity does not pull the Accessibility backend into other build variants. */
interface LockShieldController {
    fun hidePrivacyShield()

    /** Called when Lockd authentication closes without ending protection. */
    fun restorePrivacyShieldIfNeeded() = Unit
}

object LockShieldBridge {
    @Volatile
    private var activeController: WeakReference<LockShieldController>? = null

    fun attach(controller: LockShieldController) {
        activeController = WeakReference(controller)
    }

    fun detach(controller: LockShieldController) {
        if (activeController?.get() === controller) activeController = null
    }

    fun hide() {
        activeController?.get()?.hidePrivacyShield()
    }

    fun restoreIfNeeded() {
        activeController?.get()?.restorePrivacyShieldIfNeeded()
    }
}
