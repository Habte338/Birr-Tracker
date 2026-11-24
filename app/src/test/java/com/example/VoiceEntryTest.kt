package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.VoiceDraftJsonParser
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.repository.AccountRepositoryImpl
import com.example.data.repository.TransactionRepositoryImpl
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class VoiceEntryTest {

  private lateinit var context: Context
  private lateinit var database: BirrTrackerDatabase

  private val sampleCategories =
    listOf(
      Category(id = 1, name = "Food", iconKey = "restaurant", colorHex = 0xFF111111),
      Category(id = 2, name = "Transport", iconKey = "directions_car", colorHex = 0xFF222222),
      Category(id = 3, name = "Salary", iconKey = "payments", colorHex = 0xFF333333),
      Category(id = 4, name = "Other", iconKey = "category", colorHex = 0xFF444444),
      Category(
        id = 5,
        name = "Internal Transfer",
        iconKey = "swap_horiz",
        colorHex = 0xFF555555,
        isInternalTransfer = true,
      ),
    )

  private val sampleAccounts =
    listOf(
      Account(
        id = 10,
        senderType = SenderType.CBE,
        senderKey = "CBE",
        maskedNumber = "1********5761",
        accountKey = "CBE:1********5761",
        displayName = "CBE main",
      ),
      Account(
        id = 11,
        senderType = SenderType.TELEBIRR,
        senderKey = "TELEBIRR",
        accountKey = "TELEBIRR:DEFAULT",
        displayName = "Telebirr Wallet",
      ),
      Account(
        id = 12,
        senderType = SenderType.BOA,
        senderKey = "BOA",
        maskedNumber = "2***8891",
        accountKey = "BOA:2***8891",
        displayName = "BOA Checking",
      ),
    )

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    database =
      Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java)
        .allowMainThreadQueries()
        .build()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun `parses English voice expense JSON and auto-detects Telebirr account`() {
    val rawJson =
      """
      {
        "transcript": "Paid 350 birr for lunch at Tomoca from Telebirr",
        "detectedLanguage": "English",
        "amountText": "350.00",
        "transactionType": "EXPENSE",
        "counterpartyOrMerchant": "Tomoca Coffee",
        "categoryName": "Food",
        "accountHint": "Telebirr",
        "notes": "Lunch coffee",
        "confidenceLabel": "HIGH"
      }
      """
        .trimIndent()

    val result = VoiceDraftJsonParser.parseJson(rawJson, sampleCategories, sampleAccounts)
    assertTrue(result.isSuccess)
    val draft = result.getOrThrow()
    assertEquals(BigDecimal("350.00"), draft.amount)
    assertEquals(TransactionType.EXPENSE, draft.transactionType)
    assertEquals(1L, draft.matchedCategoryId)
    assertEquals("Food", draft.matchedCategoryName)
    assertEquals(11L, draft.matchedAccountId)
    assertEquals("Tomoca Coffee", draft.counterpartyOrMerchant)
    assertEquals("HIGH", draft.confidenceLabel)
  }

  @Test
  fun `parses Amharic voice JSON with Amharic account hint and exact BigDecimal`() {
    val rawJson =
      """
      {
        "transcript": "ከቴሌብር ለትራንስፖርት 120 ብር ከፈልኩ",
        "detectedLanguage": "Amharic",
        "amountText": "120",
        "transactionType": "EXPENSE",
        "counterpartyOrMerchant": "Ride",
        "categoryName": "Transport",
        "accountHint": "ቴሌብር",
        "notes": "Transport fare",
        "confidenceLabel": "HIGH"
      }
      """
        .trimIndent()

    val result = VoiceDraftJsonParser.parseJson(rawJson, sampleCategories, sampleAccounts)
    assertTrue(result.isSuccess)
    val draft = result.getOrThrow()
    assertEquals(BigDecimal("120.00"), draft.amount)
    assertEquals("Amharic", draft.detectedLanguage)
    assertEquals(2L, draft.matchedCategoryId)
    assertEquals(11L, draft.matchedAccountId)
  }

  @Test
  fun `parses CBE income with comma amount and handles omitted account hint fallback`() {
    val cbeIncomeJson =
      """
      {
        "transcript": "Received 5,000 birr freelance salary into CBE",
        "detectedLanguage": "English",
        "amountText": "5,000.50",
        "transactionType": "INCOME",
        "counterpartyOrMerchant": "Freelance Client",
        "categoryName": "Salary",
        "accountHint": "CBE",
        "confidenceLabel": "MEDIUM"
      }
      """
        .trimIndent()

    val incomeDraft =
      VoiceDraftJsonParser.parseJson(cbeIncomeJson, sampleCategories, sampleAccounts).getOrThrow()
    assertEquals(BigDecimal("5000.50"), incomeDraft.amount)
    assertEquals(TransactionType.INCOME, incomeDraft.transactionType)
    assertEquals(3L, incomeDraft.matchedCategoryId)
    assertEquals(10L, incomeDraft.matchedAccountId)

    val noAccountJson =
      """
      {
        "transcript": "Bought snacks for 85 birr",
        "detectedLanguage": "English",
        "amountText": "85",
        "transactionType": "EXPENSE",
        "categoryName": "Food",
        "confidenceLabel": "HIGH"
      }
      """
        .trimIndent()

    // With accounts present: defaults to primary Telebirr wallet
    val defaultWithAccounts =
      VoiceDraftJsonParser.parseJson(noAccountJson, sampleCategories, sampleAccounts).getOrThrow()
    assertEquals(11L, defaultWithAccounts.matchedAccountId)

    // With 0 SMS accounts imported yet: leaves matchedAccountId null for Cash Wallet creation
    val noAccounts =
      VoiceDraftJsonParser.parseJson(noAccountJson, sampleCategories, emptyList()).getOrThrow()
    assertNull(noAccounts.matchedAccountId)
  }

  @Test
  fun `rejects invalid or non-positive amounts cleanly`() {
    val zeroAmountJson =
      """{"transcript":"zero","detectedLanguage":"English","amountText":"0.00","transactionType":"EXPENSE","categoryName":"Other"}"""
    val invalidAmountJson =
      """{"transcript":"bad","detectedLanguage":"English","amountText":"abc","transactionType":"EXPENSE","categoryName":"Other"}"""

    assertTrue(
      VoiceDraftJsonParser.parseJson(zeroAmountJson, sampleCategories, sampleAccounts).isFailure
    )
    assertTrue(
      VoiceDraftJsonParser.parseJson(invalidAmountJson, sampleCategories, sampleAccounts).isFailure
    )
  }

  @Test
  fun `saves VOICE transaction with auto-created Cash Wallet when no SMS accounts exist`() =
    runTest {
      val seeder = DatabaseSeeder(database.categoryDao(), database.categoryRuleDao())
      seeder.seedIfEmpty()

      val accountRepo = AccountRepositoryImpl(database.accountDao())
      val txRepo = TransactionRepositoryImpl(database.transactionDao(), database.rawSmsDao())
      val foodCat = database.categoryDao().findByName("Food")!!

      val cashAccount =
        accountRepo.getOrCreateAccount(
          senderType = SenderType.CUSTOM,
          senderKey = "CASH",
          maskedNumber = null,
          defaultDisplayName = "Cash Wallet",
        )
      assertNotNull(cashAccount)
      assertEquals("Cash Wallet", cashAccount.displayName)

      val insertedId =
        txRepo.insertTransaction(
          Transaction(
            accountId = cashAccount.id,
            categoryId = foodCat.id,
            amount = Money.normalizeScale(BigDecimal("350")),
            totalDebited = Money.normalizeScale(BigDecimal("350")),
            type = TransactionType.EXPENSE,
            subtype = TransactionSubtype.OTHER,
            source = TransactionSource.VOICE,
            counterpartyName = "Tomoca Coffee",
            dedupeHash = "voice_test_hash_1",
            timestamp = 1_742_600_000_000L,
            rawSender = "Voice",
            parseConfidence = ParseConfidence.HIGH,
            needsReview = false,
            notes = "ለምሳ",
          )
        )

      val saved = txRepo.observeAllTransactions().first().first { it.id == insertedId }
      assertEquals(TransactionSource.VOICE, saved.source)
      assertEquals(BigDecimal("350.00"), saved.amount)
      assertEquals(foodCat.id, saved.categoryId)
      assertEquals("ለምሳ", saved.notes)
    }
}
