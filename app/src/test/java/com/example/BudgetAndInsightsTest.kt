package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.DatabaseSeeder
import com.example.data.notifications.BudgetNotifier
import com.example.data.repository.AccountRepositoryImpl
import com.example.data.repository.BudgetRepositoryImpl
import com.example.data.repository.CategoryRepositoryImpl
import com.example.data.repository.TransactionRepositoryImpl
import com.example.domain.budget.BudgetAlertEvaluator
import com.example.domain.ledger.BudgetAlertLevel
import com.example.domain.ledger.DashboardAnalytics
import com.example.domain.model.Budget
import com.example.domain.model.Category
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
class BudgetAndInsightsTest {

  private lateinit var context: Context
  private lateinit var database: BirrTrackerDatabase

  private val addisZone = ZoneId.of("Africa/Addis_Ababa")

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
  fun `exact BigDecimal threshold evaluation distinguishes below 80, 80 warning, and 100 exceeded`() {
    val limit = BigDecimal("1000.00")
    assertEquals(
      BudgetAlertLevel.NORMAL,
      DashboardAnalytics.evaluateBudgetLevel(BigDecimal("799.99"), limit),
    )
    assertEquals(
      BudgetAlertLevel.WARNING_80,
      DashboardAnalytics.evaluateBudgetLevel(BigDecimal("800.00"), limit),
    )
    assertEquals(
      BudgetAlertLevel.WARNING_80,
      DashboardAnalytics.evaluateBudgetLevel(BigDecimal("999.99"), limit),
    )
    assertEquals(
      BudgetAlertLevel.EXCEEDED_100,
      DashboardAnalytics.evaluateBudgetLevel(BigDecimal("1000.00"), limit),
    )
    assertEquals(
      BudgetAlertLevel.EXCEEDED_100,
      DashboardAnalytics.evaluateBudgetLevel(BigDecimal("1250.50"), limit),
    )
  }

