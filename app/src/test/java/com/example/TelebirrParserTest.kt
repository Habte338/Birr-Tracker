package com.example

import com.example.domain.model.ParseConfidence
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.parser.ParseResult
import com.example.domain.parser.SmsFixturesCatalog
import com.example.domain.parser.TelebirrParser
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelebirrParserTest {

  private val parser = TelebirrParser()

  @Test
  fun `parses fixture 1 Telebirr P2P received with missing space before To download`() {
    val fixture = SmsFixturesCatalog.realFixtures[0]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("2500.00"), draft.amount)
    assertEquals(BigDecimal("0.00"), draft.fee)
    assertEquals(BigDecimal("0.00"), draft.vatOnFee)
    assertEquals(BigDecimal("9314.17"), draft.balanceAfter)
    assertEquals(TransactionType.INCOME, draft.type)
    assertEquals(TransactionSubtype.P2P_TRANSFER, draft.subtype)
    assertEquals("Dawit Kebede", draft.counterpartyName)
    assertEquals("251911223344", draft.counterpartyAccount)
    assertEquals("CB84X91KL0", draft.referenceId)
    assertEquals("Abebe", draft.suggestedOwnName)
    assertEquals(
      "https://transactioninfo.ethiotelecom.et/receipt/CB84X91KL0",
      draft.receiptUrl,
    )
    val expectedTs =
      LocalDateTime.of(2025, 3, 15, 14, 22, 10)
        .atZone(ZoneId.of("Africa/Addis_Ababa"))
        .toInstant()
        .toEpochMilli()
    assertEquals(expectedTs, draft.timestamp)
  }

  @Test
  fun `parses fixture 2 Telebirr P2P transferred with separate service fee and 15 percent VAT`() {
    val fixture = SmsFixturesCatalog.realFixtures[1]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("1000.00"), draft.amount)
    assertEquals(BigDecimal("5.00"), draft.fee)
    assertEquals(BigDecimal("0.75"), draft.vatOnFee)
    assertEquals(BigDecimal("1005.75"), draft.totalDebited)
    assertEquals(BigDecimal("8308.42"), draft.balanceAfter)
    assertEquals(TransactionType.TRANSFER_OUT, draft.type)
    assertEquals(TransactionSubtype.P2P_TRANSFER, draft.subtype)
    assertEquals("Tigist Haile", draft.counterpartyName)
    assertEquals("CB91M02PQ1", draft.referenceId)
    assertTrue(draft.needsReview)
  }

  @Test
  fun `parses fixture 3 Telebirr package purchase and detects someone else vs own number`() {
    val fixture = SmsFixturesCatalog.realFixtures[2]
    val otherResult =
      parser.parse(
        fixture.senderAddress,
        fixture.rawBody,
        fixture.receivedAtMillis,
        UserIdentityConfig(ownPhoneNumbers = setOf("0911223344")),
      )
    val otherDraft = (otherResult as ParseResult.Success).draft
    assertEquals(BigDecimal("100.00"), otherDraft.amount)
    assertEquals(TransactionSubtype.PACKAGE_PURCHASE, otherDraft.subtype)
    assertEquals("Monthly Voice & Data 2GB", otherDraft.packageName)
    assertEquals("251933445566", otherDraft.beneficiaryPhone)
    assertTrue(otherDraft.isForSomeoneElse)
    assertTrue(otherDraft.needsReview)

    val ownResult =
      parser.parse(
        fixture.senderAddress,
        fixture.rawBody,
        fixture.receivedAtMillis,
        UserIdentityConfig(ownPhoneNumbers = setOf("0933445566")),
      )
    val ownDraft = (ownResult as ParseResult.Success).draft
    assertFalse(ownDraft.isForSomeoneElse)
    assertFalse(ownDraft.needsReview)
  }

  @Test
  fun `parses fixture 4 Telebirr bill payment normalizing space before comma and preserving ampersand`() {
    val fixture = SmsFixturesCatalog.realFixtures[3]
    val result =
      parser.parse(fixture.senderAddress, fixture.rawBody, fixture.receivedAtMillis, UserIdentityConfig())
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("850.00"), draft.amount)
    assertEquals(TransactionType.EXPENSE, draft.type)
    assertEquals(TransactionSubtype.BILL_PAYMENT, draft.subtype)
    assertEquals("Ethiopian Electric Utility & Authority", draft.billerName)
    assertEquals("EEU-882910", draft.billReference)
    assertEquals(BigDecimal("7358.42"), draft.balanceAfter)
  }

  @Test
  fun `handles messy newlines missing balance and biller with comma without bill reference`() {
    val messy =
      """
      Dear   Selam ,
      You have paid ETB 320.50 to Addis & Sons Trading , PLC on 20/03/2025 08:10:05.
      """.trimIndent()
    val result = parser.parse("127", messy, 1_742_447_405_000L, UserIdentityConfig())
    assertTrue(result is ParseResult.Success)
    val draft = (result as ParseResult.Success).draft

    assertEquals(BigDecimal("320.50"), draft.amount)
    assertEquals("Addis & Sons Trading, PLC", draft.billerName)
    assertNull(draft.balanceAfter)
    assertEquals(ParseConfidence.MEDIUM, draft.parseConfidence)
  }

  @Test
  fun `ignores OTP and promo messages from Telebirr`() {
    val otp = "Your Telebirr one-time password OTP is 492811. Do not share this verification code."
    val result = parser.parse("127", otp, 1_742_400_000_000L, UserIdentityConfig())
    assertTrue(result is ParseResult.Ignored)
  }

  @Test
  fun `returns Unparsed for malformed amount or unknown body`() {
    val malformed =
      "Dear Abebe, You have received ETB ABC.00 from Dawit (251911223344) on 15/03/2025 14:22:10."
    assertTrue(parser.parse("127", malformed, 1L, UserIdentityConfig()) is ParseResult.Unparsed)
    assertTrue(parser.parse("127", "System maintenance tonight.", 1L, UserIdentityConfig()) is ParseResult.Unparsed)
  }
}
