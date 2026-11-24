package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Abstracts AES-GCM encryption/decryption of the database key so production uses AndroidKeyStore
 * while JVM unit tests can exercise wrapping/unwrapping logic deterministically.
 */
interface MasterKeyCipher {
  val isHardwareKeystoreBacked: Boolean

  fun encrypt(plaintext: ByteArray): ByteArray

  fun decrypt(blob: ByteArray): ByteArray
}

class AndroidKeyStoreCipher(
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : MasterKeyCipher {

  override val isHardwareKeystoreBacked: Boolean = true

  private fun getOrCreateMasterKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          keyAlias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        // Phases 1–6 unlock silently; Phase 7 will introduce biometric/PIN KEK wrapping.
        .setUserAuthenticationRequired(false)
        .build()

    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  override fun encrypt(plaintext: ByteArray): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext)
    return ByteBuffer.allocate(INT_BYTES + iv.size + ciphertext.size)
      .putInt(iv.size)
      .put(iv)
      .put(ciphertext)
      .array()
  }

  override fun decrypt(blob: ByteArray): ByteArray {
    require(blob.size > INT_BYTES + GCM_IV_LENGTH) { "Corrupted wrapped key blob" }
    val buffer = ByteBuffer.wrap(blob)
    val ivLength = buffer.int
    require(ivLength in 12..16 && blob.size > INT_BYTES + ivLength) { "Invalid GCM IV length" }
    val iv = ByteArray(ivLength)
    buffer.get(iv)
    val ciphertext = ByteArray(buffer.remaining())
    buffer.get(ciphertext)

    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
    return cipher.doFinal(ciphertext)
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "birr_tracker_db_master_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_LENGTH = 12
    private const val INT_BYTES = 4
  }
}

/**
 * Generates and persists a random 256-bit SQLCipher passphrase wrapped with [MasterKeyCipher].
 * Stored inside [noBackupDir] so Android Backup never uploads the wrapped key material.
 */
class KeystoreKeyManager(
  private val keyFile: File,
  private val masterCipher: MasterKeyCipher,
  private val secureRandom: SecureRandom = SecureRandom(),
) {

  val isHardwareKeystoreBacked: Boolean
    get() = masterCipher.isHardwareKeystoreBacked

  @Synchronized
  fun getOrCreatePassphrase(): ByteArray {
    if (keyFile.exists() && keyFile.length() > 0L) {
      val wrapped = keyFile.readBytes()
      return masterCipher.decrypt(wrapped)
    }

    val rawKey = ByteArray(PASSPHRASE_BYTE_LENGTH)
    secureRandom.nextBytes(rawKey)
    return try {
      val wrapped = masterCipher.encrypt(rawKey)
      keyFile.parentFile?.mkdirs()
      keyFile.writeBytes(wrapped)
      rawKey.copyOf()
    } finally {
      rawKey.fill(0)
    }
  }

  fun hasExistingKey(): Boolean = keyFile.exists() && keyFile.length() > 0L

  companion object {
    const val KEY_FILE_NAME = "birr_vault_key.bin"
    const val PASSPHRASE_BYTE_LENGTH = 32
  }
}
