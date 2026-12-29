package com.personal.passwordsaver.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "password_history")
data class PasswordHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val entryId: Long,
    val password: String,
    val createdAt: Long = System.currentTimeMillis()
)
