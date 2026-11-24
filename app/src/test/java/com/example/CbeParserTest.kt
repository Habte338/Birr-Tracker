package com.example

import com.example.domain.model.ParseConfidence
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.parser.CbeParser
import com.example.domain.parser.ParseResult
import com.example.domain.parser.SmsFixturesCatalog
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CbeParserTest {

  private val parser = CbeParser()

  @Test
  fun `parses fixture 7 CBE transfer out with service charge VAT and disaster recovery`() {
    val fixture = SmsFixturesCatalog.realFixtures[6]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("1000.00"), draft.amount)
    assertEquals(BigDecimal("0.50"), draft.fee)
    assertEquals(BigDecimal("0.08"), draft.vatOnFee)
    assertEquals(BigDecimal("0.03"), draft.otherCharges)
    assertEquals(BigDecimal("1000.61"), draft.totalDebited)
    assertEquals(BigDecimal("1192.28"), draft.balanceAfter)
    assertEquals("1********5761", draft.accountMasked)
    assertEquals("1********5687", draft.counterpartyAccount)
    assertEquals("Kebede Alemu", draft.counterpartyName)
    assertEquals("v2-hfHCxO8Bx1QgMUhiUlnd", draft.referenceId)
    assertEquals(TransactionType.TRANSFER_OUT, draft.type)
    assertEquals(TransactionSubtype.P2P_TRANSFER, draft.subtype)
    assertTrue(draft.needsReview)
  }

  @Test
  fun `parses fixture 8 CBE received income cleanly`() {
    val fixture = SmsFixturesCatalog.realFixtures[7]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("14250.00"), draft.amount)
    assertEquals("1********9012", draft.counterpartyAccount)
    assertEquals("Selamawit Tadesse", draft.counterpartyName)
    assertEquals("1********5761", draft.accountMasked)
    assertEquals(BigDecimal("15442.28"), draft.balanceAfter)
    assertEquals("v2-jkL99MpQx2ZaBcDeFgHi", draft.referenceId)
    assertEquals(TransactionType.INCOME, draft.type)
    assertFalse(draft.needsReview)
  }

  @Test
  fun `handles messy newlines and marks own name alias transfer as internal`() {
    val messy =
      """
      Dear   Abebe ,
      You have transferred ETB 2,000.00 from your account 1********5761 to account 1********1111 (Abebe Bikila)
      Service charge ETB 1.00, VAT(15%) 0.15 and Disaster Recovery(5%) 0.05
      """.trimIndent()
    val result =
      parser.parse(
        "CBE",
        messy,
        1_742_430_000_000L,
        UserIdentityConfig(ownNameAliases = setOf("Abebe Bikila")),
      )
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("2000.00"), draft.amount)
    assertEquals(BigDecimal("2001.20"), draft.totalDebited)
    assertEquals(TransactionType.OWN_ACCOUNT_TRANSFER, draft.type)
    assertTrue(draft.isExplicitInternalTransfer)
    assertNull(draft.balanceAfter)
    assertEquals(ParseConfidence.MEDIUM, draft.parseConfidence)
  }

  @Test
  fun `ignores CBE OTP and rejects malformed amounts`() {
    val otp = "CBE Alert: Your one time password is 884411. Expires in 5 minutes."
    assertTrue(parser.parse("CBE", otp, 1L, UserIdentityConfig()) is ParseResult.Ignored)

    val bad = "Dear Abebe, You have received ETB ??? from account 1*2 (X) to your account 1*3."
    assertTrue(parser.parse("CBE", bad, 1L, UserIdentityConfig()) is ParseResult.Unparsed)
  }

  @Test
  fun `parses real user CBE branch credit receipt with port 100 and greeting title`() {
    val sms =
      "Dear Mr Habtamu your Account 1********0631 has been credited by ETHIOPIAN STEEL PLC with ETB 60770.08. Your Current Balance is ETB 213162.03. Thank you for Banking with CBE! for Reciept https://apps.cbe.com.et:100/BranchReceipt/FT262869G6GH&96970631"

    val result = parser.parse("CBE", sms, 1_742_500_000_000L, UserIdentityConfig())
    assertTrue("Expected ParseResult.Success but got $result", result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(TransactionType.INCOME, draft.type)
    assertEquals(BigDecimal("60770.08"), draft.amount)
    assertEquals(BigDecimal("60770.08"), draft.totalDebited)
    assertEquals("ETHIOPIAN STEEL PLC", draft.counterpartyName)
    assertEquals("1********0631", draft.accountMasked)
    assertEquals(BigDecimal("213162.03"), draft.balanceAfter)
    assertEquals("FT262869G6GH", draft.referenceId)
  }

  @Test
  fun `parses real user CBE transfer with compact ETB prefixes, VAT, Disaster Recovery and mbreciept link`() {
    val sms =
      "Dear  Habtamu Teka Gizaw You have successfully transferred ETB400.00 from account 1********5761 to account 1********9396 (Eden Girma Worku). Service charge of ETB 0.50 and VAT(15%) of ETB0.08 and Disaster Recovery(5%) of 0.03 with total of ETB400.61 .Your current balance is ETB28,123.63. Thanks for Banking with CBE. https://mbreciept.cbe.com.et/v2-hfHCxHC3TVWYutDqgCkv  for feedback: https://forms.gle/kGNGQpG3mQCCk3iD6"

    val result = parser.parse("CBE", sms, 1_742_510_000_000L, UserIdentityConfig())
    assertTrue("Expected ParseResult.Success but got $result", result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(TransactionType.TRANSFER_OUT, draft.type)
    assertEquals(BigDecimal("400.00"), draft.amount)
    assertEquals(BigDecimal("0.50"), draft.fee)
    assertEquals(BigDecimal("0.08"), draft.vatOnFee)
    assertEquals(BigDecimal("0.03"), draft.otherCharges)
    assertEquals(BigDecimal("400.61"), draft.totalDebited)
    assertEquals(BigDecimal("28123.63"), draft.balanceAfter)
    assertEquals("1********5761", draft.accountMasked)
    assertEquals("1********9396", draft.counterpartyAccount)
    assertEquals("Eden Girma Worku", draft.counterpartyName)
    assertEquals("v2-hfHCxHC3TVWYutDqgCkv", draft.referenceId)
  }

  @Test
  fun `generic Ethiopian bank parser parses Awash Bank and Dashen Bank SMS messages`() {
    val genericParser = com.example.domain.parser.GenericEthiopianBankParser()
    val awashSms =
      "Dear Habtamu, Your Awash Bank account 0132****8910 has been credited with ETB 12,500.00 from Selamawit Bekele. Available Balance is ETB 45,200.50. Ref: AW88210."
    assertTrue(genericParser.canHandle("AwashBank", awashSms, emptySet()))

    val result = genericParser.parse("AwashBank", awashSms, 1_742_600_000_000L, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft
    assertEquals(TransactionType.INCOME, draft.type)
    assertEquals(BigDecimal("12500.00"), draft.amount)
    assertEquals("0132****8910", draft.accountMasked)
    assertEquals(BigDecimal("45200.50"), draft.balanceAfter)
    assertEquals("AW88210", draft.referenceId)

    val spamSms = "Get 500MB bonus data when you recharge today!"
    assertFalse(genericParser.canHandle("994", spamSms, emptySet()))
  }
}
