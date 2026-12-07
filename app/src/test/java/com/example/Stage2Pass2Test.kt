package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.core.security.SecuritySettingsConfig
import com.example.domain.categorization.NameSuggestionHelper
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.EqubGroup
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.ui.features.SettingsHubScreen
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.phase3.LedgerFilterState
import com.example.ui.phase3.LedgerTab
import com.example.ui.phase3.ManualTransactionDialog
import com.example.ui.phase3.MoneyPlanDestination
import com.example.ui.theme.BirrTrackerTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Stage2Pass2Test {

  @get:Rule val composeTestRule = createComposeRule()

  private fun sampleTransactions(): List<Transaction> =
    listOf(
      Transaction(
        id = 1L,
        accountId = 10L,
        categoryId = 100L,
        amount = BigDecimal("1250.50"),
        totalDebited = BigDecimal("1250.50"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.P2P_TRANSFER,
        counterpartyName = "Abeba Tadesse",
        notes = "Weekly gym membership",
        dedupeHash = "h1",
        timestamp = 1_700_000_000_000L,
        rawSender = "Telebirr",
      ),
      Transaction(
        id = 2L,
        accountId = 11L,
        categoryId = 101L,
        amount = BigDecimal("450.00"),
        totalDebited = BigDecimal("450.00"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.MERCHANT,
        billerName = "Shoa Supermarket",
        notes = "Groceries and coffee",
        dedupeHash = "h2",
        timestamp = 1_700_050_000_000L,
        rawSender = "CBE",
      ),
      Transaction(
        id = 3L,
        accountId = 10L,
        categoryId = null,
        amount = BigDecimal("5000.00"),
        totalDebited = BigDecimal("5000.00"),
        type = TransactionType.INCOME,
        subtype = TransactionSubtype.OTHER,
        counterpartyName = "Dawit Mekonnen",
        notes = "Freelance invoice",
        dedupeHash = "h3",
        timestamp = 1_700_100_000_000L,
        rawSender = "Telebirr",
      ),
    )

  @Test
  fun ledgerSearch_matchesNameCounterpartyCategoryNoteAmount_andClearReturnsFullList() {
    val txs = sampleTransactions()
    val categories = mapOf(100L to "Fitness", 101L to "Groceries")
    val accounts = mapOf(10L to "Telebirr Wallet", 11L to "CBE Main")

    // Name / biller
    assertEquals(listOf(2L), LedgerCalculator.filterTransactions(txs, "Shoa", categories, accounts).map { it.id })
    // Counterparty
    assertEquals(listOf(1L), LedgerCalculator.filterTransactions(txs, "abeba", categories, accounts).map { it.id })
    // Category
    assertEquals(listOf(1L), LedgerCalculator.filterTransactions(txs, "fitness", categories, accounts).map { it.id })
    // Note
    assertEquals(listOf(3L), LedgerCalculator.filterTransactions(txs, "invoice", categories, accounts).map { it.id })
    // Amount text (with comma or plain decimal)
    assertEquals(listOf(1L), LedgerCalculator.filterTransactions(txs, "1,250.50", categories, accounts).map { it.id })
    assertEquals(listOf(2L), LedgerCalculator.filterTransactions(txs, "450.00", categories, accounts).map { it.id })

    // Clearing search returns full list
    assertEquals(listOf(1L, 2L, 3L), LedgerCalculator.filterTransactions(txs, "", categories, accounts).map { it.id })
  }

  @Test
  fun ledgerSearchUi_showsNoMatchesAndClearButton_andRestoresQueryToEmpty() {
    val txs = sampleTransactions()
    val categories = mapOf(100L to "Fitness", 101L to "Groceries")
    val accounts = mapOf(10L to "Telebirr Wallet", 11L to "CBE Main")

    composeTestRule.setContent {
      BirrTrackerTheme(reduceMotionOverride = true) {
        var query by remember { mutableStateOf("") }
        val filtered = LedgerCalculator.filterTransactions(txs, query, categories, accounts)
        LedgerTab(
          state =
            BirrTrackerUiState(
              accounts =
                listOf(
                  Account(id = 10L, senderType = SenderType.TELEBIRR, senderKey = "TELEBIRR", accountKey = "tele", displayName = "Telebirr Wallet"),
                ),
              categories = listOf(Category(id = 100L, name = "Fitness", iconKey = "fitness", colorHex = 0xFF10B981)),
              allTransactions = txs,
              filteredTransactions = filtered,
              filter = LedgerFilterState(searchQuery = query),
            ),
          onSelectMonth = {},
          onSelectTypeFilter = {},
          onClearAccountFilter = {},
          onSearchQueryChange = { query = it },
          onCategorizeTransaction = { _, _, _, _, _ -> },
          onSuggestCategoryWithAi = {},
          onConfirmOwnTransfer = {},
          onUndoOwnTransfer = {},
          onAddManualTransaction = { _, _, _, _, _, _, _, _ -> null },
          onStartVoiceRecording = {},
          onStopVoiceRecordingAndParse = {},
          onCancelVoiceRecording = {},
          onParseVoiceText = {},
          onResetVoiceEntry = {},
          onConfirmVoiceEntry = { _, _, _, _, _, _, _ -> null },
          onGoToScanner = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("ledger_search_input"))
    composeTestRule.onNodeWithTag("ledger_search_input").performTextInput("zzzz_nomatch")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("ledger_empty_card"))
    composeTestRule.onNodeWithText("No matches").assertIsDisplayed()
    composeTestRule.onNodeWithTag("empty_clear_search_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("tx_row_1"))
    composeTestRule.onNodeWithTag("tx_row_1").assertIsDisplayed()
  }

  @Test
  fun nameSuggestions_deduplicatesCaseAndSpaces_capsAt5_andAllowsUnmatchedNames() {
    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 1L,
          amount = BigDecimal("100"),
          totalDebited = BigDecimal("100"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.P2P_TRANSFER,
          counterpartyName = "  Abeba   Tadesse ",
          billerName = "Shoa   Market",
          dedupeHash = "a1",
          timestamp = 1L,
          rawSender = "Telebirr",
        ),
        Transaction(
          id = 2L,
          accountId = 1L,
          amount = BigDecimal("200"),
          totalDebited = BigDecimal("200"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.P2P_TRANSFER,
          counterpartyName = "abeba tadesse",
          dedupeHash = "a2",
          timestamp = 2L,
          rawSender = "Telebirr",
        ),
      )
    val loans =
      listOf(
        LoanEntry(id = 1L, personName = "Abel Girma", amount = BigDecimal("500"), direction = LoanDirection.LENT, loanDateMillis = 1L),
        LoanEntry(id = 2L, personName = "Abeni Tesfaye", amount = BigDecimal("500"), direction = LoanDirection.LENT, loanDateMillis = 1L),
      )
    val equbs =
      listOf(
        EqubGroup(id = 1L, name = "Abay Equb", contributionAmount = BigDecimal("1000"), memberCount = 10, payoutTurn = 1, nextDueMillis = 1L),
        EqubGroup(id = 2L, name = "Abdi Circle", contributionAmount = BigDecimal("1000"), memberCount = 10, payoutTurn = 2, nextDueMillis = 1L),
      )
    val rules =
      listOf(
        CategoryRule(id = 1L, pattern = "Abiy Shop", matchType = RuleMatchType.COUNTERPARTY_EXACT, categoryId = 1L),
        CategoryRule(id = 2L, pattern = "Aba Bakery", matchType = RuleMatchType.BILLER, categoryId = 1L),
      )

    val saved = NameSuggestionHelper.buildSavedNames(txs, loans, equbs, rules)
    // Distinct check on Abeba Tadesse (case + extra spaces normalized)
    assertEquals(1, saved.count { it.equals("Abeba Tadesse", ignoreCase = true) })
    assertTrue(saved.contains("Shoa Market"))

    // Prefix/contains match with extra spaces normalized and capped at 5
    val matches = NameSuggestionHelper.filterSuggestions(saved, "  ab ", limit = 5)
    assertEquals(5, matches.size)

    // Unmatched query returns empty list (new name freely accepted)
    val unmatched = NameSuggestionHelper.filterSuggestions(saved, "Totally New Place", limit = 5)
    assertTrue(unmatched.isEmpty())
  }

  @Test
  fun manualDialog_showsUpTo5Suggestions_tapFillsField_andUnmatchedSaves() {
    val saved = listOf("Abeba Tadesse", "Abel Girma", "Abay Equb", "Abdi Circle", "Abiy Shop", "Aba Bakery")
    var savedCounterparty: String? = null

    composeTestRule.setContent {
      BirrTrackerTheme(reduceMotionOverride = true) {
        ManualTransactionDialog(
          accounts = listOf(Account(id = 1L, senderType = SenderType.CUSTOM, senderKey = "CASH", accountKey = "cash", displayName = "Cash Wallet")),
          categories = listOf(Category(id = 1L, name = "Food", iconKey = "food", colorHex = 0xFF10B981)),
          savedNameSuggestions = saved,
          onDismiss = {},
          onCreate = { _, _, _, _, counterparty, _, _, _ ->
            savedCounterparty = counterparty
            null
          },
        )
      }
    }

    composeTestRule.onNodeWithTag("manual_counterparty_input").performScrollTo().performTextInput("Ab")
    composeTestRule.waitForIdle()

    // Capped at 5 chips even though 6 saved names match "Ab"
    composeTestRule.onNodeWithTag("manual_name_suggestions_row").performScrollTo().assertIsDisplayed()
    for (idx in 0 until 5) {
      composeTestRule.onNodeWithTag("manual_name_suggestion_$idx").performScrollTo().assertIsDisplayed()
    }
    composeTestRule.onAllNodesWithTag("manual_name_suggestion_5").assertCountEquals(0)

    // Tapping a suggestion fills the counterparty field
    composeTestRule.onNodeWithTag("manual_name_suggestion_0").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("manual_counterparty_input").assertTextContains("Ab", substring = true)

    // Entering an unmatched name still saves normally
    composeTestRule.onNodeWithTag("manual_counterparty_input").performScrollTo().performTextReplacement("Brand New Vendor")
    composeTestRule.onNodeWithTag("manual_amount_input").performScrollTo().performTextInput("320")
    composeTestRule.onNodeWithTag("save_manual_tx_button").performClick()
    composeTestRule.waitForIdle()

    assertEquals("Brand New Vendor", savedCounterparty)
  }

  @Test
  fun settingsHub_rendersMoneyPlansSectionWithCountsAndRoutes() {
    val navigated = mutableListOf<String>()
    composeTestRule.setContent {
      BirrTrackerTheme(reduceMotionOverride = true) {
        SettingsHubScreen(
          securitySettings = SecuritySettingsConfig(),
          cloudSyncEnabled = true,
          equbCount = 2,
          savingsGoalsCount = 1,
          recurringBillsCount = 3,
          recurringSubscriptionsCount = 0,
          onSelectAnimationMode = {},
          onToggleCloudSync = {},
          onNavigateDestination = { navigated += it },
          onBack = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_section_money_plans"))
    composeTestRule.onNodeWithText("Money plans").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_plan_subscriptions_btn"))
    composeTestRule.onNodeWithText("2 active group(s)").assertIsDisplayed()
    composeTestRule.onNodeWithText("1 goal(s) tracked").assertIsDisplayed()
    composeTestRule.onNodeWithText("3 recurring bill(s)").assertIsDisplayed()
    composeTestRule.onNodeWithText("No subscriptions yet").assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_plan_equb_btn").performClick()
    composeTestRule.onNodeWithTag("settings_plan_savings_btn").performClick()
    composeTestRule.onNodeWithTag("settings_plan_bills_btn").performClick()
    composeTestRule.onNodeWithTag("settings_plan_subscriptions_btn").performClick()
    composeTestRule.waitForIdle()

    assertEquals(listOf("equb", "savings", "recurring", "recurring_subscription_add"), navigated)
  }

  private fun setMoneyPlansHostContent() {
    composeTestRule.setContent {
      BirrTrackerTheme(reduceMotionOverride = true) {
        var destination by remember { mutableStateOf<String?>(null) }
        if (destination == null) {
          SettingsHubScreen(
            securitySettings = SecuritySettingsConfig(),
            cloudSyncEnabled = true,
            equbCount = 0,
            savingsGoalsCount = 0,
            recurringBillsCount = 0,
            recurringSubscriptionsCount = 0,
            onSelectAnimationMode = {},
            onToggleCloudSync = {},
            onNavigateDestination = { destination = it },
            onBack = {},
          )
        } else {
          MoneyPlanDestination(
            destination = destination.orEmpty(),
            extState = ExtendedFeaturesUiState(),
            onCreateEqubGroup = { _, _, _, _, _, _, _, _ -> },
            onLogEqubContribution = { _, _, _, _ -> },
            onMarkEqubPayout = { _, _, _ -> },
            onArchiveEqubGroup = { _, _ -> },
            onDeleteEqubGroup = {},
            onCreateRecurringRule = { _, _, _, _, _, _, _, _, _, _, _ -> },
            onToggleRecurringEnabled = { _, _ -> },
            onLogRecurringNow = {},
            onDeleteRecurringRule = {},
            onCreateSavingsGoal = { _, _, _, _ -> },
            onContributeSavingsGoal = { _, _ -> },
            onDeleteSavingsGoal = {},
            onBack = { destination = null },
          )
        }
      }
    }
  }

  @Test
  fun settingsHub_moneyPlanEqubAdd_opensEqubAddForm() {
    setMoneyPlansHostContent()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_plan_equb_btn"))
    composeTestRule.onNodeWithTag("settings_plan_equb_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("equb_add_form").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create New Equb Group").assertIsDisplayed()
  }

  @Test
  fun settingsHub_moneyPlanSavingsAdd_opensSavingsAddForm() {
    setMoneyPlansHostContent()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_plan_savings_btn"))
    composeTestRule.onNodeWithTag("settings_plan_savings_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("savings_add_form").assertIsDisplayed()
    composeTestRule.onNodeWithText("Create Savings Goal").assertIsDisplayed()
  }

  @Test
  fun settingsHub_moneyPlanBillsAdd_opensRecurringBillAddForm() {
    setMoneyPlansHostContent()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_plan_bills_btn"))
    composeTestRule.onNodeWithTag("settings_plan_bills_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("recurring_add_form").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recurring_add_form_title").assertTextContains("Add Recurring Bill")
    composeTestRule.onNodeWithTag("recurring_type_bill_chip").assertIsSelected()
    composeTestRule.onNodeWithTag("recurring_type_subscription_chip").assertIsNotSelected()
  }

  @Test
  fun settingsHub_moneyPlanSubscriptionsAdd_opensSubscriptionAddForm() {
    setMoneyPlansHostContent()
    composeTestRule.onNodeWithTag("settings_hub_list").performScrollToNode(hasTestTag("settings_plan_subscriptions_btn"))
    composeTestRule.onNodeWithTag("settings_plan_subscriptions_btn").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("recurring_add_form").assertIsDisplayed()
    composeTestRule.onNodeWithTag("recurring_add_form_title").assertTextContains("Add Subscription")
    composeTestRule.onNodeWithTag("recurring_type_subscription_chip").assertIsSelected()
    composeTestRule.onNodeWithTag("recurring_type_bill_chip").assertIsNotSelected()
  }
}
