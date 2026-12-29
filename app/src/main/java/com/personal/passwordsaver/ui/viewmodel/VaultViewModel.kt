package com.personal.passwordsaver.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.repository.PasswordRepository
import com.personal.passwordsaver.data.security.DatabaseKeyException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class SortOrder(val displayName: String) {
    NAME_ASC("Name A-Z"),
    NAME_DESC("Name Z-A"),
    NEWEST("Newest"),
    UPDATED("Recently Updated"),
}

sealed interface VaultUiState {
    object Loading : VaultUiState
    data class Success(
        val entries: List<PasswordEntry>,
        val searchQuery: String = "",
        val sortOrder: SortOrder = SortOrder.NAME_ASC,
    ) : VaultUiState
    data class KeyError(val message: String) : VaultUiState
}

class VaultViewModel(
    repository: PasswordRepository,
    context: Context,
) : ViewModel() {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val savedSort = prefs.getString(KEY_SORT_ORDER, SortOrder.NAME_ASC.name) ?: SortOrder.NAME_ASC.name
    private val _sortOrder = MutableStateFlow(runCatching { SortOrder.valueOf(savedSort) }.getOrDefault(SortOrder.NAME_ASC))

    private var hasLoggedFirstList = false
    private val listLoadStartTime = System.currentTimeMillis()

    val uiState: StateFlow<VaultUiState> = combine(
        repository.getAllEntries(),
        _searchQuery,
        _sortOrder,
    ) { entries, query, sort ->
        val filtered = if (query.isBlank()) {
            entries
        } else {
            val lowerQuery = query.lowercase().trim()
            entries.filter { entry ->
                entry.title.lowercase().contains(lowerQuery) ||
                    entry.website.lowercase().contains(lowerQuery) ||
                    entry.notes.lowercase().contains(lowerQuery)
                // Never search by password
            }
        }

        val sorted = when (sort) {
            SortOrder.NAME_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOrder.NAME_DESC -> filtered.sortedByDescending { it.title.lowercase() }
            SortOrder.NEWEST -> filtered.sortedByDescending { it.createdAt }
            SortOrder.UPDATED -> filtered.sortedByDescending { it.updatedAt }
        }

        VaultUiState.Success(sorted, query, sort) as VaultUiState
    }.map { state ->
        if (state is VaultUiState.Success && !hasLoggedFirstList) {
            hasLoggedFirstList = true
            val duration = System.currentTimeMillis() - listLoadStartTime
            Log.d("PerformanceTiming", "First list load time: ${duration}ms")
        }
        state
    }.catch { e ->
        if (e is DatabaseKeyException || e.cause is DatabaseKeyException) {
            emit(VaultUiState.KeyError(e.message ?: "Database encryption key error"))
        } else {
            emit(VaultUiState.KeyError(e.message ?: "Failed to read database"))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState.Loading,
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        // Never save search text to disk (ephemeral state only)
    }

    fun onSortOrderChanged(sortOrder: SortOrder) {
        _sortOrder.value = sortOrder
        prefs.edit { putString(KEY_SORT_ORDER, sortOrder.name) }
    }

    companion object {
        private const val PREFS_NAME = "vault_prefs"
        private const val KEY_SORT_ORDER = "sort_order"
    }
}
