package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.repository.AccountRepositoryImpl
import com.example.data.repository.CategoryRepositoryImpl
import com.example.data.repository.TransactionRepositoryImpl
import com.example.domain.categorization.RuleCategorizer
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.model.Account
import com.example.domain.model.Money
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LedgerAndRulesTest {

  private lateinit var context: Context
  private lateinit var database: BirrTrackerDatabase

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
  fun `computePeriodSummary uses exact BigDecimal and excludes OWN_ACCOUNT_TRANSFER`() {
    val mar15 =
      LocalDateTime.of(2025, 3, 15, 10, 0)
        .atZone(ZoneId.of("Africa/Addis_Ababa"))
        .toInstant()
        .toEpochMilli()
    val apr02 =
      LocalDateTime.of(2025, 4, 2, 12, 0)
        .atZone(ZoneId.of("Africa/Addis_Ababa"))
        .toInstant()
        .toEpochMilli()

    val txs =
      listOf(
        Transaction(
          id = 1,
          accountId = 1,
          amount = BigDecimal("14250.00"),
          totalDebited = BigDecimal("14250.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.P2P_TRANSFER,
          dedupeHash = "h1",
          timestamp = mar15,
          rawSender = "CBE",
        ),
        Transaction(
          id = 2,
          accountId = 1,
          amount = BigDecimal("1000.00"),
          fee = BigDecimal("0.50"),
          vatOnFee = BigDecimal("0.08"),
          otherCharges = BigDecimal("0.03"),
          totalDebited = BigDecimal("1000.61"),
          type = TransactionType.TRANSFER_OUT,
          subtype = TransactionSubtype.P2P_TRANSFER,
          dedupeHash = "h2",
          timestamp = mar15 + 1000L,
          rawSender = "CBE",
          needsReview = true,
        ),
        Transaction(
          id = 3,
          accountId = 2,
          amount = BigDecimal("3000.00"),
          totalDebited = BigDecimal("3000.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.P2P_TRANSFER,
          dedupeHash = "h3",
          timestamp = mar15 + 2000L,
          rawSender = "BOA",
          isExcludedFromTotals = true,
        ),
        Transaction(
          id = 4,
          accountId = 1,
          amount = BigDecimal("500.00"),
          totalDebited = BigDecimal("500.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.BILL_PAYMENT,
          dedupeHash = "h4",
          timestamp = apr02,
          rawSender = "127",
        ),
      )

    val marchSummary = LedgerCalculator.computePeriodSummary(txs, YearMonth.of(2025, 3))
    assertEquals(BigDecimal("14250.00"), marchSummary.totalIncome)
    assertEquals(BigDecimal("1000.61"), marchSummary.totalExpense)
    assertEquals(BigDecimal("0.61"), marchSummary.totalFees)
    assertEquals(BigDecimal("13249.39"), marchSummary.netCashflow)
    assertEquals(BigDecimal("3000.00"), marchSummary.excludedTransferTotal)
    assertEquals(2, marchSummary.includedCount)
    assertEquals(1, marchSummary.needsReviewCount)
  }

  @Test
  fun `verifyAccountBalanceChain passes on clean math and catches mismatch`() {
    val account =
      Account(
        id = 1,
        senderType = SenderType.TELEBIRR,
        senderKey = "TELEBIRR",
        accountKey = "TELEBIRR:DEFAULT",
        displayName = "Telebirr",
      )
    val cleanChain =
      listOf(
        Transaction(
          id = 1,
          accountId = 1,
          amount = BigDecimal("2500.00"),
          totalDebited = BigDecimal("2500.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = BigDecimal("9314.17"),
          dedupeHash = "c1",
          timestamp = 1000L,
          rawSender = "127",
        ),
        Transaction(
          id = 2,
          accountId = 1,
          amount = BigDecimal("1000.00"),
          fee = BigDecimal("5.00"),
          vatOnFee = BigDecimal("0.75"),
          totalDebited = BigDecimal("1005.75"),
          type = TransactionType.TRANSFER_OUT,
          subtype = TransactionSubtype.P2P_TRANSFER,
          balanceAfter = BigDecimal("8308.42"),
          dedupeHash = "c2",
          timestamp = 2000L,
          rawSender = "127",
        ),
      )
    val cleanAudit = LedgerCalculator.verifyAccountBalanceChain(account, cleanChain)
    assertFalse(cleanAudit.hasDiscrepancy)
    assertEquals(BigDecimal("8308.42"), cleanAudit.latestBalance)

    val brokenChain =
      cleanChain +
        Transaction(
          id = 3,
          accountId = 1,
          amount = BigDecimal("100.00"),
          totalDebited = BigDecimal("100.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.PACKAGE_PURCHASE,
          balanceAfter = BigDecimal("7900.00"),
          dedupeHash = "c3",
          timestamp = 3000L,
          rawSender = "127",
        )
    val brokenAudit = LedgerCalculator.verifyAccountBalanceChain(account, brokenChain)
    assertTrue(brokenAudit.hasDiscrepancy)
    assertEquals(1, brokenAudit.discrepancies.size)
    assertEquals(BigDecimal("8208.42"), brokenAudit.discrepancies.first().expectedBalance)
  }

  @Test
  fun `account rename rule toggling backfill and transfer undo persist cleanly in Room`() = runTest {
    val seeder = DatabaseSeeder(database.categoryDao(), database.categoryRuleDao())
    seeder.seedIfEmpty()

    val accountRepo = AccountRepositoryImpl(database.accountDao())
    val categoryRepo = CategoryRepositoryImpl(database.categoryDao(), database.categoryRuleDao(), seeder)
    val txRepo = TransactionRepositoryImpl(database.transactionDao(), database.rawSmsDao())
    val categorizer = RuleCategorizer()

    val account =
      accountRepo.getOrCreateAccount(SenderType.CBE, "CBE", "1********5761", "CBE 1********5761")
    accountRepo.renameAccount(account.id, "CBE main")
    assertEquals("CBE main", accountRepo.observeActiveAccounts().first().first().displayName)

    val dining = database.categoryDao().findByName("Food")!!
    val txId =
      txRepo.insertTransaction(
        Transaction(
          accountId = account.id,
          amount = BigDecimal("350.00"),
          totalDebited = BigDecimal("350.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.OTHER,
          counterpartyName = "Kaldi's Coffee",
          dedupeHash = "tx_kaldis_1",
          timestamp = 1_742_500_000_000L,
          rawSender = "CBE",
          isExcludedFromTotals = true,
        )
      )

    // Undo own transfer -> restores EXPENSE and needsReview
    txRepo.updateTransferStatus(
      transactionId = txId,
      newType = TransactionType.EXPENSE,
      categoryId = null,
      excluded = false,
      confirmed = false,
      needsReview = true,
    )
    val undone = database.transactionDao().findById(txId)!!.toDomain()
    assertEquals(TransactionType.EXPENSE, undone.type)
    assertFalse(undone.isExcludedFromTotals)
    assertTrue(undone.needsReview)

    // Add learned rule, match existing tx, then disable rule
    val ruleId =
      categoryRepo.addOrUpdateRule(
        pattern = "Kaldi's Coffee",
        matchType = RuleMatchType.COUNTERPARTY_EXACT,
        categoryId = dining.id,
        priority = 10,
        isUserLearned = true,
      )
    val categories = categoryRepo.observeCategories().first()
    val rules = categoryRepo.observeRules().first()
    assertEquals(dining.id, categorizer.categorizeExistingTransaction(undone, categories, rules))

    categoryRepo.setRuleEnabled(ruleId, false)
    val disabledRules = categoryRepo.observeRules().first()
    assertEquals(null, categorizer.categorizeExistingTransaction(undone, categories, disabledRules))
  }
}
