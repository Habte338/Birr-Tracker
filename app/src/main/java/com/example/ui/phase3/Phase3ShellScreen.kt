package com.example.ui.phase3

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.features.EqubTrackerScreen
import com.example.ui.features.MoreHubScreen
import com.example.ui.features.RecurringBillsScreen
import com.example.ui.features.ReviewQueueScreen
import com.example.ui.features.SavingsGoalsScreen
import com.example.ui.home.HomeTab
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.phase2.AiProviderSettingsScreen
import com.example.ui.phase2.CloudSyncUiState
import com.example.ui.phase2.DetectSendersTab
import com.example.ui.phase2.ReviewSyncAiTab
import com.example.ui.phase2.SmsScannerTab
import com.example.ui.phase5.InsightsAndBudgetsTab
import com.example.ui.phase6.ReportsTab
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrSegmentedPillBar
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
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
  extViewModel: ExtendedFeaturesViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val extState by extViewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var ledgerSubTab by rememberSaveable { mutableIntStateOf(0) }
  var insightsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var smsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var rulesSubTab by rememberSaveable { mutableIntStateOf(0) }
  var moreSubScreen by rememberSaveable { mutableStateOf<String?>(null) }

  var showAddSheet by remember { mutableStateOf(false) }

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

  if (!extState.onboardingCompleted) {
    OnboardingScreen(
      onFinishOnboarding = { extViewModel.setOnboardingCompleted(true) },
      modifier = modifier,
    )
    return
  }

  val navItems =
    listOf(
      Triple("Home", Icons.Filled.Home, "tab_home"),
      Triple("Ledger", Icons.AutoMirrored.Filled.ReceiptLong, "tab_ledger"),
      Triple("Insights", Icons.Filled.Insights, "tab_insights"),
      Triple("More", Icons.Filled.Menu, "tab_more"),
    )

  val pagerState = rememberPagerState(pageCount = { 4 })
  LaunchedEffect(selectedTab) {
    if (pagerState.currentPage != selectedTab) {
      pagerState.animateScrollToPage(selectedTab)
    }
  }
  LaunchedEffect(pagerState.currentPage) {
    if (selectedTab != pagerState.currentPage) {
      selectedTab = pagerState.currentPage
      moreSubScreen = null
    }
  }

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
                contentDescription = null,
              )
            }
            if (uiState.securitySettings.appLockEnabled && uiState.securitySettings.hasPinConfigured) {
              IconButton(
                onClick = onLockNow,
                modifier = Modifier.testTag("top_bar_lock_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Lock,
                  contentDescription = null,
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
                contentDescription = null,
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            ),
        )
      },
      floatingActionButton = {
        FloatingActionButton(
          onClick = { showAddSheet = true },
          containerColor = HeroAccentGold,
          contentColor = HeroOnGold,
          shape = CircleShape,
          modifier = Modifier.testTag("fab_add_entry"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = "Add Entry")
        }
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
                  onClick = {
                    selectedTab = index
                    moreSubScreen = null
                  },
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
                onClick = {
                  selectedTab = index
                  moreSubScreen = null
                },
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
          val tabFillModifier = Modifier.fillMaxSize()

          HorizontalPager(
            state = pagerState,
            modifier = contentModifier,
          ) { page ->
            Column(modifier = tabFillModifier) {
              when (page) {
                0 -> HomeTab(
                  state = uiState,
                  onOpenAccounts = { selectedTab = 2 },
                  onOpenReviewQueue = { moreSubScreen = "review" },
                  onToggleBalanceMask = viewModel::toggleBalanceMasked,
                  onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                  modifier = tabFillModifier,
                )

                1 ->
                  Column(modifier = tabFillModifier) {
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
                            "Loans",
                            Icons.Filled.Insights,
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
                            selectedTab = 3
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

                2 ->
                  Column(modifier = tabFillModifier) {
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

                else -> {
                  when (moreSubScreen) {
                    "security" -> SecuritySettingsTab(
                      state = uiState,
                      onSavePin = viewModel::configureAppPin,
                      onRemovePin = viewModel::removeAppPin,
                      onToggleAppLock = viewModel::setAppLockEnabled,
                      onToggleBiometric = viewModel::setBiometricUnlockEnabled,
                      onToggleFlagSecure = viewModel::setFlagSecureEnabled,
                      onSelectAutoLockTimeout = viewModel::setAutoLockTimeoutSeconds,
                      onLockNow = onLockNow,
                      onToggleBalanceMask = viewModel::toggleBalanceMasked,
                      onSelectThemeMode = viewModel::setThemeMode,
                      onSelectAppLanguage = viewModel::setAppLanguage,
                      calendarMode = extState.calendarMode,
                      onSelectCalendarMode = extViewModel::setCalendarMode,
                      onToggleAutoScanOnOpen = viewModel::setAutoScanOnOpenEnabled,
                      onToggleTransactionAlerts = viewModel::setTransactionAlertsEnabled,
                      onToggleDailySummary = viewModel::setDailySummaryEnabled,
                      onToggleWeeklySummary = viewModel::setWeeklySummaryEnabled,
                      onToggleMonthlySummary = viewModel::setMonthlySummaryEnabled,
                      onSendSummaryNow = viewModel::sendSummaryNotificationNow,
                      onToggleWeeklyLoanReminders = viewModel::setWeeklyLoanRemindersEnabled,
                      onSendLoanReminderNow = viewModel::sendWeeklyLoanReminderNow,
                      modifier = tabFillModifier,
                    )
                    "equb" -> EqubTrackerScreen(
                      state = extState,
                      onCreateGroup = extViewModel::createEqubGroup,
                      onLogContribution = extViewModel::logEqubContribution,
                      onMarkPayout = extViewModel::markEqubPayoutReceived,
                      onArchiveGroup = extViewModel::archiveEqubGroup,
                      onDeleteGroup = extViewModel::deleteEqubGroup,
                      onBack = { moreSubScreen = null },
                      modifier = tabFillModifier,
                    )
                    "recurring" -> RecurringBillsScreen(
                      state = extState,
                      onCreateRule = extViewModel::createRecurringRule,
                      onToggleEnabled = extViewModel::toggleRecurringEnabled,
                      onLogNow = extViewModel::logRecurringNow,
                      onDeleteRule = extViewModel::deleteRecurringRule,
                      onBack = { moreSubScreen = null },
                      modifier = tabFillModifier,
                    )
                    "savings" -> SavingsGoalsScreen(
                      state = extState,
                      onCreateGoal = extViewModel::createSavingsGoal,
                      onContribute = extViewModel::contributeToSavingsGoal,
                      onDeleteGoal = extViewModel::deleteSavingsGoal,
                      onBack = { moreSubScreen = null },
                      modifier = tabFillModifier,
                    )
                    "review" -> ReviewQueueScreen(
                      state = extState,
                      onApprove = extViewModel::approveLowConfidence,
                      onDismiss = extViewModel::dismissLowConfidence,
                      onBack = { moreSubScreen = null },
                      modifier = tabFillModifier,
                    )
                    else -> MoreHubScreen(
                      onNavigateSubFeature = { key ->
                        when (key) {
                          "loans" -> { selectedTab = 1; ledgerSubTab = 2 }
                          "cash" -> { selectedTab = 1; ledgerSubTab = 1 }
                          else -> moreSubScreen = key
                        }
                      },
                      modifier = tabFillModifier,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showAddSheet) {
      ModalBottomSheet(
        onDismissRequest = { showAddSheet = false },
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 32.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Quick Actions & Features", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          FilterChip(
            selected = false,
            onClick = {
              showAddSheet = false
              selectedTab = 1
              ledgerSubTab = 1
            },
            label = { Text("Log Cash Expense") },
            modifier = Modifier.fillMaxWidth(),
          )
          FilterChip(
            selected = false,
            onClick = {
              showAddSheet = false
              selectedTab = 1
              ledgerSubTab = 0
              viewModel.startVoiceRecording()
            },
            label = { Text("Record Voice Entry") },
            modifier = Modifier.fillMaxWidth(),
          )
          FilterChip(
            selected = false,
            onClick = {
              showAddSheet = false
              moreSubScreen = "equb"
              selectedTab = 3
            },
            label = { Text("Equb / Iqub Tracker") },
            modifier = Modifier.fillMaxWidth(),
          )
          FilterChip(
            selected = false,
            onClick = {
              showAddSheet = false
              moreSubScreen = "recurring"
              selectedTab = 3
            },
            label = { Text("Recurring Bills") },
            modifier = Modifier.fillMaxWidth(),
          )
          FilterChip(
            selected = false,
            onClick = {
              showAddSheet = false
              moreSubScreen = "savings"
              selectedTab = 3
            },
            label = { Text("Savings Goals") },
            modifier = Modifier.fillMaxWidth(),
          )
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
