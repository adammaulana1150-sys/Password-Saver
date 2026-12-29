package com.personal.passwordsaver.data.repository

import com.personal.passwordsaver.data.db.dao.PasswordEntryDao
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

interface PasswordRepository {
    fun getAllEntries(): Flow<List<PasswordEntry>>
    fun getEntryById(id: Long): Flow<PasswordEntry?>
    suspend fun getEntryByIdOnce(id: Long): PasswordEntry?
    suspend fun insertEntry(entry: PasswordEntry): Long
    suspend fun updateEntry(entry: PasswordEntry)
    suspend fun deleteEntry(entry: PasswordEntry)
    suspend fun deleteEntryById(id: Long)
}

class PasswordRepositoryImpl(
    private val dao: PasswordEntryDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PasswordRepository {

    override fun getAllEntries(): Flow<List<PasswordEntry>> = dao.getAllEntries()

    override fun getEntryById(id: Long): Flow<PasswordEntry?> = dao.getEntryById(id)

    override suspend fun getEntryByIdOnce(id: Long): PasswordEntry? = withContext(ioDispatcher) {
        dao.getEntryByIdOnce(id)
    }

    override suspend fun insertEntry(entry: PasswordEntry): Long = withContext(ioDispatcher) {
        dao.insertEntry(entry)
    }

    override suspend fun updateEntry(entry: PasswordEntry): Unit = withContext(ioDispatcher) {
        dao.updateEntry(entry)
    }

    override suspend fun deleteEntry(entry: PasswordEntry): Unit = withContext(ioDispatcher) {
        dao.deleteEntry(entry)
    }

    override suspend fun deleteEntryById(id: Long): Unit = withContext(ioDispatcher) {
        dao.deleteEntryById(id)
    }
}
