package com.example

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.NotificationSettingsConfig
import com.example.data.local.db.BirrTrackerDatabase
import com.example.data.local.db.entity.LoanEntity
import com.example.data.repository.LoanRepositoryImpl
import com.example.domain.ledger.LoanAndCashCalculator
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase3.LoanLedgerTab
import com.example.ui.phase3.QuickCashExpenseTab
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrTrackerTheme
import java.math.BigDecimal
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class LoansAndQuickCashTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun loanCalculator_computesOpenLentBorrowedOverdue_and_reminderText() {
    val addis = ZoneId.of("Africa/Addis_Ababa")
    val nowMs = ZonedDateTime.of(2026, 4, 20, 10, 0, 0, 0, addis).toInstant().toEpochMilli()
    val twoDaysAgo = ZonedDateTime.of(2026, 4, 18, 10, 0, 0, 0, addis).toInstant().toEpochMilli()
    val threeDaysAhead = ZonedDateTime.of(2026, 4, 23, 10, 0, 0, 0, addis).toInstant().toEpochMilli()
    val yesterday = ZonedDateTime.of(2026, 4, 19, 10, 0, 0, 0, addis).toInstant().toEpochMilli()

    val entries =
      listOf(
        LoanEntry(
          id = 1L,
          personName = "Dawit",
          amount = BigDecimal("2500.00"),
          direction = LoanDirection.LENT,
          loanDateMillis = twoDaysAgo,
          dueDateMillis = twoDaysAgo, // overdue
          isPaid = false,
        ),
        LoanEntry(
          id = 2L,
          personName = "Selam",
          amount = BigDecimal("1000.00"),
          direction = LoanDirection.BORROWED,
          loanDateMillis = twoDaysAgo,
          dueDateMillis = threeDaysAhead, // due within 7 days
          isPaid = false,
        ),
        LoanEntry(
          id = 3L,
          personName = "Hanna",
          amount = BigDecimal("900.00"),
          direction = LoanDirection.LENT,
          loanDateMillis = twoDaysAgo,
          dueDateMillis = yesterday,
          isPaid = true,
          paidAtMillis = nowMs,
        ),
      )

    val summary = LoanAndCashCalculator.computeLoanSummary(entries, nowMs)
    assertEquals(BigDecimal("2500.00"), summary.totalLentOpen)
    assertEquals(BigDecimal("1000.00"), summary.totalBorrowedOpen)
    assertEquals(BigDecimal("1500.00"), summary.netLoanPosition)
    assertEquals(2, summary.openCount)
    assertEquals(1, summary.paidCount)
    assertEquals(1, summary.overdueCount)
    assertEquals(1, summary.dueThisWeekCount)

    val (title, body) = LoanAndCashCalculator.buildWeeklyLoanReminderText(summary.openLoans, nowMs)
    assertTrue(title.contains("2 open"))
    assertTrue(title.contains("1 overdue"))
    assertTrue(body.contains("Dawit"))
    assertTrue(body.contains("Selam"))
  }

  @Test
  fun cashCalculator_computesTodayAndWeekTotals_forCashExpensesOnly() {
    val addis = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.of(2026, 4, 22, 15, 0, 0, 0, addis) // Wednesday
    val nowMs = now.toInstant().toEpochMilli()
    val mondayMs = ZonedDateTime.of(2026, 4, 20, 12, 0, 0, 0, addis).toInstant().toEpochMilli()

    val cashAcc =
      Account(
        id = 5L,
        accountKey = "CUSTOM:CASH",
        senderType = SenderType.CUSTOM,
        senderKey = "CASH",
        displayName = "Cash Wallet",
      )
    val bankAcc =
      Account(
        id = 1L,
        accountKey = "CBE:1000",
        senderType = SenderType.CBE,
        senderKey = "CBE",
        displayName = "CBE Main",
      )

    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 5L,
          amount = BigDecimal("85.00"),
          totalDebited = BigDecimal("85.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = "Coffee & Tea",
          dedupeHash = "c1",
          timestamp = nowMs - 60_000L,
          rawSender = "Cash",
        ),
        Transaction(
          id = 2L,
          accountId = 5L,
          amount = BigDecimal("220.00"),
          totalDebited = BigDecimal("220.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = "Transport",
          dedupeHash = "c2",
          timestamp = mondayMs,
          rawSender = "Cash",
        ),
        Transaction(
          id = 3L,
          accountId = 1L,
          amount = BigDecimal("900.00"),
          totalDebited = BigDecimal("900.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          counterpartyName = "Supermarket",
          dedupeHash = "b1",
          timestamp = nowMs,
          rawSender = "CBE",
        ),
      )

    val cashSummary = LoanAndCashCalculator.computeCashExpenseSummary(txs, listOf(cashAcc, bankAcc), nowMs)
    assertEquals(BigDecimal("85.00"), cashSummary.todayTotal)
    assertEquals(1, cashSummary.todayCount)
    assertEquals(BigDecimal("305.00"), cashSummary.weekTotal)
    assertEquals(2, cashSummary.allCashTransactions.size)
  }

  @Test
  fun roomLoanDaoAndRepository_insert_markPaid_reopen_delete_and_migrationSchema() {
    val context = ApplicationProvider.getApplicationContext<Application>()
    val db =
      Room.inMemoryDatabaseBuilder(context, BirrTrackerDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val repo = LoanRepositoryImpl(db.loanDao())
      runBlocking {
        val insertedId =
          repo.insertLoan(
            LoanEntry(
              personName = "Yohannes",
              amount = BigDecimal("1800.00"),
              direction = LoanDirection.LENT,
              loanDateMillis = 1_750_000_000_000L,
              dueDateMillis = 1_750_600_000_000L,
              isPaid = false,
              notes = "Laptop repair advance",
            )
          )
        assertTrue(insertedId > 0L)

        var list = repo.observeAllLoans().first()
        assertEquals(1, list.size)
        assertFalse(list.first().isPaid)

        repo.markAsPaid(insertedId, 1_750_200_000_000L)
        list = repo.observeAllLoans().first()
        assertTrue(list.first().isPaid)
        assertNotNull(list.first().paidAtMillis)

        repo.markAsOpen(insertedId)
        list = repo.observeAllLoans().first()
        assertFalse(list.first().isPaid)

        val openDirect = repo.getOpenLoansOnce()
        assertEquals(1, openDirect.size)

        repo.deleteLoan(insertedId)
        assertEquals(0, repo.getOpenLoansOnce().size)
      }
      assertEquals(1, BirrTrackerDatabase.MIGRATION_1_2.startVersion)
      assertEquals(2, BirrTrackerDatabase.MIGRATION_1_2.endVersion)
    } finally {
      db.close()
    }
  }

  @Test
  fun loanLedgerTab_addsEntry_sendsWeeklyReminder_and_marksAsPaid() {
    var addedLoan: Pair<String, LoanDirection>? = null
    var paidLoanId: Long? = null
    var reminderTriggered = false

    val existingLoan =
      LoanEntry(
        id = 10L,
        personName = "Abeba",
        amount = BigDecimal("1500.00"),
        direction = LoanDirection.LENT,
        loanDateMillis = System.currentTimeMillis() - 2 * 86_400_000L,
        dueDateMillis = System.currentTimeMillis() + 5 * 86_400_000L,
        isPaid = false,
      )

    composeTestRule.setContent {
      var loansState by remember { mutableStateOf(listOf(existingLoan)) }
      val loanSummary = LoanAndCashCalculator.computeLoanSummary(loansState)
      BirrTrackerTheme {
        LoanLedgerTab(
          state = BirrTrackerUiState(loans = loansState, loanSummary = loanSummary),
          onAddLoan = { name, amt, dir, loanDate, dueDate, notes ->
            addedLoan = name to dir
            loansState =
              loansState +
                LoanEntry(
                  id = 11L,
                  personName = name,
                  amount = BigDecimal(amt),
                  direction = dir,
                  loanDateMillis = loanDate,
                  dueDateMillis = dueDate,
                  notes = notes.ifBlank { null },
                )
            null
          },
          onMarkPaid = { id ->
            paidLoanId = id
            loansState = loansState.map { if (it.id == id) it.copy(isPaid = true) else it }
          },
          onReopenLoan = {},
          onDeleteLoan = {},
          onSendWeeklyReminderNow = {
            reminderTriggered = true
            "Weekly loan reminder posted."
          },
          onToggleItemBalanceMask = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    // Trigger Weekly Reminder
    composeTestRule.onNodeWithTag("loans_list").performScrollToNode(hasTestTag("send_loan_reminder_btn"))
    composeTestRule.onNodeWithTag("send_loan_reminder_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(reminderTriggered)
    composeTestRule.onNodeWithTag("loan_reminder_status").assertIsDisplayed()

    // Mark existing loan as paid
    composeTestRule.onNodeWithTag("loans_list").performScrollToNode(hasTestTag("mark_loan_paid_10"))
    composeTestRule.onNodeWithTag("mark_loan_paid_10").performClick()
    composeTestRule.waitForIdle()
    assertEquals(10L, paidLoanId)

    // Add a borrowed loan entry via dialog
    composeTestRule.onNodeWithTag("loans_list").performScrollToNode(hasTestTag("add_loan_btn"))
    composeTestRule.onNodeWithTag("add_loan_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("loan_dir_borrowed").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("loan_person_input").performScrollTo().performTextInput("Mekdes")
    composeTestRule.onNodeWithTag("loan_amount_input").performScrollTo().performTextInput("750")
    composeTestRule.onNodeWithTag("save_loan_btn").performClick()
    composeTestRule.waitForIdle()

    assertEquals("Mekdes" to LoanDirection.BORROWED, addedLoan)
    composeTestRule.onNodeWithTag("loans_list").performScrollToNode(hasTestTag("loan_card_11"))
    composeTestRule.onNodeWithTag("loan_card_11").assertIsDisplayed()
  }

  @Test
  fun quickCashExpenseTab_selectsPreset_logsExpense_and_updatesDailyTotal() {
    var loggedPreset = ""
    var loggedAmount = ""
    var loggedCategoryId: Long? = null

    val categories =
      listOf(
        Category(id = 1L, name = "Food & Dining", iconKey = "restaurant", colorHex = 0xFF15803D, isSystem = true),
        Category(id = 2L, name = "Transport", iconKey = "directions_car", colorHex = 0xFF0284C7, isSystem = true),
      )

    composeTestRule.setContent {
      var cashTxs by remember { mutableStateOf<List<Transaction>>(emptyList()) }
      val cashAccount =
        Account(
          id = 9L,
          accountKey = "CUSTOM:CASH",
          senderType = SenderType.CUSTOM,
          senderKey = "CASH",
          displayName = "Cash Wallet",
        )
      val cashSummary = LoanAndCashCalculator.computeCashExpenseSummary(cashTxs, listOf(cashAccount))
      BirrTrackerTheme {
        QuickCashExpenseTab(
          state =
            BirrTrackerUiState(
              accounts = listOf(cashAccount),
              categories = categories,
              allTransactions = cashTxs,
              cashExpenseSummary = cashSummary,
            ),
          onLogCashExpense = { amt, presetLabel, catId, notes ->
            loggedAmount = amt
            loggedPreset = presetLabel
            loggedCategoryId = catId
            val decimal = BigDecimal(amt)
            cashTxs =
              cashTxs +
                Transaction(
                  id = 99L,
                  accountId = 9L,
                  categoryId = catId,
                  amount = decimal,
                  totalDebited = decimal,
                  type = TransactionType.EXPENSE,
                  subtype = TransactionSubtype.OTHER,
                  source = TransactionSource.MANUAL,
                  counterpartyName = presetLabel,
                  dedupeHash = "cash_99",
                  timestamp = System.currentTimeMillis(),
                  rawSender = "Cash",
                  notes = notes.ifBlank { presetLabel },
                )
            null
          },
          onToggleItemBalanceMask = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("cash_log_list").performScrollToNode(hasTestTag("cash_preset_transport"))
    composeTestRule.onNodeWithTag("cash_preset_transport").performClick()
    composeTestRule.onNodeWithTag("cash_quick_amount_200").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("log_cash_expense_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals("Transport", loggedPreset)
    assertEquals("200", loggedAmount)
    assertEquals(2L, loggedCategoryId)
    composeTestRule.onNodeWithTag("cash_log_list").performScrollToNode(hasTestTag("cash_daily_total_text"))
    composeTestRule.onNodeWithText("ETB 200.00").assertIsDisplayed()
  }

  @Test
  fun securitySettingsTab_togglesWeeklyLoanReminderAndPreviewChip() {
    var loanToggle: Boolean? = null
    var previewClicked = false

    composeTestRule.setContent {
      BirrTrackerTheme {
        SecuritySettingsTab(
          state =
            BirrTrackerUiState(
              notificationSettings = NotificationSettingsConfig(weeklyLoanRemindersEnabled = true)
            ),
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = {},
          onLockNow = {},
          onToggleWeeklyLoanReminders = { loanToggle = it },
          onSendLoanReminderNow = {
            previewClicked = true
            "Loan reminder previewed"
          },
        )
      }
    }

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("weekly_loan_reminder_switch"))
    composeTestRule.onNodeWithTag("weekly_loan_reminder_switch").performClick()
    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("preview_loan_reminder_chip"))
    composeTestRule.onNodeWithTag("preview_loan_reminder_chip").performClick()
    composeTestRule.waitForIdle()

    assertEquals(false, loanToggle)
    assertTrue(previewClicked)
    composeTestRule.onNodeWithText("Loan reminder previewed").assertIsDisplayed()
  }
}
