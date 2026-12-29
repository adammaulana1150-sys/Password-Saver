package com.personal.passwordsaver.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.repository.PasswordRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AddEditViewModel(
    private val repository: PasswordRepository,
    private val initialEntryId: Long?
) : ViewModel() {

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    private val _website = MutableStateFlow("")
    val website: StateFlow<String> = _website.asStateFlow()

    private val _notes = MutableStateFlow("")
    val notes: StateFlow<String> = _notes.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _titleError = MutableStateFlow<String?>(null)
    val titleError: StateFlow<String?> = _titleError.asStateFlow()

    private var existingEntry: PasswordEntry? = null

    init {
        if (initialEntryId != null && initialEntryId > 0) {
            viewModelScope.launch {
                val entry = repository.getEntryByIdOnce(initialEntryId)
                if (entry != null) {
                    existingEntry = entry
                    _title.value = entry.title
                    _website.value = entry.website
                    _notes.value = entry.notes
                    _password.value = entry.password
                }
            }
        }
    }

    fun onTitleChanged(value: String) {
        _title.value = value
        if (value.isNotBlank()) {
            _titleError.value = null
        }
    }

    fun onWebsiteChanged(value: String) {
        _website.value = value
    }

    fun onNotesChanged(value: String) {
        _notes.value = value
    }

    fun onPasswordChanged(value: String) {
        _password.value = value
    }

    fun saveEntry(onSuccess: () -> Unit) {
        val trimmedTitle = _title.value.trim()
        if (trimmedTitle.isEmpty()) {
            _titleError.value = "Title is required"
            return
        }

        viewModelScope.launch {
            val currentTime = System.currentTimeMillis()
            if (existingEntry != null) {
                val updated = existingEntry!!.copy(
                    title = trimmedTitle,
                    website = _website.value.trim(),
                    notes = _notes.value.trim(),
                    password = _password.value,
                    updatedAt = currentTime
                )
                repository.updateEntry(updated)
            } else {
                val newEntry = PasswordEntry(
                    title = trimmedTitle,
                    website = _website.value.trim(),
                    notes = _notes.value.trim(),
                    password = _password.value,
                    createdAt = currentTime,
                    updatedAt = currentTime
                )
                repository.insertEntry(newEntry)
            }
            onSuccess()
        }
    }
}
