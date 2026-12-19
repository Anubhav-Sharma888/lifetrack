package com.lifetrack.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

sealed interface VaultResult {
    data class Success(val message: String) : VaultResult
    data class Failure(val reason: String) : VaultResult
}

/**
 * Opt-in SQLCipher AES-256 database-at-rest encryption ("Vault Mode").
 *
 * Design guarantees:
 * - Default upgrades from existing plaintext `lifetrack.db` remain 100% untouched until the user
 *   explicitly enables Vault Mode in Settings.
 * - The 32-byte SQLCipher passphrase is randomly generated via [SecureRandom] and wrapped with an
 *   Android Keystore AES-256-GCM key (`noBackupFilesDir`, excluded from cloud/device-transfer backups).
 * - Plaintext-to-encrypted and encrypted-to-plaintext conversions stage a temporary DB, verify
 *   `PRAGMA integrity_check == "ok"`, and only swap atomically after verification succeeds.
 */
object DatabaseVault {
    const val DB_NAME = "lifetrack.db"
    const val KEY_FILE_NAME = "lifetrack_vault_key.bin"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "lifetrack_db_vault_master_v1"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    /** Pure JVM-testable check for SQLite plaintext header magic bytes. */
    fun isPlaintextSqliteHeader(bytes: ByteArray): Boolean {
        if (bytes.size < SQLITE_HEADER.size) return false
        for (i in SQLITE_HEADER.indices) {
            if (bytes[i] != SQLITE_HEADER[i]) return false
        }
        return true
    }

