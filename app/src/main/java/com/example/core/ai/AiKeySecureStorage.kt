package com.example.core.ai

import com.example.core.logging.SecureLogger
import com.example.core.security.AndroidKeyStoreCipher
import com.example.core.security.MasterKeyCipher
import java.io.File
import java.nio.charset.StandardCharsets
import org.json.JSONObject

/**
 * Encrypts and stores user-supplied AI provider API keys inside Android's `noBackupFilesDir`
 * wrapped with an AndroidKeyStore AES-256-GCM key (`MasterKeyCipher`).
 *
 * Keys are never written to DataStore, SharedPreferences, Room, or logs.
 */
class AiKeySecureStorage(
  private val encryptedFile: File,
  private val cipher: MasterKeyCipher = AndroidKeyStoreCipher(keyAlias = AI_KEYS_ALIAS),
) {

  private val lock = Any()

  fun getKey(provider: AiProvider): String? =
    synchronized(lock) {
      readMapLocked()[provider.storageKey]?.trim()?.takeIf { it.isNotEmpty() }
    }

  fun hasKey(provider: AiProvider): Boolean = getKey(provider) != null

  fun getAllSavedKeys(): Map<AiProvider, String> =
    synchronized(lock) {
      val map = readMapLocked()
      AiProvider.entries.mapNotNull { provider ->
        val value = map[provider.storageKey]?.trim()?.takeIf { it.isNotEmpty() }
        if (value != null) provider to value else null
      }.toMap()
    }

  fun getMaskedPreview(provider: AiProvider): String? {
    val raw = getKey(provider) ?: return null
    return maskKey(raw)
  }

  fun saveKey(provider: AiProvider, rawKey: String) {
    val clean = rawKey.trim()
    synchronized(lock) {
      val current = readMapLocked().toMutableMap()
      if (clean.isEmpty()) {
        current.remove(provider.storageKey)
      } else {
        current[provider.storageKey] = clean
      }
      writeMapLocked(current)
    }
  }

  fun clearKey(provider: AiProvider) {
    synchronized(lock) {
      val current = readMapLocked().toMutableMap()
      if (current.remove(provider.storageKey) != null) {
        writeMapLocked(current)
      }
    }
  }

  private fun readMapLocked(): Map<String, String> {
    if (!encryptedFile.exists() || encryptedFile.length() == 0L) return emptyMap()
    return try {
      val encryptedBytes = encryptedFile.readBytes()
      val plainBytes = cipher.decrypt(encryptedBytes)
      val jsonText = String(plainBytes, StandardCharsets.UTF_8)
      plainBytes.fill(0)
      val obj = JSONObject(jsonText)
      buildMap {
        obj.keys().forEach { k ->
          val v = obj.optString(k, "").trim()
          if (v.isNotEmpty()) put(k, v)
        }
      }
    } catch (t: Throwable) {
      SecureLogger.e(TAG, "Failed decrypting AI key store; returning empty key map", t)
      emptyMap()
    }
  }

  private fun writeMapLocked(values: Map<String, String>) {
    val obj = JSONObject()
    values.forEach { (k, v) -> obj.put(k, v) }
    val plainBytes = obj.toString().toByteArray(StandardCharsets.UTF_8)
    try {
      val wrapped = cipher.encrypt(plainBytes)
      encryptedFile.parentFile?.mkdirs()
      encryptedFile.writeBytes(wrapped)
    } finally {
      plainBytes.fill(0)
    }
  }

  companion object {
    private const val TAG = "AiKeyStorage"
    const val KEY_FILE_NAME = "birr_ai_provider_keys.bin"
    const val AI_KEYS_ALIAS = "birr_tracker_ai_keys_v1"

    fun maskKey(rawKey: String): String {
      val clean = rawKey.trim()
      return when {
        clean.length <= 8 -> "••••••••"
        else -> "${clean.take(4)}••••${clean.takeLast(4)}"
      }
    }
  }
}
