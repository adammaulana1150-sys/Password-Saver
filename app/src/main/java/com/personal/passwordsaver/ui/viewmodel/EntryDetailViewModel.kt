package com.personal.passwordsaver.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.repository.PasswordRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class EntryDetailViewModel(
    private val repository: PasswordRepository,
    val entryId: Long
) : ViewModel() {

    val entryFlow: StateFlow<PasswordEntry?> = repository.getEntryById(entryId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    fun deleteEntry(entry: PasswordEntry, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.deleteEntry(entry)
            onSuccess()
        }
    }
}
