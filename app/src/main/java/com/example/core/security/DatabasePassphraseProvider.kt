package com.example.core.security

/**
 * Provides the raw SQLCipher key bytes.
 *
 * Phase 1–6: backed directly by [KeystoreKeyManager] (unlocks silently).
 * Phase 7: can wrap this provider with a BiometricPrompt / PIN unlock gate without re-keying SQLCipher.
 */
interface DatabasePassphraseProvider {
  fun obtainPassphrase(): ByteArray

  fun isHardwareBacked(): Boolean

  fun isKeyInitialized(): Boolean
}

class KeystoreDatabasePassphraseProvider(
  private val keystoreKeyManager: KeystoreKeyManager,
) : DatabasePassphraseProvider {

  override fun obtainPassphrase(): ByteArray = keystoreKeyManager.getOrCreatePassphrase()

  override fun isHardwareBacked(): Boolean = keystoreKeyManager.isHardwareKeystoreBacked

  override fun isKeyInitialized(): Boolean = keystoreKeyManager.hasExistingKey()
}