    fun isPlaintextSqliteFile(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_HEADER.size) return false
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(SQLITE_HEADER.size)
                val read = stream.read(header)
                read == SQLITE_HEADER.size && isPlaintextSqliteHeader(header)
            }
        }.getOrDefault(false)
    }

    private fun keyFile(context: Context): File = File(context.noBackupFilesDir, KEY_FILE_NAME)

    fun isVaultEnabled(context: Context): Boolean {
        val kf = keyFile(context)
        if (!kf.exists()) return false
        val dbFile = context.getDatabasePath(DB_NAME)
        return !dbFile.exists() || !isPlaintextSqliteFile(dbFile)
    }

    /**
     * Returns a SQLCipher [SupportSQLiteOpenHelper.Factory] ONLY when Vault Mode has been enabled
     * and the existing database file (if present) is not plaintext. Returns `null` otherwise so
     * standard installs and Robolectric tests run safely on the platform SQLite driver.
     */
    fun openHelperFactoryOrNull(context: Context): SupportSQLiteOpenHelper.Factory? {
        val kf = keyFile(context)
        if (!kf.exists()) return null
        val dbFile = context.getDatabasePath(DB_NAME)
        if (dbFile.exists() && isPlaintextSqliteFile(dbFile)) return null
        return runCatching {
            System.loadLibrary("sqlcipher")
            val rawKey = unwrapPassphrase(kf.readBytes())
            SupportOpenHelperFactory(rawKey)
        }.getOrNull()
    }

    suspend fun enableVaultEncryption(context: Context, db: AppDatabase): VaultResult =
        withContext(Dispatchers.IO) {
            val dbFile = context.getDatabasePath(DB_NAME)
            val kf = keyFile(context)
            if (isVaultEnabled(context)) {
                return@withContext VaultResult.Success("SQLCipher Vault is already active.")
            }
            if (!dbFile.exists()) {
                return@withContext VaultResult.Failure("Database file not initialized yet. Try again after opening your habits.")
            }
            val tempEnc = File(dbFile.parentFile, "$DB_NAME.vault.tmp")
            val backupPlain = File(dbFile.parentFile, "$DB_NAME.plain.bak")
            try {
                System.loadLibrary("sqlcipher")
                // Flush WAL into main DB file so sqlcipher_export captures every committed row.
                runCatching {
                    db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                }
                val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
                val wrapped = wrapPassphrase(rawKey)
                val hexKey = rawKey.joinToString("") { "%02x".format(it) }

                tempEnc.delete()
                val source = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    "",
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    source.execSQL("ATTACH DATABASE '${tempEnc.absolutePath.replace("'", "''")}' AS encrypted KEY \"x'$hexKey'\"")
                    source.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { it.moveToFirst() }
                    source.execSQL("DETACH DATABASE encrypted")
                } finally {
                    source.close()
                }

                // Verify integrity of the encrypted copy before touching the original DB.
                val verify = SQLiteDatabase.openDatabase(
                    tempEnc.absolutePath,
                    "x'$hexKey'",
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                    null,
                    null
                )
                val ok = try {
                    verify.rawQuery("PRAGMA integrity_check", null).use { c ->
                        c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
                    }
                } finally {
                    verify.close()
                }
                rawKey.fill(0)
                if (!ok) {
                    tempEnc.delete()
                    return@withContext VaultResult.Failure("Encrypted database integrity check failed. Original database unchanged.")
                }

                // Persist wrapped key first, then close Room and swap atomically.
                kf.parentFile?.mkdirs()
                kf.writeBytes(wrapped)
                db.close()

                backupPlain.delete()
                if (!dbFile.renameTo(backupPlain)) {
                    kf.delete()
                    tempEnc.delete()
                    return@withContext VaultResult.Failure("Could not prepare database swap. Original database unchanged.")
                }
                if (!tempEnc.renameTo(dbFile)) {
                    backupPlain.renameTo(dbFile)
                    kf.delete()
                    return@withContext VaultResult.Failure("Could not move encrypted database into place. Restored original.")
                }
                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()
                backupPlain.delete()
                VaultResult.Success("SQLCipher AES-256 Vault enabled. Restart LifeTrack to complete the switch.")
            } catch (error: Exception) {
                tempEnc.delete()
                if (backupPlain.exists() && !dbFile.exists()) backupPlain.renameTo(dbFile)
                VaultResult.Failure(error.message ?: "Failed to enable SQLCipher Vault.")
            }
        }

    suspend fun disableVaultEncryption(context: Context, db: AppDatabase): VaultResult =
        withContext(Dispatchers.IO) {
            val dbFile = context.getDatabasePath(DB_NAME)
            val kf = keyFile(context)
            if (!isVaultEnabled(context)) {
                return@withContext VaultResult.Success("SQLCipher Vault is already off.")
            }
            val tempPlain = File(dbFile.parentFile, "$DB_NAME.plain.tmp")
            val backupEnc = File(dbFile.parentFile, "$DB_NAME.enc.bak")
            try {
                System.loadLibrary("sqlcipher")
                runCatching {
                    db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
                }
                val rawKey = unwrapPassphrase(kf.readBytes())
                val hexKey = rawKey.joinToString("") { "%02x".format(it) }

                tempPlain.delete()
                val source = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    "x'$hexKey'",
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    source.execSQL("ATTACH DATABASE '${tempPlain.absolutePath.replace("'", "''")}' AS plaintext KEY ''")
                    source.rawQuery("SELECT sqlcipher_export('plaintext')", null).use { it.moveToFirst() }
                    source.execSQL("DETACH DATABASE plaintext")
                } finally {
                    source.close()
                    rawKey.fill(0)
                }

                val verify = SQLiteDatabase.openDatabase(
                    tempPlain.absolutePath,
                    "",
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                    null,
                    null
                )
                val ok = try {
                    verify.rawQuery("PRAGMA integrity_check", null).use { c ->
                        c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
                    }
                } finally {
                    verify.close()
                }
                if (!ok) {
                    tempPlain.delete()
                    return@withContext VaultResult.Failure("Decrypted database integrity check failed. Encrypted database unchanged.")
                }

                db.close()
                backupEnc.delete()
                if (!dbFile.renameTo(backupEnc)) {
                    tempPlain.delete()
                    return@withContext VaultResult.Failure("Could not prepare database swap. Encrypted database unchanged.")
                }
                if (!tempPlain.renameTo(dbFile)) {
                    backupEnc.renameTo(dbFile)
                    return@withContext VaultResult.Failure("Could not restore plaintext database. Reverted safely.")
                }
                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()
                backupEnc.delete()
                kf.delete()
                VaultResult.Success("SQLCipher Vault disabled. Restart LifeTrack to complete the switch.")
            } catch (error: Exception) {
                tempPlain.delete()
                if (backupEnc.exists() && !dbFile.exists()) backupEnc.renameTo(dbFile)
                VaultResult.Failure(error.message ?: "Failed to disable SQLCipher Vault.")
            }
        }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun wrapPassphrase(rawKey: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(rawKey)
        return ByteArray(iv.size + ciphertext.size).also { out ->
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(ciphertext, 0, out, iv.size, ciphertext.size)
        }
    }

    private fun unwrapPassphrase(blob: ByteArray): ByteArray {
        require(blob.size > GCM_IV_LENGTH) { "Invalid vault key blob." }
        val iv = blob.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = blob.copyOfRange(GCM_IV_LENGTH, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }
}
