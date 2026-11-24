package com.example.ui.phase3

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.phase2.AiProviderSettingsScreen
import com.example.ui.phase2.DetectSendersTab
import com.example.ui.phase2.ReviewSyncAiTab
import com.example.ui.phase2.SmsScannerTab
import com.example.ui.phase5.InsightsAndBudgetsTab
import com.example.ui.phase6.ReportsTab
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrSegmentedPillBar
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Phase3ShellScreen(
  currentUserId: String,
  auth: FirebaseAuth,
  modifier: Modifier = Modifier,
  onLockNow: () -> Unit = {},
  onSuppressNextBackgroundLock: () -> Unit = {},
  viewModel: BirrTrackerViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var ledgerSubTab by rememberSaveable { mutableIntStateOf(0) }
  var insightsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var smsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var rulesSubTab by rememberSaveable { mutableIntStateOf(0) }

  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(currentUserId) {
    viewModel.bindAuthenticatedUser(currentUserId)
  }

  LaunchedEffect(currentUserId, uiState.notificationSettings.autoScanOnOpenEnabled) {
    val hasReadSms =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    viewModel.autoScanIncomingSms(hasReadSms)
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        val hasReadSms =
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.autoScanIncomingSms(hasReadSms)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val navItems =
    listOf(
      Triple(stringResource(R.string.nav_ledger), Icons.AutoMirrored.Filled.ReceiptLong, "tab_ledger"),
      Triple(stringResource(R.string.nav_insights), Icons.Filled.Insights, "tab_insights"),
      Triple(stringResource(R.string.nav_accounts), Icons.Filled.AccountBalanceWallet, "tab_accounts"),
      Triple(stringResource(R.string.nav_scanner), Icons.Filled.Sms, "tab_scanner"),
      Triple(stringResource(R.string.nav_rules_cloud), Icons.Filled.Settings, "tab_rules_cloud"),
    )

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useRail = maxWidth >= 840.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        val greetingName =
          uiState.userIdentityConfig.ownNameAliases.firstOrNull()?.takeIf { it.isNotBlank() }
        TopAppBar(
          title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              if (greetingName != null) {
                Text(
                  text = "Hello, $greetingName",
                  style = MaterialTheme.typography.titleLarge,
                )
              } else {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.titleLarge,
                )
              }
              val alertCount = uiState.dashboardInsights.activeAlertCount
              val reviewCount = uiState.periodSummary.needsReviewCount
              when {
                alertCount > 0 ->
                  Text(
                    text = "$alertCount budget alert(s) active",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                  )
                reviewCount > 0 ->
                  Text(
                    text = "$reviewCount item(s) need category review",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                else ->
                  Text(
                    text = "${uiState.accounts.size} account(s) · ETB ledger",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
              }
            }
          },
          actions = {
            val isMasked = uiState.securitySettings.balanceMasked
            IconButton(
              onClick = viewModel::toggleBalanceMasked,
              modifier = Modifier.testTag("top_bar_mask_balances_btn"),
            ) {
              Icon(
                imageVector = if (isMasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription =
                  stringResource(
                    if (isMasked) R.string.action_unmask_balances else R.string.action_mask_balances
                  ),
              )
            }
            if (uiState.securitySettings.appLockEnabled && uiState.securitySettings.hasPinConfigured) {
              IconButton(
                onClick = onLockNow,
                modifier = Modifier.testTag("top_bar_lock_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Lock,
                  contentDescription = stringResource(R.string.action_lock_now),
                )
              }
            }
            IconButton(
              onClick = {
                scope.launch {
                  withContext(NonCancellable) {
                    viewModel.stopCloudListeners()
                    runCatching {
                      CredentialManager.create(context)
                        .clearCredentialState(ClearCredentialStateRequest())
                    }
                    auth.signOut()
                  }
                }
              },
              modifier = Modifier.testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = stringResource(R.string.action_sign_out),
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            ),
        )
      },
      bottomBar = {
        if (!useRail) {
          Column {
            HorizontalDivider(
              thickness = 1.dp,
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            )
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              navItems.forEachIndexed { index, (label, icon, tag) ->
                NavigationBarItem(
                  selected = selectedTab == index,
                  onClick = { selectedTab = index },
                  icon = { Icon(icon, contentDescription = label) },
                  label = { Text(label, maxLines = 1) },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.primary,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                  modifier = Modifier.testTag(tag),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            navItems.forEachIndexed { index, (label, icon, tag) ->
              NavigationRailItem(
                selected = selectedTab == index,
                onClick = { selectedTab = index },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                modifier = Modifier.testTag(tag),
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val contentModifier = Modifier.widthIn(max = 720.dp).fillMaxSize()
          val phase2Snapshot = uiState.toPhase2Snapshot()

          when (selectedTab) {
            0 ->
              Column(modifier = contentModifier) {
                BirrSegmentedPillBar(
                  options =
                    listOf(
                      Triple(
                        stringResource(R.string.nav_ledger),
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        "ledger_subtab_transactions",
                      ),
                      Triple(
                        stringResource(R.string.nav_cash_log),
                        Icons.Filled.Payments,
                        "ledger_subtab_cash",
                      ),
                      Triple(
                        stringResource(R.string.nav_loans),
                        Icons.Filled.Handshake,
                        "ledger_subtab_loans",
                      ),
                    ),
                  selectedIndex = ledgerSubTab,
                  onSelect = { ledgerSubTab = it },
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                when (ledgerSubTab) {
                  0 ->
                    LedgerTab(
                      state = uiState,
                      onSelectMonth = viewModel::selectMonth,
                      onSelectTypeFilter = viewModel::selectTypeFilter,
                      onClearAccountFilter = { viewModel.selectAccountFilter(null) },
                      onSearchQueryChange = viewModel::updateSearchQuery,
                      onCategorizeTransaction = { tx, categoryId, alwaysApply, customPattern, notes ->
                        viewModel.categorizeTransaction(
                          tx,
                          categoryId,
                          alwaysApply,
                          customPattern,
                          notes,
                        )
                      },
                      onSuggestCategoryWithAi = viewModel::suggestCategoryWithAi,
                      onConfirmOwnTransfer = viewModel::confirmOwnTransfer,
                      onUndoOwnTransfer = viewModel::undoOwnTransfer,
                      onAddManualTransaction = viewModel::addManualTransaction,
                      onStartVoiceRecording = viewModel::startVoiceRecording,
                      onStopVoiceRecordingAndParse = viewModel::stopVoiceRecordingAndParse,
                      onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                      onParseVoiceText = viewModel::parseVoiceText,
                      onResetVoiceEntry = viewModel::resetVoiceEntryState,
                      onConfirmVoiceEntry = viewModel::confirmAndSaveVoiceEntry,
                      onGoToScanner = { selectedTab = 3 },
                      modifier = Modifier.fillMaxSize(),
                      onToggleBalanceMask = viewModel::toggleBalanceMasked,
                      onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                      onOpenPeopleRules = {
                        selectedTab = 4
                        rulesSubTab = 0
                      },
                      onDismissAutoScanBanner = viewModel::dismissAutoScanBanner,
                      onCreateCategoryAndSelect = { name, onCreated ->
                        viewModel.createCustomCategoryAndSelect(name = name, onCreated = onCreated)
                      },
                      onSmartParseManual = viewModel::smartParseDraftForManual,
                      onAssignPersonCategory = { personName, catId, applyPast, applyFuture ->
                        viewModel.assignCategoryToPerson(personName, catId, applyPast, applyFuture)
                      },
                      onFillVoiceOfflineFallback = viewModel::fillVoiceOfflineFallback,
                      onOpenCashLog = { ledgerSubTab = 1 },
                      onOpenLoanLedger = { ledgerSubTab = 2 },
                    )
                  1 ->
                    QuickCashExpenseTab(
                      state = uiState,
                      onLogCashExpense = viewModel::logQuickCashExpense,
                      onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                      modifier = Modifier.fillMaxSize(),
                    )
                  else ->
                    LoanLedgerTab(
                      state = uiState,
                      onAddLoan = viewModel::addLoanEntry,
                      onMarkPaid = viewModel::markLoanAsPaid,
                      onReopenLoan = viewModel::reopenLoan,
                      onDeleteLoan = viewModel::deleteLoan,
                      onSendWeeklyReminderNow = viewModel::sendWeeklyLoanReminderNow,
                      onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                      modifier = Modifier.fillMaxSize(),
                    )
                }
              }

            1 ->
              Column(modifier = contentModifier) {
                SubTabSwitcher(
                  options = listOf("Insights & Budgets", "Reports & Export"),
                  selectedIndex = insightsSubTab,
                  onSelect = { insightsSubTab = it },
                )
                if (insightsSubTab == 0) {
                  InsightsAndBudgetsTab(
                    state = uiState,
                    onSelectInsightsMonth = viewModel::selectInsightsMonth,
                    onSaveBudgetLimit = viewModel::saveBudgetLimit,
                    onDeleteBudget = viewModel::deleteBudget,
                    onDismissAlerts = viewModel::dismissBudgetAlerts,
                    modifier = Modifier.fillMaxSize(),
                    onToggleBalanceMask = viewModel::toggleBalanceMasked,
                    onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                  )
                } else {
                  ReportsTab(
                    state = uiState,
                    onSelectReportMonth = viewModel::selectReportMonth,
                    onSelectGroupingPeriod = viewModel::selectReportGroupingPeriod,
                    onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                    onSetIncludeOwnTransfers = viewModel::setIncludeOwnTransfersInReport,
                    onExportCsvToUri = { uri ->
                      onSuppressNextBackgroundLock()
                      viewModel.exportCsvToUri(uri)
                    },
                    onExportPdfToUri = { uri ->
                      onSuppressNextBackgroundLock()
                      viewModel.exportPdfToUri(uri)
                    },
                    onPrepareCsvShare = {
                      onSuppressNextBackgroundLock()
                      viewModel.prepareCsvShare()
                    },
                    onPreparePdfShare = {
                      onSuppressNextBackgroundLock()
                      viewModel.preparePdfShare()
                    },
                    onConsumePendingShare = viewModel::consumePendingShare,
                    onClearStatus = viewModel::clearReportStatus,
                    onReportShareError = viewModel::setReportError,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
              }

            2 ->
              AccountsTab(
                state = uiState,
                onRenameAccount = viewModel::renameAccount,
                onVerifyAllBalances = viewModel::verifyAllBalanceChains,
                onOpenAccountTransactions = { accountId ->
                  viewModel.selectAccountFilter(accountId)
                  ledgerSubTab = 0
                  selectedTab = 0
                },
                modifier = contentModifier,
                onToggleBalanceMask = viewModel::toggleBalanceMasked,
                onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
              )

            3 ->
              Column(modifier = contentModifier) {
                SubTabSwitcher(
                  options = listOf("Scanner & Lab", "Detect Senders"),
                  selectedIndex = smsSubTab,
                  onSelect = { smsSubTab = it },
                )
                if (smsSubTab == 0) {
                  SmsScannerTab(
                    state = phase2Snapshot,
                    onSelectRange = viewModel::selectScanRange,
                    onScanInbox = viewModel::scanDeviceInbox,
                    onIngestSample = viewModel::ingestSampleOrRawSms,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  DetectSendersTab(
                    state = phase2Snapshot,
                    onDetectSenders = viewModel::detectRecentSenders,
                    onBindSender = viewModel::bindSenderToChannel,
                    onAddOwnPhone = viewModel::addOwnPhoneNumber,
                    onRemoveOwnPhone = viewModel::removeOwnPhoneNumber,
                    onAddOwnName = viewModel::addOwnNameAlias,
                    onRemoveOwnName = viewModel::removeOwnNameAlias,
                    modifier = Modifier.fillMaxSize(),
                    accounts = uiState.accounts,
                    categories = uiState.categories,
                    transactions = uiState.allTransactions,
                    onInspectSender = viewModel::inspectDetectedSender,
                    onCloseSenderInspector = viewModel::closeSenderInspector,
                    onImportSingleSms = viewModel::importSingleSmsMessage,
                    onImportAllFromSender = viewModel::importAllFromSender,
                    onCategorizeTransaction = { tx, categoryId, alwaysApply, customPattern, notes ->
                      viewModel.categorizeTransaction(tx, categoryId, alwaysApply, customPattern, notes)
                    },
                    onSuggestCategoryWithAi = viewModel::suggestCategoryWithAi,
                    onConfirmOwnTransfer = viewModel::confirmOwnTransfer,
                    onUndoOwnTransfer = viewModel::undoOwnTransfer,
                    onCreateCategoryAndSelect = { name, onCreated ->
                      viewModel.createCustomCategoryAndSelect(name = name, onCreated = onCreated)
                    },
                    onAddManualFromSms = viewModel::addManualTransaction,
                    onSmartParseManual = viewModel::smartParseDraftForManual,
                  )
                }
              }

            else ->
              Column(modifier = contentModifier) {
                SubTabSwitcher(
                  options = listOf("Rules & Categories", "Cloud Sync & AI", "AI Providers", "Security"),
                  selectedIndex = rulesSubTab,
                  onSelect = { rulesSubTab = it },
                )
                when (rulesSubTab) {
                  0 ->
                    RulesSettingsTab(
                      state = uiState,
                      onCreateRule = viewModel::createRule,
                      onCreateCustomCategory = { name -> viewModel.createCustomCategory(name) },
                      onCreateCategoryAndSelect = { name, onCreated ->
                        viewModel.createCustomCategoryAndSelect(name = name, onCreated = onCreated)
                      },
                      onAssignPersonCategory = { personName, catId, applyPast, applyFuture ->
                        viewModel.assignCategoryToPerson(personName, catId, applyPast, applyFuture)
                      },
                      onToggleRule = viewModel::toggleRule,
                      onDeleteRule = viewModel::deleteRule,
                      onRerunRules = viewModel::rerunRulesOnUncategorized,
                      modifier = Modifier.fillMaxSize(),
                    )
                  1 ->
                    ReviewSyncAiTab(
                      currentUserId = currentUserId,
                      state = phase2Snapshot,
                      onSyncCloud = viewModel::syncLedgerToCloud,
                      onAskGemini = viewModel::askGeminiInsights,
                      onSuggestCategoryWithAi = viewModel::suggestCategoryWithAi,
                      onApplyCategory = viewModel::assignTransactionCategory,
                      activeAiLabel = uiState.activeAiBadgeLabel,
                      onOpenAiSettings = { rulesSubTab = 2 },
                      modifier = Modifier.fillMaxSize(),
                    )
                  2 ->
                    AiProviderSettingsScreen(
                      providerConfigs = uiState.aiProviderConfigs,
                      testResults = uiState.aiKeyTestResults,
                      testingProvider = uiState.testingAiProvider,
                      appCheckStatus = uiState.appCheckStatus,
                      appCheckProbeResult = uiState.appCheckProbeResult,
                      isProbingAppCheck = uiState.isProbingAppCheck,
                      onTestKey = viewModel::testAiProviderKey,
                      onSaveKey = viewModel::saveAiProviderKey,
                      onClearKey = viewModel::clearAiProviderKey,
                      onToggleEnabled = viewModel::setAiProviderEnabled,
                      onMoveProvider = viewModel::moveAiProvider,
                      onProbeAppCheck = viewModel::verifyAppCheckToken,
                      modifier = Modifier.fillMaxSize(),
                    )
                  else ->
                    SecuritySettingsTab(
                      state = uiState,
                      onSavePin = viewModel::configureAppPin,
                      onRemovePin = viewModel::removeAppPin,
                      onToggleAppLock = viewModel::setAppLockEnabled,
                      onToggleBiometric = viewModel::setBiometricUnlockEnabled,
                      onToggleFlagSecure = viewModel::setFlagSecureEnabled,
                      onSelectAutoLockTimeout = viewModel::setAutoLockTimeoutSeconds,
                      onLockNow = onLockNow,
                      modifier = Modifier.fillMaxSize(),
                      onToggleBalanceMask = viewModel::toggleBalanceMasked,
                      onSelectThemeMode = viewModel::setThemeMode,
                      onSelectAppLanguage = viewModel::setAppLanguage,
                      onToggleAutoScanOnOpen = viewModel::setAutoScanOnOpenEnabled,
                      onToggleTransactionAlerts = viewModel::setTransactionAlertsEnabled,
                      onToggleDailySummary = viewModel::setDailySummaryEnabled,
                      onToggleWeeklySummary = viewModel::setWeeklySummaryEnabled,
                      onToggleMonthlySummary = viewModel::setMonthlySummaryEnabled,
                      onSendSummaryNow = viewModel::sendSummaryNotificationNow,
                      onToggleWeeklyLoanReminders = viewModel::setWeeklyLoanRemindersEnabled,
                      onSendLoanReminderNow = viewModel::sendWeeklyLoanReminderNow,
                    )
                }
              }
          }
        }
      }
    }
  }
}

@Composable
private fun SubTabSwitcher(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 6.dp, vertical = 3.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      options.forEachIndexed { index, label ->
        FilterChip(
          selected = selectedIndex == index,
          onClick = { onSelect(index) },
          shape = RoundedCornerShape(12.dp),
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.surface,
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
          border =
            FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = selectedIndex == index,
              borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
              selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            ),
          label = { Text(label) },
          modifier = Modifier.testTag("subtab_${label.lowercase().replace(" ", "_")}"),
        )
      }
    }
  }
}
