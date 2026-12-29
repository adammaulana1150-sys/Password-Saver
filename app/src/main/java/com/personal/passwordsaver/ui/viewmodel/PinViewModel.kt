package com.personal.passwordsaver.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.passwordsaver.data.db.AppDatabase
import com.personal.passwordsaver.data.security.KeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface LockState {
    object Unlocked : LockState
    object Locked : LockState
}

class PinViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val keyManager = KeyManager(appContext)

    private val _lockState = MutableStateFlow<LockState>(
        if (keyManager.hasPin()) LockState.Locked else LockState.Unlocked
    )
    val lockState: StateFlow<LockState> = _lockState.asStateFlow()

    private val _enteredPin = MutableStateFlow("")
    val enteredPin: StateFlow<String> = _enteredPin.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _lockoutRemainingMs = MutableStateFlow(keyManager.getRemainingLockoutMillis())
    val lockoutRemainingMs: StateFlow<Long> = _lockoutRemainingMs.asStateFlow()

    private val _autoLockTimeoutMinutes = MutableStateFlow(
        appContext.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
            .getInt("autolock_timeout", 1)
    )
    val autoLockTimeoutMinutes: StateFlow<Int> = _autoLockTimeoutMinutes.asStateFlow()

    private var lockoutTimerJob: Job? = null

    init {
        checkLockoutTimer()
    }

    fun hasPin(): Boolean = keyManager.hasPin()
    fun hasRecoveryCode(): Boolean = keyManager.hasRecoveryCode()
    fun generateRecoveryCode(): String = keyManager.generateRecoveryCode()

    fun onDigitEntered(digit: Char) {
        if (_lockoutRemainingMs.value > 0 || _isLoading.value) return
        if (_enteredPin.value.length < 32) {
            _enteredPin.value += digit
            _errorMessage.value = null
        }
    }

    fun onDeletePressed() {
        if (_isLoading.value) return
        if (_enteredPin.value.isNotEmpty()) {
            _enteredPin.value = _enteredPin.value.dropLast(1)
            _errorMessage.value = null
        }
    }

    fun unlockApp() {
        val pin = _enteredPin.value
        if (pin.length < 8) {
            _errorMessage.value = "PIN must be at least 8 digits"
            return
        }

        _isLoading.value = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    keyManager.getOrCreateDatabaseKey(pin)
                }
                keyManager.resetFailedAttempts()
                _enteredPin.value = ""
                _errorMessage.value = null
                _lockoutRemainingMs.value = 0L
                _lockState.value = LockState.Unlocked
            } catch (_: Exception) {
                keyManager.recordFailedAttempt()
                val remaining = keyManager.getRemainingLockoutMillis()
                _lockoutRemainingMs.value = remaining
                _enteredPin.value = ""
                if (remaining > 0) {
                    _errorMessage.value = "Too many incorrect attempts. Locked for ${remaining / 1000}s."
                    startLockoutCountdown()
                } else {
                    _errorMessage.value = "Incorrect PIN. Please try again."
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun unlockWithRecoveryCode(recoveryCode: String, newPin: String, onResult: (Boolean) -> Unit) {
        if (_lockoutRemainingMs.value > 0 || _isLoading.value) return
        _isLoading.value = true
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    keyManager.resetPinWithRecoveryCode(recoveryCode, newPin)
                    keyManager.resetFailedAttempts()
                    true
                } catch (_: Exception) {
                    keyManager.recordFailedAttempt()
                    false
                }
            }

            _isLoading.value = false
            if (success) {
                _enteredPin.value = ""
                _errorMessage.value = null
                _lockoutRemainingMs.value = 0L
                _lockState.value = LockState.Unlocked
                onResult(true)
            } else {
                val remaining = keyManager.getRemainingLockoutMillis()
                _lockoutRemainingMs.value = remaining
                if (remaining > 0) {
                    _errorMessage.value = "Too many failed attempts. Locked for ${remaining / 1000}s."
                    startLockoutCountdown()
                } else {
                    _errorMessage.value = "Incorrect recovery code."
                }
                onResult(false)
            }
        }
    }

    fun lockApp() {
        if (keyManager.hasPin()) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    AppDatabase.getInstance(appContext, keyManager).close()
                } catch (_: Exception) {}
                keyManager.clearCachedKey()
            }
            _lockState.value = LockState.Locked
            _enteredPin.value = ""
            _errorMessage.value = null
        }
    }

    fun setAutoLockTimeout(minutes: Int) {
        _autoLockTimeoutMinutes.value = minutes
        appContext.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("autolock_timeout", minutes)
            .apply()
    }

    private fun checkLockoutTimer() {
        val remaining = keyManager.getRemainingLockoutMillis()
        _lockoutRemainingMs.value = remaining
        if (remaining > 0) {
            startLockoutCountdown()
        }
    }

    private fun startLockoutCountdown() {
        lockoutTimerJob?.cancel()
        lockoutTimerJob = viewModelScope.launch {
            while (true) {
                val remaining = keyManager.getRemainingLockoutMillis()
                _lockoutRemainingMs.value = remaining
                if (remaining <= 0) {
                    _errorMessage.value = null
                    break
                }
                delay(1000L)
            }
        }
    }

    suspend fun createOrChangePin(currentPin: String?, newPin: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                keyManager.createOrChangePin(currentPin, newPin)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun turnOffAppLock(pin: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                keyManager.turnOffAppLock(pin)
                _lockState.value = LockState.Unlocked
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun createOrUpdateRecoveryCode(pin: String, recoveryCode: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                keyManager.createOrUpdateRecoveryCode(pin, recoveryCode)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun verifyCurrentPin(pin: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                keyManager.getOrCreateDatabaseKey(pin)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
