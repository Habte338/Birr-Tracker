package com.example

import com.example.domain.model.ParseConfidence
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.parser.BoaParser
import com.example.domain.parser.ParseResult
import com.example.domain.parser.SmsFixturesCatalog
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoaParserTest {

  private val parser = BoaParser()

  @Test
  fun `parses fixture 5 BOA credit by Ar Tele Birr as OWN_ACCOUNT_TRANSFER`() {
    val fixture = SmsFixturesCatalog.realFixtures[4]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("3000.00"), draft.amount)
    assertEquals("1*****03", draft.accountMasked)
    assertEquals("A/r Tele Birr", draft.counterpartyName)
    assertEquals("FT25077ABCD1", draft.referenceId)
    assertEquals(BigDecimal("14250.00"), draft.balanceAfter)
    assertEquals(TransactionType.OWN_ACCOUNT_TRANSFER, draft.type)
    assertTrue(draft.isExplicitInternalTransfer)
    assertEquals(fixture.receivedAtMillis, draft.timestamp)
  }

  @Test
  fun `parses fixture 6 BOA debit with null counterparty and requires category prompt`() {
    val fixture = SmsFixturesCatalog.realFixtures[5]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("450.00"), draft.amount)
    assertEquals(TransactionType.EXPENSE, draft.type)
    assertNull(draft.counterpartyName)
    assertTrue(draft.needsReview)
    assertEquals("FT25078EFGH2", draft.referenceId)
    assertEquals(BigDecimal("13800.00"), draft.balanceAfter)
  }

  @Test
  fun `parses regular BOA credit from external person as INCOME without review`() {
    val sms =
      "Dear Abebe, your account 1*****03 was credited with ETB 5,600.00 by Hana Girma. Available Balance: ETB 19,400.00. Receipt: https://cs.bankofabyssinia.com/slip/?trx=FT25080XYZ9"
    val result = parser.parse("BOA", sms, 1_742_410_000_000L, UserIdentityConfig())
    val draft = (result as ParseResult.Success).draft

    assertEquals(TransactionType.INCOME, draft.type)
    assertEquals("Hana Girma", draft.counterpartyName)
    assertEquals(BigDecimal("5600.00"), draft.amount)
    assertFalse(draft.needsReview)
  }

  @Test
  fun `handles BOA debit without receipt URL or balance cleanly with MEDIUM confidence`() {
    val sms = "Dear Abebe, your account 1*****03 was debited with ETB 125.00."
    val result = parser.parse("Bank of Abyssinia", sms, 1_742_420_000_000L, UserIdentityConfig())
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("125.00"), draft.amount)
    assertNull(draft.balanceAfter)
    assertNull(draft.referenceId)
    assertEquals(ParseConfidence.MEDIUM, draft.parseConfidence)
    assertTrue(draft.needsReview)
  }

  @Test
  fun `ignores BOA OTP or promo and returns Unparsed on invalid amount`() {
    val otp = "Bank of Abyssinia: Your OTP verification code is 774122."
    assertTrue(parser.parse("BOA", otp, 1L, UserIdentityConfig()) is ParseResult.Ignored)

    val badAmount = "Dear Abebe, your account 1*****03 was debited with ETB NOTANUMBER."
    assertTrue(parser.parse("BOA", badAmount, 1L, UserIdentityConfig()) is ParseResult.Unparsed)
  }
}
