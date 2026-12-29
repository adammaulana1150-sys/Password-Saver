package com.personal.passwordsaver

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.personal.passwordsaver.ui.navigation.AppNavigation
import com.personal.passwordsaver.ui.theme.PasswordSaverTheme
import com.personal.passwordsaver.ui.viewmodel.PinViewModel

class MainActivity : ComponentActivity() {

    private lateinit var pinViewModel: PinViewModel
    private var stopTimestamp: Long = 0L
    var isFilePickerActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        enableEdgeToEdge()
        pinViewModel = PinViewModel(applicationContext)

        setContent {
            PasswordSaverTheme {
                AppNavigation(pinViewModel = pinViewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isFilePickerActive) {
            stopTimestamp = SystemClock.elapsedRealtime()
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFilePickerActive) {
            isFilePickerActive = false
            stopTimestamp = 0L
            return
        }

        if (stopTimestamp > 0L && pinViewModel.hasPin()) {
            val elapsedSec = (SystemClock.elapsedRealtime() - stopTimestamp) / 1000L
            val timeoutMinutes = pinViewModel.autoLockTimeoutMinutes.value
            val timeoutSec = when (timeoutMinutes) {
                0 -> 0L // Immediately
                30 -> 30L // 30 seconds
                1 -> 60L // 1 minute
                5 -> 300L // 5 minutes
                else -> 60L
            }

            if (timeoutMinutes == 0 || elapsedSec >= timeoutSec) {
                pinViewModel.lockApp()
            }
        }
        stopTimestamp = 0L
    }
}