  @Test
  fun `dashboard analytics computes category slices, MoM delta, savings rate, and excludes own transfers`() {
    val march = YearMonth.of(2025, 3)
    val feb10 =
      LocalDateTime.of(2025, 2, 10, 12, 0).atZone(addisZone).toInstant().toEpochMilli()
    val mar05 =
      LocalDateTime.of(2025, 3, 5, 9, 0).atZone(addisZone).toInstant().toEpochMilli()
    val mar12 =
      LocalDateTime.of(2025, 3, 12, 13, 30).atZone(addisZone).toInstant().toEpochMilli()
    val mar20 =
      LocalDateTime.of(2025, 3, 20, 18, 15).atZone(addisZone).toInstant().toEpochMilli()

    val categories =
      listOf(
        Category(id = 1, name = "Food", iconKey = "restaurant", colorHex = 0xFF11AA44),
        Category(id = 2, name = "Transport", iconKey = "directions_car", colorHex = 0xFF2266CC),
        Category(
          id = 3,
          name = "Internal Transfer",
          iconKey = "swap_horiz",
          colorHex = 0xFF555555,
          isInternalTransfer = true,
        ),
      )

    val txs =
      listOf(
        Transaction(
          id = 1,
          accountId = 1,
          categoryId = 1,
          amount = BigDecimal("1000.00"),
          totalDebited = BigDecimal("1000.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          counterpartyName = "Prev Month Store",
          dedupeHash = "feb_1",
          timestamp = feb10,
          rawSender = "127",
        ),
        Transaction(
          id = 2,
          accountId = 1,
          amount = BigDecimal("10000.00"),
          totalDebited = BigDecimal("10000.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.P2P_TRANSFER,
          counterpartyName = "Employer",
          dedupeHash = "mar_inc",
          timestamp = mar05,
          rawSender = "CBE",
        ),
        Transaction(
          id = 3,
          accountId = 1,
          categoryId = 1,
          amount = BigDecimal("800.00"),
          fee = BigDecimal("5.00"),
          totalDebited = BigDecimal("805.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          counterpartyName = "Tomoca",
          dedupeHash = "mar_food",
          timestamp = mar12,
          rawSender = "127",
        ),
        Transaction(
          id = 4,
          accountId = 1,
          categoryId = 2,
          amount = BigDecimal("400.00"),
          totalDebited = BigDecimal("400.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          counterpartyName = "Ride",
          dedupeHash = "mar_ride",
          timestamp = mar20,
          rawSender = "127",
        ),
        Transaction(
          id = 5,
          accountId = 1,
          categoryId = 3,
          amount = BigDecimal("5000.00"),
          totalDebited = BigDecimal("5000.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.P2P_TRANSFER,
          counterpartyName = "Telebirr to BOA",
          dedupeHash = "mar_own",
          timestamp = mar20 + 1000L,
          rawSender = "BOA",
          isExcludedFromTotals = true,
        ),
      )

    val budgets =
      listOf(
        Budget(
          id = 10,
          categoryId = 1,
          yearMonth = "2025-03",
          monthlyLimit = BigDecimal("1000.00"),
        )
      )

    val snapshot =
      DashboardAnalytics.buildDashboardInsights(
        yearMonth = march,
        allTransactions = txs,
        categories = categories,
        budgetsForMonth = budgets,
      )

    assertEquals(BigDecimal("10000.00"), snapshot.summary.totalIncome)
    assertEquals(BigDecimal("1205.00"), snapshot.summary.totalExpense)
    assertEquals(BigDecimal("8795.00"), snapshot.summary.netCashflow)
    assertEquals(21, snapshot.expenseDeltaPercent)
    assertEquals(88, snapshot.savingsRatePercent)
    assertEquals(2, snapshot.categorySlices.size)
    assertEquals("Food", snapshot.categorySlices.first().categoryName)
    assertEquals(BigDecimal("805.00"), snapshot.categorySlices.first().amount)
    assertEquals("Tomoca", snapshot.topMerchants.first().first)
    assertEquals(31, snapshot.dailyTrend.size)
    assertEquals(BigDecimal("805.00"), snapshot.dailyTrend[11].expense)
    assertEquals(1, snapshot.activeAlertCount)
    assertEquals(BudgetAlertLevel.WARNING_80, snapshot.budgetProgressList.first().alertLevel)
  }

  @Test
  fun `budget alert evaluator fires 80 percent then 100 percent alerts once per threshold and resets on limit raise`() =
    runTest {
      val seeder = DatabaseSeeder(database.categoryDao(), database.categoryRuleDao())
      seeder.seedIfEmpty()

      val accountRepo = AccountRepositoryImpl(database.accountDao())
      val categoryRepo =
        CategoryRepositoryImpl(database.categoryDao(), database.categoryRuleDao(), seeder)
      val txRepo = TransactionRepositoryImpl(database.transactionDao(), database.rawSmsDao())
      val budgetRepo = BudgetRepositoryImpl(database.budgetDao())

      val notifiedLevels = mutableListOf<BudgetAlertLevel>()
      val recordingNotifier =
        BudgetNotifier { _, _, _, _, _, _, level -> notifiedLevels += level }
      val evaluator = BudgetAlertEvaluator(budgetRepo, categoryRepo, txRepo, recordingNotifier)

      val account =
        accountRepo.getOrCreateAccount(SenderType.TELEBIRR, "TELEBIRR", null, "Telebirr Wallet")
      val food = database.categoryDao().findByName("Food")!!
      val march = YearMonth.of(2025, 3)
      val ts =
        LocalDateTime.of(2025, 3, 14, 12, 0).atZone(addisZone).toInstant().toEpochMilli()

      budgetRepo.upsertBudgetLimit(food.id, "2025-03", BigDecimal("1000.00"))

      // 700.00 -> below 80%
      txRepo.insertTransaction(
        Transaction(
          accountId = account.id,
          categoryId = food.id,
          amount = BigDecimal("700.00"),
          totalDebited = BigDecimal("700.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          dedupeHash = "b_1",
          timestamp = ts,
          rawSender = "127",
        )
      )
      assertTrue(evaluator.evaluateForMonth(march).isEmpty())

      // +120.00 = 820.00 -> crosses 80% warning once
      txRepo.insertTransaction(
        Transaction(
          accountId = account.id,
          categoryId = food.id,
          amount = BigDecimal("120.00"),
          totalDebited = BigDecimal("120.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          dedupeHash = "b_2",
          timestamp = ts + 1000L,
          rawSender = "127",
        )
      )
      val firstAlerts = evaluator.evaluateForMonth(march)
      assertEquals(1, firstAlerts.size)
      assertEquals(BudgetAlertLevel.WARNING_80, firstAlerts.first().level)
      // Re-evaluating does not fire duplicate 80% notification
      assertTrue(evaluator.evaluateForMonth(march).isEmpty())

      // +200.00 = 1020.00 -> crosses 100% exceeded once
      txRepo.insertTransaction(
        Transaction(
          accountId = account.id,
          categoryId = food.id,
          amount = BigDecimal("200.00"),
          totalDebited = BigDecimal("200.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          dedupeHash = "b_3",
          timestamp = ts + 2000L,
          rawSender = "127",
        )
      )
      val secondAlerts = evaluator.evaluateForMonth(march)
      assertEquals(1, secondAlerts.size)
      assertEquals(BudgetAlertLevel.EXCEEDED_100, secondAlerts.first().level)
      assertEquals(listOf(BudgetAlertLevel.WARNING_80, BudgetAlertLevel.EXCEEDED_100), notifiedLevels)

      // Persist flags verified
      val storedBudget = budgetRepo.observeBudgetsForMonth("2025-03").first().first()
      assertTrue(storedBudget.alert80Triggered)
      assertTrue(storedBudget.alert100Triggered)

      // Raising budget limit to 2000.00 resets flags cleanly
      budgetRepo.upsertBudgetLimit(food.id, "2025-03", BigDecimal("2000.00"))
      val raisedBudget = budgetRepo.observeBudgetsForMonth("2025-03").first().first()
      assertFalse(raisedBudget.alert80Triggered)
      assertFalse(raisedBudget.alert100Triggered)
      assertTrue(evaluator.evaluateForMonth(march).isEmpty())
    }
}
