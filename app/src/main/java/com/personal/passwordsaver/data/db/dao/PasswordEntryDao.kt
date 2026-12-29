package com.personal.passwordsaver.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.personal.passwordsaver.data.db.entity.Category
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.db.entity.PasswordHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface PasswordEntryDao {

    @Query("SELECT * FROM password_entries WHERE isTrashed = 0 ORDER BY updatedAt DESC")
    fun getAllEntries(): Flow<List<PasswordEntry>>

    @Query("SELECT * FROM password_entries")
    suspend fun getAllEntriesOnce(): List<PasswordEntry>

    @Query("SELECT * FROM password_entries WHERE isTrashed = 0 AND isFavorite = 1 ORDER BY updatedAt DESC")
    fun getFavoriteEntries(): Flow<List<PasswordEntry>>

    @Query("SELECT * FROM password_entries WHERE isTrashed = 1 ORDER BY updatedAt DESC")
    fun getTrashedEntries(): Flow<List<PasswordEntry>>

    @Query("SELECT * FROM password_entries WHERE id = :id")
    fun getEntryById(id: Long): Flow<PasswordEntry?>

    @Query("SELECT * FROM password_entries WHERE id = :id")
    suspend fun getEntryByIdOnce(id: Long): PasswordEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: PasswordEntry): Long

    @Update
    suspend fun updateEntry(entry: PasswordEntry)

    @Delete
    suspend fun deleteEntry(entry: PasswordEntry)

    @Query("DELETE FROM password_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    @Query("DELETE FROM password_entries")
    suspend fun deleteAllEntries()

    // Categories
    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun getAllCategories(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY name ASC")
    suspend fun getAllCategoriesOnce(): List<Category>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: Category): Long

    @Update
    suspend fun updateCategory(category: Category)

    @Delete
    suspend fun deleteCategory(category: Category)

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    @Query("UPDATE password_entries SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryForEntries(categoryId: Long)

    // Password History
    @Query("SELECT * FROM password_history WHERE entryId = :entryId ORDER BY createdAt DESC LIMIT 5")
    fun getPasswordHistory(entryId: Long): Flow<List<PasswordHistory>>

    @Query("SELECT * FROM password_history WHERE entryId = :entryId")
    suspend fun getPasswordHistoryOnce(entryId: Long): List<PasswordHistory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPasswordHistory(history: PasswordHistory)

    @Query("DELETE FROM password_history WHERE entryId = :entryId")
    suspend fun deletePasswordHistoryForEntry(entryId: Long)

    @Query("DELETE FROM password_history")
    suspend fun deleteAllHistory()

    @Query("DELETE FROM password_history WHERE id NOT IN (SELECT id FROM password_history ph2 WHERE ph2.entryId = password_history.entryId ORDER BY createdAt DESC LIMIT 5)")
    suspend fun trimPasswordHistory()
}
