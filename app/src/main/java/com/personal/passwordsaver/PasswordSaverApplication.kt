package com.personal.passwordsaver

import android.app.Application

class PasswordSaverApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("sqlcipher")
    }
}
