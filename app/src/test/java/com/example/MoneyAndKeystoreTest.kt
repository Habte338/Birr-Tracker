package com.example

import com.example.core.security.KeystoreKeyManager
import com.example.core.security.MasterKeyCipher
import com.example.domain.model.Money
import java.io.File
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.file.Files
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyAndKeystoreTest {

  @Test
  fun `parseEtb handles thousands separators and whitespace`() {
    assertEquals(BigDecimal("14250.00"), Money.parseEtb("ETB 14,250.00"))
    assertEquals(BigDecimal("1510.35"), Money.parseEtb("1,510.35"))
    assertEquals(BigDecimal("0.03"), Money.parseEtb("  0.03 "))
    assertEquals(BigDecimal("50.00"), Money.parseEtb("50"))
  }

  @Test
  fun `formatEtb renders tabular ETB string without floating point drift`() {
    assertEquals("ETB 1,000.61", Money.formatEtb(BigDecimal("1000.61")))
    assertEquals("+ETB 14,250.00", Money.formatEtb(BigDecimal("14250.00"), includeSign = true))
  }

  @Test
  fun `formatDisplayEtb masks balances cleanly while preserving sign indicator`() {
    assertEquals("ETB 1,000.61", Money.formatDisplayEtb(BigDecimal("1000.61"), masked = false))
    assertEquals("ETB ••••••", Money.formatDisplayEtb(BigDecimal("1000.61"), masked = true))
    assertEquals("+ETB ••••••", Money.formatDisplayEtb(BigDecimal("14250.00"), masked = true, includeSign = true))
    assertEquals("-ETB ••••••", Money.formatDisplayEtb(BigDecimal("-250.00"), masked = true, includeSign = true))
  }

  @Test
  fun `approximatelyEqual respects 0_05 ETB tolerance`() {
    assertTrue(Money.approximatelyEqual(BigDecimal("625.69"), BigDecimal("625.69")))
    assertTrue(Money.approximatelyEqual(BigDecimal("625.69"), BigDecimal("625.71")))
    assertFalse(Money.approximatelyEqual(BigDecimal("625.69"), BigDecimal("626.00")))
  }

  @Test
  fun `keystoreKeyManager generates wraps persists and unwraps 256-bit key`() {
    val tempDir = Files.createTempDirectory("birr_key_test").toFile()
    try {
      val keyFile = File(tempDir, KeystoreKeyManager.KEY_FILE_NAME)
      val cipher = JvmAesGcmTestCipher()
      val manager = KeystoreKeyManager(keyFile = keyFile, masterCipher = cipher)

      assertFalse(manager.hasExistingKey())
      val firstPassphrase = manager.getOrCreatePassphrase()
      assertEquals(KeystoreKeyManager.PASSPHRASE_BYTE_LENGTH, firstPassphrase.size)
      assertTrue(manager.hasExistingKey())

      val reloadedPassphrase = manager.getOrCreatePassphrase()
      assertArrayEquals(firstPassphrase, reloadedPassphrase)
    } finally {
      tempDir.deleteRecursively()
    }
  }

  private class JvmAesGcmTestCipher : MasterKeyCipher {
    override val isHardwareKeystoreBacked: Boolean = false

    private val key: SecretKey =
      KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun encrypt(plaintext: ByteArray): ByteArray {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val encrypted = cipher.doFinal(plaintext)
      return ByteBuffer.allocate(4 + iv.size + encrypted.size)
        .putInt(iv.size)
        .put(iv)
        .put(encrypted)
        .array()
    }

    override fun decrypt(blob: ByteArray): ByteArray {
      val buffer = ByteBuffer.wrap(blob)
      val ivLen = buffer.int
      val iv = ByteArray(ivLen).also { buffer.get(it) }
      val encrypted = ByteArray(buffer.remaining()).also { buffer.get(it) }
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
      return cipher.doFinal(encrypted)
    }
  }
}
