package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Exports and imports FMD settings as JSON, optionally encrypted with AES-256-GCM.
 */
class SettingsImportExporter(private val context: Context) {
    private val settings = SettingsRepository.getInstance(context)
    private val gson = Gson()

    private data class EncryptedBackup(
        val version: Int = 1,
        val encrypted: Boolean,
        val salt: String? = null,
        val iv: String? = null,
        val payload: String
    )

    suspend fun exportToUri(uri: Uri, password: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = gson.toJson(settings.exportAllAsMap())
            val output = if (password.isNullOrEmpty()) {
                gson.toJson(EncryptedBackup(encrypted = false, payload = rawJson))
            } else {
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val key = deriveKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
                val cipherText = cipher.doFinal(rawJson.toByteArray(Charsets.UTF_8))
                gson.toJson(
                    EncryptedBackup(
                        encrypted = true,
                        salt = Base64.encodeToString(salt, Base64.NO_WRAP),
                        iv = Base64.encodeToString(iv, Base64.NO_WRAP),
                        payload = Base64.encodeToString(cipherText, Base64.NO_WRAP)
                    )
                )
            }
            context.contentResolver.openOutputStream(uri)?.use { it.write(output.toByteArray(Charsets.UTF_8)) }
                ?: error("Unable to open destination file.")
            context.fmdLog().add("INFO", "Backup", "Settings exported successfully (encrypted=${!password.isNullOrEmpty()}).")
        }
    }

    suspend fun isBackupEncrypted(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return@runCatching false
            gson.fromJson(content, EncryptedBackup::class.java)?.encrypted == true
        }.getOrDefault(false)
    }

    suspend fun importFromUri(uri: Uri, password: String?): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Unable to read backup file.")
            val envelope = gson.fromJson(content, EncryptedBackup::class.java)
                ?: error("Invalid backup format.")

            val plainJson = if (envelope.encrypted) {
                require(!password.isNullOrEmpty()) { "Password required for encrypted backup." }
                val salt = Base64.decode(envelope.salt, Base64.NO_WRAP)
                val iv = Base64.decode(envelope.iv, Base64.NO_WRAP)
                val cipherBytes = Base64.decode(envelope.payload, Base64.NO_WRAP)
                val key = deriveKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            } else {
                envelope.payload
            }

            val mapType = object : TypeToken<Map<String, String>>() {}.type
            val map: Map<String, String> = gson.fromJson(plainJson, mapType)
            settings.importFromMap(map)
            context.fmdLog().add("INFO", "Backup", "Imported ${map.size} setting keys.")
            map.size
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, 60_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
