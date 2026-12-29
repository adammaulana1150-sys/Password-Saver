package com.personal.passwordsaver.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.personal.passwordsaver.data.db.AppDatabase
import com.personal.passwordsaver.data.repository.PasswordRepository
import com.personal.passwordsaver.data.repository.PasswordRepositoryImpl
import com.personal.passwordsaver.data.security.KeyManager

class AppViewModelFactory(
    private val context: Context,
    private val repository: PasswordRepository,
    private val entryId: Long? = null
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(VaultViewModel::class.java) -> {
                VaultViewModel(repository, context) as T
            }
            modelClass.isAssignableFrom(AddEditViewModel::class.java) -> {
                AddEditViewModel(repository, entryId) as T
            }
            modelClass.isAssignableFrom(EntryDetailViewModel::class.java) -> {
                requireNotNull(entryId) { "EntryId must be provided for EntryDetailViewModel" }
                EntryDetailViewModel(repository, entryId) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        fun getInstance(context: Context, entryId: Long? = null): AppViewModelFactory {
            val appContext = context.applicationContext
            val keyManager = KeyManager(appContext)
            val database = AppDatabase.getInstance(appContext, keyManager)
            val repository = PasswordRepositoryImpl(database.passwordEntryDao())
            return AppViewModelFactory(appContext, repository, entryId)
        }
    }
}
