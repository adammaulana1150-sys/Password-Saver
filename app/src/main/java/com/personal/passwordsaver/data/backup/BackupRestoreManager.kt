package com.personal.passwordsaver.data.backup

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.personal.passwordsaver.data.db.AppDatabase
import com.personal.passwordsaver.data.db.entity.Category
import com.personal.passwordsaver.data.db.entity.PasswordEntry
import com.personal.passwordsaver.data.db.entity.PasswordHistory
import com.personal.passwordsaver.data.security.KeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupRestoreManager(private val context: Context) {
    private val database = AppDatabase.getInstance(context, KeyManager(context))
    private val dao = database.passwordEntryDao()

    suspend fun exportBackup(uri: Uri, secret: String): Unit = withContext(Dispatchers.IO) {
        val entries = dao.getAllEntriesOnce()
        val categories = dao.getAllCategoriesOnce()
        val allHistory = mutableListOf<PasswordHistory>()
        for (entry in entries) {
            val hist = dao.getPasswordHistoryOnce(entry.id)
            allHistory.addAll(hist)
        }

        val jsonPayload = JSONObject().apply {
            put("formatVersion", 1)
            put("createdAt", System.currentTimeMillis())

            val entriesArr = JSONArray()
            entries.forEach { e ->
                entriesArr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("password", e.password)
                        put("website", e.website)
                        put("notes", e.notes)
                        put("isFavorite", e.isFavorite)
                        put("isTrashed", e.isTrashed)
                        put("categoryId", e.categoryId ?: JSONObject.NULL)
                        put("createdAt", e.createdAt)
                        put("updatedAt", e.updatedAt)
                    }
                )
            }
            put("entries", entriesArr)

            val catArr = JSONArray()
            categories.forEach { c ->
                catArr.put(
                    JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                    }
                )
            }
            put("categories", catArr)

            val histArr = JSONArray()
            allHistory.forEach { h ->
                histArr.put(
                    JSONObject().apply {
                        put("id", h.id)
                        put("entryId", h.entryId)
                        put("password", h.password)
                        put("createdAt", h.createdAt)
                    }
                )
            }
            put("history", histArr)
        }.toString()

        val backupKey = ByteArray(32)
        SecureRandom().nextBytes(backupKey)

        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derivedKey = deriveKey(secret, salt, 600_000)

        val keyCipher = Cipher.getInstance(TRANSFORMATION)
        keyCipher.init(Cipher.ENCRYPT_MODE, derivedKey)
        val encryptedBackupKey = keyCipher.doFinal(backupKey)
        val keyIv = keyCipher.iv

        val dataCipher = Cipher.getInstance(TRANSFORMATION)
        dataCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(backupKey, "AES"))
        val ciphertext = dataCipher.doFinal(jsonPayload.toByteArray(Charsets.UTF_8))
        val dataIv = dataCipher.iv

        val exportContainer = JSONObject().apply {
            put("v", 1)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("keyIv", Base64.encodeToString(keyIv, Base64.NO_WRAP))
            put("encryptedKey", Base64.encodeToString(encryptedBackupKey, Base64.NO_WRAP))
            put("dataIv", Base64.encodeToString(dataIv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        context.contentResolver.openOutputStream(uri)?.use { outputStream ->
            outputStream.write(exportContainer.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Failed to open output stream for backup.")
    }

    suspend fun importBackup(uri: Uri, secret: String, mode: RestoreMode): Unit = withContext(Dispatchers.IO) {
        val containerStr = context.contentResolver.openInputStream(uri)?.use { inputStream ->
            inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } ?: throw IllegalArgumentException("Failed to read backup file.")

        val container = JSONObject(containerStr)
        val salt = Base64.decode(container.getString("salt"), Base64.NO_WRAP)
        val keyIv = Base64.decode(container.getString("keyIv"), Base64.NO_WRAP)
        val encryptedBackupKey = Base64.decode(container.getString("encryptedKey"), Base64.NO_WRAP)
        val dataIv = Base64.decode(container.getString("dataIv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(container.getString("ciphertext"), Base64.NO_WRAP)
        val iterations = container.optInt("iterations", 600_000)

        val derivedKey = deriveKey(secret, salt, iterations)
        val keyCipher = Cipher.getInstance(TRANSFORMATION)
        keyCipher.init(Cipher.DECRYPT_MODE, derivedKey, GCMParameterSpec(GCM_TAG_LENGTH, keyIv))
        val backupKey = keyCipher.doFinal(encryptedBackupKey)

        val dataCipher = Cipher.getInstance(TRANSFORMATION)
        dataCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(backupKey, "AES"), GCMParameterSpec(GCM_TAG_LENGTH, dataIv))
        val plaintextBytes = dataCipher.doFinal(ciphertext)
        val jsonPayload = JSONObject(String(plaintextBytes, Charsets.UTF_8))

        val entriesArr = jsonPayload.getJSONArray("entries")
        val categoriesArr = jsonPayload.getJSONArray("categories")
        val historyArr = jsonPayload.getJSONArray("history")

        val categoriesToImport = mutableListOf<Category>()
        for (i in 0 until categoriesArr.length()) {
            val cObj = categoriesArr.getJSONObject(i)
            categoriesToImport.add(Category(id = cObj.getLong("id"), name = cObj.getString("name")))
        }

        val entriesToImport = mutableListOf<PasswordEntry>()
        for (i in 0 until entriesArr.length()) {
            val eObj = entriesArr.getJSONObject(i)
            entriesToImport.add(
                PasswordEntry(
                    id = eObj.getLong("id"),
                    title = eObj.getString("title"),
                    password = eObj.getString("password"),
                    website = eObj.getString("website"),
                    notes = eObj.getString("notes"),
                    isFavorite = eObj.optBoolean("isFavorite", false),
                    isTrashed = eObj.optBoolean("isTrashed", false),
                    categoryId = if (eObj.isNull("categoryId")) null else eObj.getLong("categoryId"),
                    createdAt = eObj.getLong("createdAt"),
                    updatedAt = eObj.getLong("updatedAt")
                )
            )
        }

        val historyToImport = mutableListOf<PasswordHistory>()
        for (i in 0 until historyArr.length()) {
            val hObj = historyArr.getJSONObject(i)
            historyToImport.add(
                PasswordHistory(
                    id = hObj.getLong("id"),
                    entryId = hObj.getLong("entryId"),
                    password = hObj.getString("password"),
                    createdAt = hObj.getLong("createdAt")
                )
            )
        }

        if (mode == RestoreMode.REPLACE) {
            dao.deleteAllEntries()
            dao.deleteAllCategories()
            dao.deleteAllHistory()
        }

        for (c in categoriesToImport) {
            try {
                dao.insertCategory(c)
            } catch (_: Exception) {
            }
        }

        for (e in entriesToImport) {
            if (mode == RestoreMode.MERGE) {
                val existing = dao.getEntryByIdOnce(e.id)
                if (existing == null) {
                    dao.insertEntry(e)
                }
            } else {
                dao.insertEntry(e)
            }
        }

        for (h in historyToImport) {
            if (mode == RestoreMode.MERGE) {
                val entryExists = dao.getEntryByIdOnce(h.entryId) != null
                if (entryExists) {
                    dao.insertPasswordHistory(h)
                }
            } else {
                dao.insertPasswordHistory(h)
            }
        }
    }

    private fun deriveKey(secret: String, salt: ByteArray, iterations: Int): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
    }
}

enum class RestoreMode {
    MERGE, REPLACE
}
