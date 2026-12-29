package com.personal.passwordsaver.data.security

import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class KeyManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getOrCreateDatabaseKey(secret: String? = null, isRecoveryCode: Boolean = false): ByteArray {
        if (cachedDbKey != null && secret == null) {
            return cachedDbKey!!
        }

        val startTime = System.currentTimeMillis()
        val dbFile = context.getDatabasePath(DATABASE_NAME)
        val dbExists = dbFile.exists()

        val pinPayloadB64 = prefs.getString(KEY_PIN_WRAPPED_DB_KEY, null)
        val recoveryPayloadB64 = prefs.getString(KEY_RECOVERY_WRAPPED_DB_KEY, null)
        val legacyKeyB64 = prefs.getString(KEY_ENCRYPTED_DB_KEY, null)
        val legacyIvB64 = prefs.getString(KEY_IV, null)

        val keyBytes = when {
            isRecoveryCode && recoveryPayloadB64 != null -> {
                if (secret.isNullOrEmpty()) {
                    throw DatabaseKeyException("Recovery code is required.")
                }
                decryptWithSecret(recoveryPayloadB64, secret)
            }
            !isRecoveryCode && pinPayloadB64 != null -> {
                if (secret.isNullOrEmpty()) {
                    if (cachedDbKey != null) return cachedDbKey!!
                    throw DatabaseKeyException("PIN is required to unlock the database.")
                }
                val decrypted = decryptWithSecret(pinPayloadB64, secret)
                val json = JSONObject(pinPayloadB64)
                val iterations = json.optInt("iterations", 100_000)
                if (iterations < 600_000) {
                    try {
                        upgradePinIterations(secret, decrypted)
                    } catch (_: Exception) {}
                }
                decrypted
            }
            isRecoveryCode && pinPayloadB64 != null -> {
                throw DatabaseKeyException("No recovery code configured.")
            }
            !isRecoveryCode && recoveryPayloadB64 != null && secret == null -> {
                if (cachedDbKey != null) return cachedDbKey!!
                throw DatabaseKeyException("PIN is required.")
            }
            legacyKeyB64 != null && legacyIvB64 != null -> {
                try {
                    val encryptedKey = Base64.decode(legacyKeyB64, Base64.NO_WRAP)
                    val iv = Base64.decode(legacyIvB64, Base64.NO_WRAP)
                    decryptLegacyKey(encryptedKey, iv)
                } catch (e: Exception) {
                    throw DatabaseKeyException("Failed to read legacy database encryption key.", e)
                }
            }
            else -> {
                if (dbExists) {
                    throw DatabaseKeyException("Database file exists, but database encryption key is missing.")
                }

                val randomKey = ByteArray(32)
                SecureRandom().nextBytes(randomKey)

                try {
                    val (encryptedKey, iv) = encryptLegacyKey(randomKey)
                    prefs.edit()
                        .putString(KEY_ENCRYPTED_DB_KEY, Base64.encodeToString(encryptedKey, Base64.NO_WRAP))
                        .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                        .apply()
                    randomKey
                } catch (e: Exception) {
                    throw DatabaseKeyException("Failed to generate and store initial database key.", e)
                }
            }
        }

        val duration = System.currentTimeMillis() - startTime
        Log.d("PerformanceTiming", "Key derivation time: ${duration}ms")

        cachedDbKey = keyBytes
        return keyBytes
    }

    @Synchronized
    fun clearCachedKey() {
        cachedDbKey?.let {
            Arrays.fill(it, 0.toByte())
        }
        cachedDbKey = null
    }

    fun hasPin(): Boolean {
        return prefs.getString(KEY_PIN_WRAPPED_DB_KEY, null) != null
    }

    fun hasRecoveryCode(): Boolean {
        return prefs.getString(KEY_RECOVERY_WRAPPED_DB_KEY, null) != null
    }

    @Synchronized
    fun turnOffAppLock(pin: String) {
        val currentDbKey = getOrCreateDatabaseKey(pin, false)

        // Switch safely back to Keystore-protected legacy database key
        val (encryptedKey, iv) = encryptLegacyKey(currentDbKey)

        // Test decryption
        val testDecrypted = decryptLegacyKey(encryptedKey, iv)
        if (!testDecrypted.contentEquals(currentDbKey)) {
            throw DatabaseKeyException("Keystore key verification failed when turning off app lock.")
        }

        prefs.edit()
            .putString(KEY_ENCRYPTED_DB_KEY, Base64.encodeToString(encryptedKey, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .remove(KEY_PIN_WRAPPED_DB_KEY)
            .remove(KEY_RECOVERY_WRAPPED_DB_KEY)
            .apply()

        cachedDbKey = currentDbKey
    }

    @Synchronized
    fun createOrChangePin(currentPin: String?, newPin: String) {
        val currentDbKey = getOrCreateDatabaseKey(currentPin, false)

        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derivedKey = deriveKey(newPin, salt, 600_000)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, derivedKey)
        val encryptedDbKey = cipher.doFinal(currentDbKey)
        val iv = cipher.iv

        val payload = JSONObject().apply {
            put("encrypted_key", Base64.encodeToString(encryptedDbKey, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        val testDecrypted = decryptWithSecretPayload(payload, newPin)
        if (!testDecrypted.contentEquals(currentDbKey)) {
            throw DatabaseKeyException("PIN key verification failed during creation/change.")
        }

        prefs.edit()
            .putString(KEY_PIN_WRAPPED_DB_KEY, payload)
            .remove(KEY_ENCRYPTED_DB_KEY)
            .remove(KEY_IV)
            .apply()

        cachedDbKey = currentDbKey
    }

    private fun upgradePinIterations(pin: String, dbKey: ByteArray) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derivedKey = deriveKey(pin, salt, 600_000)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, derivedKey)
        val encryptedDbKey = cipher.doFinal(dbKey)
        val iv = cipher.iv

        val payload = JSONObject().apply {
            put("encrypted_key", Base64.encodeToString(encryptedDbKey, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        prefs.edit()
            .putString(KEY_PIN_WRAPPED_DB_KEY, payload)
            .apply()
    }

    fun generateRecoveryCode(): String {
        val alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val random = SecureRandom()
        val sb = StringBuilder()
        for (i in 0 until 26) {
            if (i > 0 && i % 5 == 0) sb.append('-')
            val idx = random.nextInt(alphabet.length)
            sb.append(alphabet[idx])
        }
        return sb.toString()
    }

    @Synchronized
    fun createOrUpdateRecoveryCode(pin: String, recoveryCode: String) {
        val currentDbKey = getOrCreateDatabaseKey(pin, false)

        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derivedKey = deriveKey(recoveryCode, salt, 600_000)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, derivedKey)
        val encryptedDbKey = cipher.doFinal(currentDbKey)
        val iv = cipher.iv

        val payload = JSONObject().apply {
            put("encrypted_key", Base64.encodeToString(encryptedDbKey, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        val testDecrypted = decryptWithSecretPayload(payload, recoveryCode)
        if (!testDecrypted.contentEquals(currentDbKey)) {
            throw DatabaseKeyException("Recovery code verification failed.")
        }

        prefs.edit()
            .putString(KEY_RECOVERY_WRAPPED_DB_KEY, payload)
            .apply()
    }

    @Synchronized
    fun resetPinWithRecoveryCode(recoveryCode: String, newPin: String): ByteArray {
        val dbKey = getOrCreateDatabaseKey(recoveryCode, true)
        cachedDbKey = dbKey

        val saltPin = ByteArray(16)
        SecureRandom().nextBytes(saltPin)
        val derivedPinKey = deriveKey(newPin, saltPin, 600_000)
        val cipherPin = Cipher.getInstance(TRANSFORMATION)
        cipherPin.init(Cipher.ENCRYPT_MODE, derivedPinKey)
        val encryptedPinKey = cipherPin.doFinal(dbKey)
        val ivPin = cipherPin.iv

        val pinPayload = JSONObject().apply {
            put("encrypted_key", Base64.encodeToString(encryptedPinKey, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(ivPin, Base64.NO_WRAP))
            put("salt", Base64.encodeToString(saltPin, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        val newRecoveryCode = generateRecoveryCode()
        val saltRec = ByteArray(16)
        SecureRandom().nextBytes(saltRec)
        val derivedRecKey = deriveKey(newRecoveryCode, saltRec, 600_000)
        val cipherRec = Cipher.getInstance(TRANSFORMATION)
        cipherRec.init(Cipher.ENCRYPT_MODE, derivedRecKey)
        val encryptedRecKey = cipherRec.doFinal(dbKey)
        val ivRec = cipherRec.iv

        val recPayload = JSONObject().apply {
            put("encrypted_key", Base64.encodeToString(encryptedRecKey, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(ivRec, Base64.NO_WRAP))
            put("salt", Base64.encodeToString(saltRec, Base64.NO_WRAP))
            put("iterations", 600_000)
        }.toString()

        prefs.edit()
            .putString(KEY_PIN_WRAPPED_DB_KEY, pinPayload)
            .putString(KEY_RECOVERY_WRAPPED_DB_KEY, recPayload)
            .remove(KEY_ENCRYPTED_DB_KEY)
            .remove(KEY_IV)
            .apply()

        return dbKey
    }

    private fun decryptWithSecret(payloadJson: String, secret: String): ByteArray {
        return try {
            decryptWithSecretPayload(payloadJson, secret)
        } catch (e: Exception) {
            throw DatabaseKeyException("Incorrect PIN or Recovery Code", e)
        }
    }

    private fun decryptWithSecretPayload(payloadJson: String, secret: String): ByteArray {
        val json = JSONObject(payloadJson)
        val encryptedKey = Base64.decode(json.getString("encrypted_key"), Base64.NO_WRAP)
        val iv = Base64.decode(json.getString("iv"), Base64.NO_WRAP)
        val salt = Base64.decode(json.getString("salt"), Base64.NO_WRAP)
        val iterations = json.optInt("iterations", 100_000)

        val derivedKey = deriveKey(secret, salt, iterations)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.DECRYPT_MODE, derivedKey, spec)
        return cipher.doFinal(encryptedKey)
    }

    private fun deriveKey(secret: String, salt: ByteArray, iterations: Int): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        val tmp = factory.generateSecret(spec)
        return SecretKeySpec(tmp.encoded, "AES")
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(MASTER_KEY_ALIAS, null) as? SecretKey)?.let {
            return it
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptLegacyKey(rawKey: ByteArray): Pair<ByteArray, ByteArray> {
        val masterKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val encryptedKey = cipher.doFinal(rawKey)
        val iv = cipher.iv
        return Pair(encryptedKey, iv)
    }

    private fun decryptLegacyKey(encryptedKey: ByteArray, iv: ByteArray): ByteArray {
        val masterKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.DECRYPT_MODE, masterKey, spec)
        return cipher.doFinal(encryptedKey)
    }

    fun getFailedAttempts(): Int {
        return prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    }

    fun recordFailedAttempt(): Long {
        val attempts = getFailedAttempts() + 1
        val lockoutSeconds = when {
            attempts <= 5 -> 0L
            else -> 30L * (1L shl (attempts - 6).coerceAtMost(6))
        }
        val lockoutUntilElapsed = if (lockoutSeconds > 0) {
            SystemClock.elapsedRealtime() + (lockoutSeconds * 1000L)
        } else {
            0L
        }
        val lockoutUntilWall = if (lockoutSeconds > 0) {
            System.currentTimeMillis() + (lockoutSeconds * 1000L)
        } else {
            0L
        }

        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, attempts)
            .putLong(KEY_LOCKOUT_UNTIL_ELAPSED, lockoutUntilElapsed)
            .putLong(KEY_LOCKOUT_UNTIL_WALL, lockoutUntilWall)
            .apply()

        return lockoutUntilElapsed
    }

    fun resetFailedAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL_ELAPSED, 0L)
            .putLong(KEY_LOCKOUT_UNTIL_WALL, 0L)
            .apply()
    }

    fun getRemainingLockoutMillis(): Long {
        val lockoutUntilElapsed = prefs.getLong(KEY_LOCKOUT_UNTIL_ELAPSED, 0L)
        val lockoutUntilWall = prefs.getLong(KEY_LOCKOUT_UNTIL_WALL, 0L)
        if (lockoutUntilElapsed == 0L && lockoutUntilWall == 0L) return 0L

        val remainingElapsed = lockoutUntilElapsed - SystemClock.elapsedRealtime()
        val remainingWall = lockoutUntilWall - System.currentTimeMillis()
        val remaining = maxOf(remainingElapsed, remainingWall)
        return if (remaining > 0L) remaining else 0L
    }

    companion object {
        private var cachedDbKey: ByteArray? = null

        private const val PREFS_NAME = "security_key_prefs"
        private const val KEY_ENCRYPTED_DB_KEY = "encrypted_db_key"
        private const val KEY_IV = "db_key_iv"
        private const val KEY_PIN_WRAPPED_DB_KEY = "pin_wrapped_db_key"
        private const val KEY_RECOVERY_WRAPPED_DB_KEY = "recovery_wrapped_db_key"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL_ELAPSED = "lockout_until_elapsed"
        private const val KEY_LOCKOUT_UNTIL_WALL = "lockout_until_wall"
        private const val MASTER_KEY_ALIAS = "PasswordSaverMasterKey"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val DATABASE_NAME = "passwords.db"
    }
}
