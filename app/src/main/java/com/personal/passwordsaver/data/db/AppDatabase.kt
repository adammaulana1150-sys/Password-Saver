package com.personal.passwordsaver.data.db

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.personal.passwordsaver.data.db.dao.PasswordEntryDao
import com.personal.passwordsaver.data.db.entity.Category
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.db.entity.PasswordHistory
import com.personal.passwordsaver.data.security.KeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [PasswordEntry::class, Category::class, PasswordHistory::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {

    abstract fun passwordEntryDao(): PasswordEntryDao

    companion object {
        const val DATABASE_NAME = "passwords.db"

        init {
            System.loadLibrary("sqlcipher")
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `categories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)")

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `password_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `entryId` INTEGER NOT NULL,
                        `password` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                database.execSQL("ALTER TABLE `password_entries` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `password_entries` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `password_entries` ADD COLUMN `categoryId` INTEGER")
            }
        }

        fun getInstance(context: Context, keyManager: KeyManager): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext, keyManager).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context, keyManager: KeyManager): AppDatabase {
            val startTime = System.currentTimeMillis()
            val dbKey = keyManager.getOrCreateDatabaseKey()
            val openHelperFactory = SupportOpenHelperFactory(dbKey)

            val db = Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME)
                .openHelperFactory(openHelperFactory)
                .addMigrations(MIGRATION_2_3)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        try {
                            db.execSQL("PRAGMA kdf_iter = 1;")
                        } catch (_: Exception) {}
                    }
                })
                .build()

            val duration = System.currentTimeMillis() - startTime
            Log.d("PerformanceTiming", "Database opening time: ${duration}ms")
            return db
        }
    }
}
