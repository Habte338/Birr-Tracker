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
import com.example.core.security.NotificationSettingsConfig
import com.example.data.ai.SmartTransactionTextParser
import com.example.data.sms.DetectedSenderSummary
import com.example.domain.categorization.PeopleDirectoryCalculator
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.notifications.SummaryCalculator
import com.example.domain.notifications.SummaryPeriod
import com.example.ui.phase2.DetectSendersTab
import com.example.ui.phase2.Phase2ActionState
import com.example.ui.phase2.Phase2UiState
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase3.RulesSettingsTab
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrTrackerTheme
import java.math.BigDecimal
import java.time.ZonedDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class SmartFeaturesAndNotificationsTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val sampleCategories =
    listOf(
      Category(id = 1L, name = "Food", iconKey = "restaurant", colorHex = 0xFF00AA00, isSystem = true),
      Category(id = 2L, name = "Salary", iconKey = "payments", colorHex = 0xFF00AA00, isSystem = true),
      Category(id = 3L, name = "Other", iconKey = "category", colorHex = 0xFF888888, isSystem = true),
      Category(id = 4L, name = "Gym", iconKey = "fitness", colorHex = 0xFF0F5C46, isCustom = true),
    )

  private val sampleAccounts =
    listOf(
      Account(
        id = 1L,
        senderType = SenderType.TELEBIRR,
        senderKey = "127",
        accountKey = "TELEBIRR:251911",
        displayName = "Telebirr",
      ),
      Account(
        id = 2L,
        senderType = SenderType.CBE,
        senderKey = "CBE",
        accountKey = "CBE:1000",
        displayName = "CBE",
      ),
    )

  @Test
  fun summaryCalculator_computes_daily_weekly_monthly_and_excludes_own_transfers() {
    val addisZone = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.of(2026, 4, 15, 14, 0, 0, 0, addisZone) // Wednesday
    val nowMillis = now.toInstant().toEpochMilli()
    val mondayMillis = now.minusDays(2).toInstant().toEpochMilli()
    val earlierMonthMillis = ZonedDateTime.of(2026, 4, 2, 10, 0, 0, 0, addisZone).toInstant().toEpochMilli()
    val prevMonthMillis = ZonedDateTime.of(2026, 3, 25, 10, 0, 0, 0, addisZone).toInstant().toEpochMilli()

    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 1L,
          categoryId = 4L,
          amount = BigDecimal("800.00"),
          fee = BigDecimal("5.00"),
          totalDebited = BigDecimal("805.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          counterpartyName = "Abeba",
          dedupeHash = "h1",
          timestamp = nowMillis - 30_000L,
          rawSender = "127",
        ),
        Transaction(
          id = 2L,
          accountId = 2L,
          categoryId = 2L,
          amount = BigDecimal("5000.00"),
          totalDebited = BigDecimal("5000.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.SMS,
          dedupeHash = "h2",
          timestamp = mondayMillis,
          rawSender = "CBE",
        ),
        Transaction(
          id = 3L,
          accountId = 1L,
          categoryId = 1L,
          amount = BigDecimal("350.00"),
          totalDebited = BigDecimal("350.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          dedupeHash = "h3",
          timestamp = earlierMonthMillis,
          rawSender = "127",
        ),
        Transaction(
          id = 4L,
          accountId = 1L,
          amount = BigDecimal("2000.00"),
          totalDebited = BigDecimal("2000.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          dedupeHash = "h4",
          timestamp = nowMillis,
          rawSender = "127",
          isExcludedFromTotals = true,
        ),
        Transaction(
          id = 5L,
          accountId = 2L,
          categoryId = 1L,
          amount = BigDecimal("999.00"),
          totalDebited = BigDecimal("999.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          dedupeHash = "h5",
          timestamp = prevMonthMillis,
          rawSender = "CBE",
        ),
      )

    val daily = SummaryCalculator.compute(SummaryPeriod.DAILY, txs, sampleCategories, nowMillis)
    assertEquals(1, daily.transactionCount)
    assertEquals(BigDecimal("805.00"), daily.totalExpense)
    assertEquals("Gym", daily.topExpenseCategoryName)

    val weekly = SummaryCalculator.compute(SummaryPeriod.WEEKLY, txs, sampleCategories, nowMillis)
    assertEquals(2, weekly.transactionCount)
    assertEquals(BigDecimal("5000.00"), weekly.totalIncome)
    assertEquals(BigDecimal("805.00"), weekly.totalExpense)
    assertEquals(BigDecimal("4195.00"), weekly.netCashflow)

    val monthly = SummaryCalculator.compute(SummaryPeriod.MONTHLY, txs, sampleCategories, nowMillis)
    assertEquals(3, monthly.transactionCount)
    assertEquals(BigDecimal("1155.00"), monthly.totalExpense)
    assertTrue(daily.toNotificationBody().contains("Gym"))
    assertTrue(daily.toNotificationBody().contains("Day breakdown"))
    assertTrue(weekly.toNotificationBody().contains("By day:"))
    assertTrue(monthly.toNotificationBody().contains("By week:"))

    val cfg =
      com.example.core.security.SecuritySettingsConfig(
        balanceMasked = false,
        maskedBalanceKeys = setOf(com.example.core.security.BalanceMaskKeys.accountKey(1L)),
      )
    assertTrue(cfg.isItemMasked(com.example.core.security.BalanceMaskKeys.accountKey(1L)))
    assertFalse(cfg.isItemMasked(com.example.core.security.BalanceMaskKeys.accountKey(2L)))
  }

  @Test
  fun smartTransactionTextParser_parses_english_amharic_and_user_person_rules() {
    val rules =
      listOf(
        CategoryRule(
          id = 10L,
          pattern = "Abeba",
          matchType = RuleMatchType.COUNTERPARTY_EXACT,
          categoryId = 4L,
          priority = 5,
          isUserLearned = true,
        )
      )

    val abebaDraft =
      SmartTransactionTextParser.parseText(
        rawText = "Paid 800 birr to Abeba from Telebirr",
        categories = sampleCategories,
        accounts = sampleAccounts,
        rules = rules,
      ).getOrThrow()
    assertEquals(TransactionType.EXPENSE, abebaDraft.transactionType)
    assertEquals(BigDecimal("800.00"), abebaDraft.amount)
    assertEquals("Abeba", abebaDraft.counterpartyOrMerchant)
    assertEquals("Gym", abebaDraft.matchedCategoryName)
    assertEquals(1L, abebaDraft.matchedAccountId)

    val amharicDraft =
      SmartTransactionTextParser.parseText(
        rawText = "ከቴሌብር 350 ብር ለምሳ ከፈልኩ",
        categories = sampleCategories,
        accounts = sampleAccounts,
        rules = rules,
      ).getOrThrow()
    assertEquals(TransactionType.EXPENSE, amharicDraft.transactionType)
    assertEquals(BigDecimal("350.00"), amharicDraft.amount)
    assertEquals("Food", amharicDraft.matchedCategoryName)
    assertTrue(amharicDraft.detectedLanguage.contains("Amharic"))

    val incomeDraft =
      SmartTransactionTextParser.parseText(
        rawText = "Received 12,500 birr salary into CBE",
        categories = sampleCategories,
        accounts = sampleAccounts,
        rules = rules,
      ).getOrThrow()
    assertEquals(TransactionType.INCOME, incomeDraft.transactionType)
    assertEquals(BigDecimal("12500.00"), incomeDraft.amount)
    assertEquals("Salary", incomeDraft.matchedCategoryName)
    assertEquals(2L, incomeDraft.matchedAccountId)
  }

  @Test
  fun peopleDirectoryCalculator_groups_abeba_and_links_gym_rule() {
    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 1L,
          categoryId = null,
          amount = BigDecimal("800.00"),
          totalDebited = BigDecimal("800.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          counterpartyName = "Abeba",
          dedupeHash = "a1",
          timestamp = 1_700_000_000_000L,
          rawSender = "127",
        ),
        Transaction(
          id = 2L,
          accountId = 1L,
          categoryId = null,
          amount = BigDecimal("800.00"),
          totalDebited = BigDecimal("800.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          counterpartyName = "abeba",
          dedupeHash = "a2",
          timestamp = 1_700_100_000_000L,
          rawSender = "127",
        ),
      )
    val rules =
      listOf(
        CategoryRule(
          id = 1L,
          pattern = "Abeba",
          matchType = RuleMatchType.COUNTERPARTY_EXACT,
          categoryId = 4L,
          priority = 5,
          isUserLearned = true,
        )
      )

    val directory = PeopleDirectoryCalculator.buildDirectory(txs, sampleCategories, rules)
    assertEquals(1, directory.size)
    assertEquals("Abeba", directory.first().displayName)
    assertEquals(2, directory.first().transactionCount)
    assertEquals(2, directory.first().uncategorizedCount)
    assertEquals("Gym", directory.first().matchedCategory?.name)
  }

  @Test
  fun detectSendersTab_card_click_opens_inspector_and_allows_categorization() {
    var inspectedSender: String? = null
    var boundSenderPair: Pair<String, SenderType>? = null
    var categorizedCatId: Long? = null

    val sampleTx =
      Transaction(
        id = 101L,
        accountId = 1L,
        categoryId = null,
        amount = BigDecimal("800.00"),
        totalDebited = BigDecimal("800.00"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.P2P_TRANSFER,
        source = TransactionSource.SMS,
        counterpartyName = "Abeba",
        dedupeHash = "tx101",
        timestamp = 1_700_000_000_000L,
        rawSender = "127",
        needsReview = true,
      )

    composeTestRule.setContent {
      var inspectingAddress by remember { mutableStateOf<String?>(null) }
      BirrTrackerTheme {
        DetectSendersTab(
          state =
            Phase2UiState(
              accounts = sampleAccounts,
              categories = sampleCategories,
              transactions = listOf(sampleTx),
              actions =
                Phase2ActionState(
                  detectedSenders =
                    listOf(
                      DetectedSenderSummary(
                        address = "127",
                        messageCount = 4,
                        latestTimestampMillis = 1_700_000_000_000L,
                        samplePreviewRedacted = "You have paid ETB •••.•• to Abeba",
                      )
                    ),
                  inspectingSenderAddress = inspectingAddress,
                ),
            ),
          onDetectSenders = {},
          onBindSender = { addr, target -> boundSenderPair = addr to target },
          onAddOwnPhone = {},
          onRemoveOwnPhone = {},
          onAddOwnName = {},
          onRemoveOwnName = {},
          onInspectSender = { addr ->
            inspectedSender = addr
            inspectingAddress = addr
          },
          onCloseSenderInspector = { inspectingAddress = null },
          onCategorizeTransaction = { _, catId, _, _, _ -> categorizedCatId = catId },
        )
      }
    }

    composeTestRule.onNodeWithTag("bind_telebirr_127").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("127" to SenderType.TELEBIRR, boundSenderPair)

    composeTestRule.onNodeWithTag("detected_sender_card_127").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("127", inspectedSender)
    composeTestRule.onNodeWithTag("sender_inspector_sheet").assertIsDisplayed()

    // Click imported transaction inside sender sheet to open category sheet & save Gym
    composeTestRule.onNodeWithTag("sender_tx_item_101").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pick_category_4").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("save_tx_detail_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(4L, categorizedCatId)
  }

  @Test
  fun rulesSettingsTab_creates_gym_category_inline_and_maps_abeba_to_gym() {
    var createdCategoryName: String? = null
    var savedPersonName: String? = null
    var savedCatId: Long? = null

    val abebaTx =
      Transaction(
        id = 11L,
        accountId = 1L,
        categoryId = null,
        amount = BigDecimal("800.00"),
        totalDebited = BigDecimal("800.00"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.P2P_TRANSFER,
        source = TransactionSource.SMS,
        counterpartyName = "Abeba",
        dedupeHash = "ab1",
        timestamp = 1_700_000_000_000L,
        rawSender = "127",
      )

    composeTestRule.setContent {
      var cats by remember {
        mutableStateOf(sampleCategories.filter { it.name != "Gym" })
      }
      val directory =
        remember(cats) {
          PeopleDirectoryCalculator.buildDirectory(listOf(abebaTx), cats, emptyList())
        }
      BirrTrackerTheme {
        RulesSettingsTab(
          state =
            BirrTrackerUiState(
              accounts = sampleAccounts,
              categories = cats,
              allTransactions = listOf(abebaTx),
              peopleDirectory = directory,
            ),
          onCreateRule = { _, _, _, _ -> },
          onCreateCustomCategory = {},
          onCreateCategoryAndSelect = { name, cb ->
            createdCategoryName = name
            val newCat = Category(id = 99L, name = name, iconKey = "label", colorHex = 0xFF0F5C46, isCustom = true)
            cats = cats + newCat
            cb(99L)
          },
          onAssignPersonCategory = { personName, catId, _, _ ->
            savedPersonName = personName
            savedCatId = catId
          },
          onToggleRule = { _, _ -> },
          onDeleteRule = {},
          onRerunRules = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("rules_list").performScrollToNode(hasTestTag("person_row_abeba"))
    composeTestRule.onNodeWithTag("person_row_abeba").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("person_inline_new_cat_chip").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("person_inline_cat_input").performTextInput("Gym")
    composeTestRule.onNodeWithTag("person_inline_cat_create_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Gym", createdCategoryName)

    composeTestRule.onNodeWithTag("person_save_mapping_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("Abeba", savedPersonName)
    assertEquals(99L, savedCatId)
  }

  @Test
  fun securitySettingsTab_renders_auto_scan_and_summary_notification_toggles() {
    var autoScanToggled: Boolean? = null
    var dailyToggled: Boolean? = null
    var triggeredPeriod: SummaryPeriod? = null

    val state =
      BirrTrackerUiState(
        notificationSettings = NotificationSettingsConfig(autoScanOnOpenEnabled = true, dailySummaryEnabled = false),
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        SecuritySettingsTab(
          state = state,
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = {},
          onLockNow = {},
          onToggleAutoScanOnOpen = { autoScanToggled = it },
          onToggleDailySummary = { dailyToggled = it },
          onSendSummaryNow = { period ->
            triggeredPeriod = period
            "Daily summary posted"
          },
        )
      }
    }

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("notifications_summaries_card"))
    composeTestRule.onNodeWithTag("notifications_summaries_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("auto_scan_switch"))
    composeTestRule.onNodeWithTag("auto_scan_switch").performClick()
    composeTestRule.waitForIdle()
    assertEquals(false, autoScanToggled)

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("daily_summary_switch"))
    composeTestRule.onNodeWithTag("daily_summary_switch").performClick()
    composeTestRule.waitForIdle()
    assertEquals(true, dailyToggled)

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("preview_daily_summary_chip"))
    composeTestRule.onNodeWithTag("preview_daily_summary_chip").performClick()
    composeTestRule.waitForIdle()
    assertEquals(SummaryPeriod.DAILY, triggeredPeriod)
    composeTestRule.onNodeWithText("Daily summary posted").assertIsDisplayed()
  }
}
