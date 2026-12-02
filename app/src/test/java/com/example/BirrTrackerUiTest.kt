package com.example

import android.app.Application
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.BiometricHardwareStatus
import com.example.core.security.SecuritySettingsConfig
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.report.ReportSnapshotBuilder
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase3.LedgerFilterState
import com.example.ui.phase3.LedgerTab
import com.example.ui.phase3.LedgerTypeFilter
import com.example.ui.phase6.ReportsTab
import com.example.ui.phase7.AppLockScreen
import com.example.ui.phase7.AppLockViewModel
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrTrackerTheme
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class BirrTrackerUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun appLockScreen_keypad_rejects_wrong_pin_and_unlocks_with_correct_pin() {
    val tempDir = Files.createTempDirectory("birr_ui_lock").toFile()
    try {
      val testScope = TestScope(UnconfinedTestDispatcher())
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = testScope,
          produceFile = { File(tempDir, "ui_lock.preferences_pb") },
        )
      val prefs = UserPreferencesRepository(dataStore)
      runBlocking { prefs.saveAppPin("2580", enableAppLock = true) }

      val viewModel = AppLockViewModel(prefs)

      composeTestRule.setContent {
        val lockState by viewModel.uiState.collectAsState()
        BirrTrackerTheme {
          AppLockScreen(
            state = lockState,
            biometricStatus = BiometricHardwareStatus.NO_HARDWARE,
            onDigitPressed = { viewModel.onDigitPressed(it) },
            onBackspace = viewModel::onBackspace,
            onClearPin = viewModel::onClearPin,
            onRequestBiometric = {},
          )
        }
      }
      composeTestRule.waitUntil(timeoutMillis = 3_000L) {
        viewModel.uiState.value.hasLoadedSettings && viewModel.uiState.value.isLocked
      }
      composeTestRule.waitForIdle()

      // Wrong PIN shows error
      repeat(4) { composeTestRule.onNodeWithTag("pin_key_9").performScrollTo().performClick() }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("pin_error_text").performScrollTo().assertIsDisplayed()
      assertTrue(viewModel.uiState.value.isLocked)

      // Correct PIN (2580) unlocks
      listOf('2', '5', '8', '0').forEach { digit ->
        composeTestRule.onNodeWithTag("pin_key_$digit").performScrollTo().performClick()
      }
      composeTestRule.waitForIdle()
      assertFalse(viewModel.uiState.value.isLocked)
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun securitySettingsTab_setPinDialog_validates_mismatch_and_saves_pin() {
    var savedPin: String? = null
    var flagSecureState = true

    val state =
      BirrTrackerUiState(
        securitySettings =
          SecuritySettingsConfig(
            appLockEnabled = false,
            flagSecureEnabled = true,
          )
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        SecuritySettingsTab(
          state = state,
          onSavePin = { pin ->
            savedPin = pin
            null
          },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = { flagSecureState = it },
          onSelectAutoLockTimeout = {},
          onLockNow = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    // Toggle FLAG_SECURE switch
    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("flag_secure_switch"))
    composeTestRule.onNodeWithTag("flag_secure_switch").performClick()
    composeTestRule.waitForIdle()
    assertFalse(flagSecureState)

    // Open Set PIN dialog and validate mismatch
    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("set_pin_btn"))
    composeTestRule.onNodeWithTag("set_pin_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_input").performScrollTo().performTextInput("1234")
    composeTestRule.onNodeWithTag("confirm_pin_input").performScrollTo().performTextInput("1235")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_error").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithText("Cancel").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("set_pin_input").performScrollTo().performTextInput("4567")
    composeTestRule.onNodeWithTag("confirm_pin_input").performScrollTo().performTextInput("4567")
    composeTestRule.onNodeWithTag("save_pin_confirm_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("4567", savedPin)
  }

  @Test
  fun ledgerTab_renders_entries_filters_and_triggers_own_transfer_undo() {
    var searchUpdated = ""
    var undoneTxId: Long? = null
    val account =
      Account(
        id = 1L,
        accountKey = "TELEBIRR:DEFAULT",
        senderType = SenderType.TELEBIRR,
        senderKey = "TELEBIRR",
        displayName = "Telebirr E-Money",
      )
    val food = Category(id = 10L, name = "Food & Dining", iconKey = "restaurant", colorHex = 0xFF15803D)
    val txs =
      listOf(
        Transaction(
          id = 101L,
          accountId = 1L,
          categoryId = 10L,
          amount = BigDecimal("420.00"),
          totalDebited = BigDecimal("420.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          counterpartyName = "Kaldi's Coffee",
          dedupeHash = "ui_tx_1",
          timestamp = 1_741_000_000_000L,
          rawSender = "127",
        ),
        Transaction(
          id = 102L,
          accountId = 1L,
          categoryId = null,
          amount = BigDecimal("1500.00"),
          totalDebited = BigDecimal("1500.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          counterpartyName = "A/r Tele Birr",
          dedupeHash = "ui_tx_2",
          timestamp = 1_741_003_600_000L,
          rawSender = "BOA",
          isExcludedFromTotals = true,
        ),
      )

    val state =
      BirrTrackerUiState(
        accounts = listOf(account),
        categories = listOf(food),
        allTransactions = txs,
        filteredTransactions = txs,
        filter = LedgerFilterState(typeFilter = LedgerTypeFilter.ALL),
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        LedgerTab(
          state = state,
          onSelectMonth = {},
          onSelectTypeFilter = {},
          onClearAccountFilter = {},
          onSearchQueryChange = { searchUpdated = it },
          onCategorizeTransaction = { _, _, _, _, _ -> },
          onSuggestCategoryWithAi = {},
          onConfirmOwnTransfer = {},
          onUndoOwnTransfer = { undoneTxId = it.id },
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
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("ledger_search_input"))
    composeTestRule.onNodeWithTag("ledger_search_input").performTextInput("Kaldi")
    composeTestRule.waitForIdle()
    assertEquals("Kaldi", searchUpdated)

    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("tx_row_101"))
    composeTestRule.onNodeWithTag("tx_row_101").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ledger_list").performScrollToNode(hasTestTag("tx_row_102"))
    composeTestRule.onNodeWithTag("ledger_list").performTouchInput { swipeUp() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tx_row_102").assertIsDisplayed()
    composeTestRule.onNodeWithTag("undo_transfer_102").performClick()
    composeTestRule.waitForIdle()
    assertEquals(102L, undoneTxId)
  }

  @Test
  fun reportsTab_renders_preview_and_triggers_csv_and_pdf_share_actions() {
    var shareCsvClicked = false
    var sharePdfClicked = false
    var includeOwnToggledTo: Boolean? = null

    val accounts =
      listOf(
        Account(
          id = 1L,
          accountKey = "CBE:1000****45",
          senderType = SenderType.CBE,
          senderKey = "CBE",
          maskedNumber = "1000****45",
          displayName = "CBE Main",
          currentBalance = BigDecimal("14250.00"),
        )
      )
    val snapshot =
      ReportSnapshotBuilder.build(
        selectedMonth = YearMonth.of(2025, 3),
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = emptyList(),
        transactions = emptyList(),
      )
    val state =
      BirrTrackerUiState(
        accounts = accounts,
        availableMonths = listOf(YearMonth.of(2025, 3)),
        reportSnapshot = snapshot,
      )

    composeTestRule.setContent {
      BirrTrackerTheme {
        ReportsTab(
          state = state,
          onSelectReportMonth = {},
          onSetIncludeOwnTransfers = { includeOwnToggledTo = it },
          onExportCsvToUri = {},
          onExportPdfToUri = {},
          onPrepareCsvShare = { shareCsvClicked = true },
          onPreparePdfShare = { sharePdfClicked = true },
          onConsumePendingShare = {},
          onClearStatus = {},
          onReportShareError = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_include_own_transfers_switch"))
    composeTestRule.onNodeWithTag("report_include_own_transfers_switch").performClick()
    composeTestRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("save_csv_btn"))
    composeTestRule.onNodeWithTag("save_csv_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_csv_btn").performClick()
    composeTestRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("save_pdf_btn"))
    composeTestRule.onNodeWithTag("save_pdf_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_pdf_btn").performClick()
    composeTestRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_preview_card"))
    composeTestRule.onNodeWithTag("report_preview_card").assertIsDisplayed()
    composeTestRule.waitForIdle()

    assertTrue(shareCsvClicked)
    assertTrue(sharePdfClicked)
    assertEquals(false, includeOwnToggledTo)
  }

  @Test
  fun securitySettings_and_ledger_support_balanceMasking_themeMode_and_amharicLanguage() {
    var toggledMaskCount = 0
    var selectedTheme: AppThemeMode? = null
    var selectedLanguage: AppLanguage? = null

    val maskedState =
      BirrTrackerUiState(
        securitySettings =
          SecuritySettingsConfig(
            balanceMasked = true,
            themeMode = AppThemeMode.DARK,
            appLanguage = AppLanguage.AMHARIC,
          )
      )

    composeTestRule.setContent {
      BirrTrackerTheme(darkTheme = true) {
        SecuritySettingsTab(
          state = maskedState,
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = {},
          onLockNow = {},
          onToggleBalanceMask = { toggledMaskCount++ },
          onSelectThemeMode = { selectedTheme = it },
          onSelectAppLanguage = { selectedLanguage = it },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("appearance_language_card"))
    composeTestRule.onNodeWithTag("balance_masking_switch").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("theme_chip_light").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("lang_chip_en").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, toggledMaskCount)
    assertEquals(AppThemeMode.LIGHT, selectedTheme)
    assertEquals(AppLanguage.ENGLISH, selectedLanguage)
  }

  @Test
  fun accountsTab_eye_toggle_masks_only_selected_account() {
    val acc1 =
      Account(
        id = 1L,
        accountKey = "CBE:1****0631",
        senderType = SenderType.CBE,
        senderKey = "CBE",
        displayName = "CBE Salary",
        currentBalance = BigDecimal("213162.03"),
      )
    val acc2 =
      Account(
        id = 2L,
        accountKey = "TELEBIRR:DEFAULT",
        senderType = SenderType.TELEBIRR,
        senderKey = "127",
        displayName = "Telebirr",
        currentBalance = BigDecimal("9314.17"),
      )

    composeTestRule.setContent {
      var security by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(SecuritySettingsConfig())
      }
      BirrTrackerTheme {
        com.example.ui.phase3.AccountsTab(
          state =
            BirrTrackerUiState(
              accounts = listOf(acc1, acc2),
              totalNetAccountsBalance = BigDecimal("222476.20"),
              securitySettings = security,
            ),
          onRenameAccount = { _, _ -> },
          onVerifyAllBalances = {},
          onOpenAccountTransactions = {},
          onToggleItemBalanceMask = { key ->
            val nextSet =
              if (key in security.maskedBalanceKeys) security.maskedBalanceKeys - key
              else security.maskedBalanceKeys + key
            security = security.copy(maskedBalanceKeys = nextSet)
          },
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("accounts_list").performScrollToNode(hasTestTag("mask_btn_account_1"))
    composeTestRule.onNodeWithTag("mask_btn_account_1").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("account_balance_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("ETB ••••••").assertIsDisplayed()
    composeTestRule.onNodeWithText("ETB 9,314.17").assertIsDisplayed()
  }

  @Test
  fun reportsTab_switches_between_daily_weekly_and_monthly_breakdowns() {
    var selectedPeriod = com.example.domain.report.ReportGroupingPeriod.MONTHLY
    val txTime = 1_742_500_000_000L
    val account =
      Account(
        id = 1L,
        accountKey = "CBE:1****0631",
        senderType = SenderType.CBE,
        senderKey = "CBE",
        displayName = "CBE Main",
      )
    val tx =
      Transaction(
        id = 10L,
        accountId = 1L,
        amount = BigDecimal("1200.00"),
        totalDebited = BigDecimal("1200.00"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.MERCHANT,
        source = TransactionSource.SMS,
        counterpartyName = "Kaldi's Coffee",
        dedupeHash = "rep_10",
        timestamp = txTime,
        rawSender = "CBE",
      )

    composeTestRule.setContent {
      var periodState by remember { mutableStateOf(com.example.domain.report.ReportGroupingPeriod.MONTHLY) }
      val snap =
        remember(periodState) {
          ReportSnapshotBuilder.build(
            selectedMonth = null,
            includeOwnTransfersInRows = true,
            accounts = listOf(account),
            categories = emptyList(),
            transactions = listOf(tx),
            groupingPeriod = periodState,
          )
        }
      BirrTrackerTheme {
        ReportsTab(
          state =
            BirrTrackerUiState(
              accounts = listOf(account),
              reportUiState = com.example.ui.phase3.ReportUiState(groupingPeriod = periodState),
              reportSnapshot = snap,
            ),
          onSelectReportMonth = {},
          onSelectGroupingPeriod = {
            selectedPeriod = it
            periodState = it
          },
          onSetIncludeOwnTransfers = {},
          onExportCsvToUri = {},
          onExportPdfToUri = {},
          onPrepareCsvShare = {},
          onPreparePdfShare = {},
          onConsumePendingShare = {},
          onClearStatus = {},
          onReportShareError = {},
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("report_period_daily").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(com.example.domain.report.ReportGroupingPeriod.DAILY, selectedPeriod)
    composeTestRule.onNodeWithText("Daily Breakdown (Day by Day)").assertIsDisplayed()

    composeTestRule.onNodeWithTag("report_period_weekly").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(com.example.domain.report.ReportGroupingPeriod.WEEKLY, selectedPeriod)
    composeTestRule.onNodeWithText("Weekly Breakdown (Week by Week)").assertIsDisplayed()
  }
}
