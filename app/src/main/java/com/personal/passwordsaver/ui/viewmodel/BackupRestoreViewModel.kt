package com.personal.passwordsaver.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.passwordsaver.data.backup.BackupRestoreManager
import com.personal.passwordsaver.data.backup.RestoreMode
import com.personal.passwordsaver.data.security.KeyManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface BackupRestoreUiState {
    object Idle : BackupRestoreUiState
    object Working : BackupRestoreUiState
    data class Success(val message: String) : BackupRestoreUiState
    data class Error(val message: String) : BackupRestoreUiState
}

class BackupRestoreViewModel(context: Context) : ViewModel() {
    private val appContext = context.applicationContext
    private val manager = BackupRestoreManager(appContext)
    private val keyManager = KeyManager(appContext)

    private val _uiState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val uiState: StateFlow<BackupRestoreUiState> = _uiState.asStateFlow()

    fun hasPin(): Boolean = keyManager.hasPin()

    fun exportVault(uri: Uri, secret: String) {
        _uiState.value = BackupRestoreUiState.Working
        viewModelScope.launch {
            try {
                manager.exportBackup(uri, secret)
                _uiState.value = BackupRestoreUiState.Success("Backup exported successfully.")
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error(e.message ?: "Failed to export backup.")
            }
        }
    }

    fun importVault(uri: Uri, secret: String, mode: RestoreMode) {
        _uiState.value = BackupRestoreUiState.Working
        viewModelScope.launch {
            try {
                manager.importBackup(uri, secret, mode)
                _uiState.value = BackupRestoreUiState.Success("Vault restored successfully.")
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Restore failed: Invalid PIN/Recovery code or damaged file.")
            }
        }
    }

    fun resetState() {
        _uiState.value = BackupRestoreUiState.Idle
    }
}
