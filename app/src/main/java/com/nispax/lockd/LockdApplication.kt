package com.nispax.lockd

import android.app.Application
import android.content.Context
import com.nispax.lockd.data.LockdRepository

class LockdApplication : Application() {
    val repository: LockdRepository by lazy { LockdRepository(applicationContext) }
}

val Context.lockdRepository: LockdRepository
    get() = (applicationContext as LockdApplication).repository
