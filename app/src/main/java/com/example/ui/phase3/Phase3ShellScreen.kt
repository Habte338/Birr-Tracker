package com.example.ui.phase3

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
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
import com.example.core.security.AppLanguage
import com.example.domain.categorization.NameSuggestionHelper
import com.example.domain.model.EqubFrequency
import com.example.domain.model.EqubGroup
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringRule
import com.example.domain.model.SavingsGoal
import com.example.domain.model.TransactionType
import com.example.ui.features.AiPrivacyScreen
import com.example.ui.features.EncryptedBackupScreen
import com.example.ui.features.EqubTrackerScreen
import com.example.ui.features.MoreHubScreen
import com.example.ui.features.RecurringBillsScreen
import com.example.ui.features.ReviewQueueScreen
import com.example.ui.features.SavingsGoalsScreen
import com.example.ui.features.SenderSettingsScreen
import com.example.ui.features.SettingsHubScreen
import com.example.ui.home.HomeTab
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.phase2.AiProviderSettingsScreen
import com.example.ui.phase2.DetectSendersTab
import com.example.ui.phase2.PendingAiConfirmation
import com.example.ui.phase2.ReviewSyncAiTab
import com.example.ui.phase2.SmsScannerTab
import com.example.ui.phase4.VoiceEntrySheet
import com.example.ui.phase5.InsightsAndBudgetsTab
import com.example.ui.phase6.ReportsTab
import com.example.ui.phase7.SecuritySettingsTab
import com.example.data.sms.InboxScanRange
import com.example.ui.theme.BirrSegmentedPillBar
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import com.example.widget.BirrSummaryWidgetProvider
import com.google.firebase.auth.FirebaseAuth
import java.math.BigDecimal
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Phase3ShellScreen(
  currentUserId: String,
  auth: FirebaseAuth,
  modifier: Modifier = Modifier,
  onLockNow: () -> Unit = {},
  onSuppressNextBackgroundLock: () -> Unit = {},
  startDestination: String? = null,
  onConsumeStartDestination: () -> Unit = {},
  viewModel: BirrTrackerViewModel = hiltViewModel(),
  extViewModel: ExtendedFeaturesViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val extState by extViewModel.uiState.collectAsStateWithLifecycle()
  val voiceAmplitude by viewModel.voiceAmplitude.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var ledgerSubTab by rememberSaveable { mutableIntStateOf(0) }
  var insightsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var smsSubTab by rememberSaveable { mutableIntStateOf(0) }
  var moreSubScreen by rememberSaveable { mutableStateOf<String?>(null) }
  var moreReturnTarget by rememberSaveable { mutableStateOf<String?>(null) }

  var showAddSheet by remember { mutableStateOf(false) }
  var showQuickManualDialog by remember { mutableStateOf(false) }
  var showQuickVoiceSheet by remember { mutableStateOf(false) }
  var showGuidedFirstImportDialog by rememberSaveable { mutableStateOf(false) }

  // Per-tab hoisted scroll states so scrolling survives tab swipes & sub-tab switches
  val homeListState = rememberLazyListState()
  val ledgerListState = rememberLazyListState()
  val cashListState = rememberLazyListState()
  val loansListState = rememberLazyListState()
  val insightsListState = rememberLazyListState()
  val moreHubListState = rememberLazyListState()
  val securityListState = rememberLazyListState()

  val lifecycleOwner = LocalLifecycleOwner.current
  val isAmharic = uiState.securitySettings.appLanguage == AppLanguage.AMHARIC
  val calendarMode = extState.calendarMode
  val savedNameSuggestions =
    remember(uiState.allTransactions, uiState.loans, extState.equbGroups, uiState.rules) {
      NameSuggestionHelper.buildSavedNames(
        transactions = uiState.allTransactions,
        loans = uiState.loans,
        equbGroups = extState.equbGroups,
        rules = uiState.rules,
      )
    }
  val equbActiveCount = remember(extState.equbGroups) { extState.equbGroups.count { !it.isArchived } }
  val savingsGoalsCount = extState.savingsGoals.size
  val (recurringSubscriptionsCount, recurringBillsCount) =
    remember(extState.recurringRules) {
      val subs =
        extState.recurringRules.count { rule ->
          val haystack = "${rule.title} ${rule.notes.orEmpty()}".lowercase()
          listOf("sub", "netflix", "spotify", "icloud", "youtube", "prime", "dstv", "wifi", "internet", "airtime", "bundle", "membership", "streaming")
            .any { kw -> kw in haystack }
        }
      subs to (extState.recurringRules.size - subs)
    }

  LaunchedEffect(currentUserId) {
    viewModel.bindAuthenticatedUser(currentUserId)
  }

  LaunchedEffect(currentUserId, uiState.notificationSettings.autoScanOnOpenEnabled) {
    val hasReadSms =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    viewModel.autoScanIncomingSms(hasReadSms)
  }

  LaunchedEffect(extState.undoSnackbarEvent) {
    val event = extState.undoSnackbarEvent ?: return@LaunchedEffect
    val result =
      snackbarHostState.showSnackbar(
        message = event.message,
        actionLabel = "UNDO",
        duration = SnackbarDuration.Long,
      )
    if (result == SnackbarResult.ActionPerformed) {
      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
      extViewModel.undoDeletedTransactions(event.deletedTransactionIds)
    } else {
      extViewModel.dismissUndoSnackbar()
    }
  }

  LaunchedEffect(Unit) {
    viewModel.snackbarEvents.collect { msg ->
      snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
    }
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

  LaunchedEffect(startDestination, extState.onboardingCompleted) {
    if (extState.onboardingCompleted && startDestination == BirrSummaryWidgetProvider.DEST_QUICK_CASH) {
      selectedTab = 1
      ledgerSubTab = 1
      moreSubScreen = null
      showAddSheet = false
      showGuidedFirstImportDialog = false
      onConsumeStartDestination()
    }
  }

  val guidedSmsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.selectScanRange(InboxScanRange.LAST_30_DAYS)
        viewModel.scanDeviceInbox()
      }
      selectedTab = 3
      moreReturnTarget = null
      moreSubScreen = "scanner"
      smsSubTab = 0
      showGuidedFirstImportDialog = false
    }

  if (!extState.onboardingCompleted) {
    OnboardingScreen(
      onFinishOnboarding = {
        extViewModel.setOnboardingCompleted(true)
        showGuidedFirstImportDialog = true
      },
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
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val useRail = maxWidth >= 840.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        val greetingName =
          uiState.userIdentityConfig.ownNameAliases.firstOrNull()?.takeIf { it.isNotBlank() }
        Column {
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
                  contentDescription = if (isMasked) "Show balances" else "Hide balances",
                )
              }
              if (uiState.securitySettings.appLockEnabled && uiState.securitySettings.hasPinConfigured) {
                IconButton(
                  onClick = onLockNow,
                  modifier = Modifier.testTag("top_bar_lock_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock app",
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
                  contentDescription = "Sign out",
                )
              }
            },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
              ),
          )
          // Synced Swipe Pager Indicator across all 4 sections
          BoxWithConstraints(
            modifier =
              Modifier.fillMaxWidth()
                .height(3.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
          ) {
            val fraction =
              ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / 4f).coerceIn(0f, 0.75f)
            val widthPx = constraints.maxWidth
            val indicatorOffsetPx = (widthPx * fraction).roundToInt()
            Box(
              modifier =
                Modifier.fillMaxWidth(0.25f)
                  .height(3.dp)
                  .offset { IntOffset(x = indicatorOffsetPx, y = 0) }
                  .background(MaterialTheme.colorScheme.primary)
            )
          }
        }
      },
      floatingActionButton = {
        if (useRail) {
          FloatingActionButton(
            onClick = { showAddSheet = true },
            containerColor = HeroAccentGold,
            contentColor = HeroOnGold,
            shape = CircleShape,
            modifier = Modifier.testTag("fab_add_entry"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = "Add Entry")
          }
        }
      },
      bottomBar = {
        if (!useRail) {
          Column {
            HorizontalDivider(
              thickness = 1.dp,
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            )
            // 5-Slot Bottom Bar: Home, Ledger, Center "+", Insights, More
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              val barItemColors =
                NavigationBarItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.primary,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )

              NavigationBarItem(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                icon = { Icon(navItems[0].second, contentDescription = navItems[0].first) },
                label = { Text(navItems[0].first, maxLines = 1) },
                colors = barItemColors,
                modifier = Modifier.testTag(navItems[0].third),
              )
              NavigationBarItem(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                icon = { Icon(navItems[1].second, contentDescription = navItems[1].first) },
                label = { Text(navItems[1].first, maxLines = 1) },
                colors = barItemColors,
                modifier = Modifier.testTag(navItems[1].third),
              )
              Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
              ) {
                Surface(
                  onClick = { showAddSheet = true },
                  shape = CircleShape,
                  color = HeroAccentGold,
                  contentColor = HeroOnGold,
                  shadowElevation = 4.dp,
                  modifier = Modifier.size(48.dp).testTag("fab_add_entry"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, contentDescription = "Quick Actions & Add Entry")
                  }
                }
              }
              NavigationBarItem(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                icon = { Icon(navItems[2].second, contentDescription = navItems[2].first) },
                label = { Text(navItems[2].first, maxLines = 1) },
                colors = barItemColors,
                modifier = Modifier.testTag(navItems[2].third),
              )
              NavigationBarItem(
                selected = selectedTab == 3,
                onClick = {
                  if (selectedTab == 3 && moreSubScreen != null) {
                    moreSubScreen = null
                    moreReturnTarget = null
                  } else {
                    selectedTab = 3
                  }
                },
                icon = { Icon(navItems[3].second, contentDescription = navItems[3].first) },
                label = { Text(navItems[3].first, maxLines = 1) },
                colors = barItemColors,
                modifier = Modifier.testTag(navItems[3].third),
              )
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
                  if (index == 3 && selectedTab == 3 && moreSubScreen != null) {
                    moreSubScreen = null
                    moreReturnTarget = null
                  } else {
                    selectedTab = index
                  }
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
                  onOpenAccounts = {
                    moreReturnTarget = null
                    selectedTab = 3
                    moreSubScreen = "accounts"
                  },
                  onOpenReviewQueue = {
                    moreReturnTarget = null
                    selectedTab = 3
                    moreSubScreen = "review"
                  },
                  onToggleBalanceMask = viewModel::toggleBalanceMasked,
                  onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                  calendarMode = calendarMode,
                  isAmharic = isAmharic,
                  listState = homeListState,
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
                          onGoToScanner = {
                            moreReturnTarget = null
                            selectedTab = 3
                            moreSubScreen = "scanner"
                          },
                          modifier = Modifier.fillMaxSize(),
                          onToggleBalanceMask = viewModel::toggleBalanceMasked,
                          onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                          onOpenPeopleRules = {
                            moreReturnTarget = null
                            selectedTab = 3
                            moreSubScreen = "rules"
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
                          calendarMode = calendarMode,
                          isAmharic = isAmharic,
                          usdExchangeRateToEtb = extState.usdExchangeRateToEtb,
                          savedNameSuggestions = savedNameSuggestions,
                          transactionSplitsMap = extState.transactionSplitsMap,
                          voiceAmplitude = voiceAmplitude,
                          listState = ledgerListState,
                          onSaveSplits = extViewModel::saveTransactionSplits,
                          onUpdateTags = extViewModel::updateTransactionTags,
                          onAttachReceipt = extViewModel::attachReceiptPhoto,
                          onRemoveReceipt = extViewModel::removeReceiptPhoto,
                          onSuppressNextBackgroundLock = onSuppressNextBackgroundLock,
                          onDeleteTransaction = { txId -> extViewModel.bulkSoftDelete(listOf(txId)) },
                          onBulkAssignCategory = extViewModel::bulkAssignCategory,
                          onBulkAddTag = extViewModel::bulkAddTag,
                          onBulkSetExcluded = extViewModel::bulkSetExcluded,
                          onBulkSoftDelete = extViewModel::bulkSoftDelete,
                        )
                      1 ->
                        QuickCashExpenseTab(
                          state = uiState,
                          onLogCashExpense = viewModel::logQuickCashExpense,
                          onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                          recentCashCategoryIds = extState.recentCashCategoryIds,
                          listState = cashListState,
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
                          savedNameSuggestions = savedNameSuggestions,
                          listState = loansListState,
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
                        extState = extState,
                        calendarMode = calendarMode,
                        isAmharic = isAmharic,
                        listState = insightsListState,
                      )
                    } else {
                      ReportsTab(
                        state = uiState,
                        onSelectReportMonth = viewModel::selectReportMonth,
                        onSelectGroupingPeriod = viewModel::selectReportGroupingPeriod,
                        onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                        onSetIncludeOwnTransfers = viewModel::setIncludeOwnTransfersInReport,
                        onUpdateReportFilterSpec = viewModel::updateReportFilterSpec,
                        onResetReportFilters = viewModel::resetReportFilters,
                        onSetIncludeTaxSummaryInCsv = viewModel::setIncludeTaxSummaryInCsv,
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
                  val closeSubScreen: () -> Unit = {
                    val backTo = moreReturnTarget
                    moreReturnTarget = null
                    moreSubScreen = backTo
                  }
                  BackHandler(enabled = selectedTab == 3 && moreSubScreen != null) {
                    closeSubScreen()
                  }
                  when (moreSubScreen) {
                    "settings" -> SettingsHubScreen(
                      securitySettings = uiState.securitySettings,
                      cloudSyncEnabled = uiState.cloudSyncEnabled,
                      notificationSettings = uiState.notificationSettings,
                      accounts = uiState.accounts,
                      disabledSendersCount = uiState.disabledSenders.size,
                      ownTransferMatchingEnabled = uiState.ownTransferMatchingEnabled,
                      ledgerDefaultPeriod = uiState.ledgerDefaultPeriod,
                      widgetEnabled = uiState.widgetEnabled,
                      widgetAccountIds = uiState.widgetAccountIds,
                      equbCount = equbActiveCount,
                      savingsGoalsCount = savingsGoalsCount,
                      recurringBillsCount = recurringBillsCount,
                      recurringSubscriptionsCount = recurringSubscriptionsCount,
                      onSelectAnimationMode = viewModel::setAnimationMode,
                      onToggleCloudSync = viewModel::setCloudSyncEnabled,
                      onToggleHaptics = viewModel::setHapticsEnabled,
                      onToggleBalanceMaskDefault = { viewModel.toggleBalanceMasked() },
                      onToggleOwnTransferMatching = viewModel::setOwnTransferMatchingEnabled,
                      onToggleDailySummary = viewModel::setDailySummaryEnabled,
                      onToggleWeeklySummary = viewModel::setWeeklySummaryEnabled,
                      onToggleMonthlySummary = viewModel::setMonthlySummaryEnabled,
                      onSetSummaryDeliveryTime = viewModel::setSummaryDeliveryTime,
                      onToggleBudgetAlert80 = viewModel::setBudgetAlert80Enabled,
                      onToggleBudgetAlert100 = viewModel::setBudgetAlert100Enabled,
                      onSelectNumberFormat = viewModel::setNumberFormat,
                      onSelectLedgerDefaultPeriod = viewModel::setLedgerDefaultPeriod,
                      onToggleWidgetEnabled = viewModel::setWidgetEnabled,
                      onSelectAllWidgetAccounts = viewModel::selectAllWidgetAccounts,
                      onToggleWidgetAccount = viewModel::toggleWidgetAccount,
                      onNavigateDestination = { dest ->
                        if (dest == "reports") {
                          moreReturnTarget = null
                          moreSubScreen = null
                          selectedTab = 2
                          insightsSubTab = 1
                        } else {
                          moreReturnTarget = "settings"
                          moreSubScreen = dest
                        }
                      },
                      onBack = {
                        moreReturnTarget = null
                        moreSubScreen = null
                      },
                      modifier = tabFillModifier,
                    )
                    "senders" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("Bank & Wallet Senders", onBack = closeSubScreen)
                      SenderSettingsScreen(
                        senderConfiguration = uiState.senderConfiguration,
                        accounts = uiState.accounts,
                        disabledSenders = uiState.disabledSenders,
                        onToggleSender = viewModel::setSenderEnabled,
                        onBack = closeSubScreen,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    "security" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("App Lock, Themes & Calendar", onBack = closeSubScreen)
                      SecuritySettingsTab(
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
                        onToggleReduceMotion = viewModel::setReduceMotionEnabled,
                        onSelectAnimationMode = viewModel::setAnimationMode,
                        usdExchangeRateToEtb = extState.usdExchangeRateToEtb,
                        onUpdateUsdExchangeRate = extViewModel::setUsdRate,
                        calendarMode = extState.calendarMode,
                        onSelectCalendarMode = extViewModel::setCalendarMode,
                        quickAddNotificationEnabled = extState.quickAddNotificationEnabled,
                        onToggleQuickAddNotification = extViewModel::setQuickAddNotificationEnabled,
                        onToggleAutoScanOnOpen = viewModel::setAutoScanOnOpenEnabled,
                        onToggleTransactionAlerts = viewModel::setTransactionAlertsEnabled,
                        onToggleDailySummary = viewModel::setDailySummaryEnabled,
                        onToggleWeeklySummary = viewModel::setWeeklySummaryEnabled,
                        onToggleMonthlySummary = viewModel::setMonthlySummaryEnabled,
                        onSendSummaryNow = viewModel::sendSummaryNotificationNow,
                        onToggleWeeklyLoanReminders = viewModel::setWeeklyLoanRemindersEnabled,
                        onSendLoanReminderNow = viewModel::sendWeeklyLoanReminderNow,
                        listState = securityListState,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    "scanner" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("SMS Scanner, Paste & Senders", onBack = closeSubScreen)
                      SubTabSwitcher(
                        options = listOf("Paste & Scan SMS", "Detect Bank Senders"),
                        selectedIndex = smsSubTab,
                        onSelect = { smsSubTab = it },
                      )
                      if (smsSubTab == 0) {
                        SmsScannerTab(
                          state = uiState.toPhase2Snapshot(),
                          onSelectRange = viewModel::selectScanRange,
                          onScanInbox = viewModel::scanDeviceInbox,
                          onIngestSample = viewModel::ingestSampleOrRawSms,
                          modifier = Modifier.fillMaxSize(),
                        )
                      } else {
                        DetectSendersTab(
                          state = uiState.toPhase2Snapshot(),
                          onDetectSenders = viewModel::detectRecentSenders,
                          onBindSender = viewModel::bindSenderToChannel,
                          onAddOwnPhone = viewModel::addOwnPhoneNumber,
                          onRemoveOwnPhone = viewModel::removeOwnPhoneNumber,
                          onAddOwnName = viewModel::addOwnNameAlias,
                          onRemoveOwnName = viewModel::removeOwnNameAlias,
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
                          modifier = Modifier.fillMaxSize(),
                        )
                      }
                    }
                    "accounts" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("Accounts & Balances", onBack = closeSubScreen)
                      AccountsTab(
                        state = uiState,
                        onRenameAccount = viewModel::renameAccount,
                        onVerifyAllBalances = viewModel::verifyAllBalanceChains,
                        onOpenAccountTransactions = { accId ->
                          viewModel.selectAccountFilter(accId)
                          moreReturnTarget = null
                          moreSubScreen = null
                          selectedTab = 1
                          ledgerSubTab = 0
                        },
                        onToggleBalanceMask = viewModel::toggleBalanceMasked,
                        onToggleItemBalanceMask = viewModel::toggleItemBalanceMask,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    "rules" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("Categories & People Rules", onBack = closeSubScreen)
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
                    }
                    "sync_ai" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("Cloud Sync & AI Insights", onBack = closeSubScreen)
                      ReviewSyncAiTab(
                        currentUserId = currentUserId,
                        state = uiState.toPhase2Snapshot(),
                        onSyncCloud = viewModel::syncLedgerToCloud,
                        onAskGemini = viewModel::askGeminiInsights,
                        onSuggestCategoryWithAi = viewModel::suggestCategoryWithAi,
                        onApplyCategory = viewModel::assignTransactionCategory,
                        activeAiLabel = uiState.activeAiBadgeLabel,
                        onOpenAiSettings = { moreSubScreen = "ai_settings" },
                        onBuildPayloadPreview = viewModel::previewAiInsightsPayload,
                        onToggleCloudSync = viewModel::setCloudSyncEnabled,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    "ai_settings" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("AI Provider Keys & App Check", onBack = closeSubScreen)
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
                    }
                    "backup" -> EncryptedBackupScreen(
                      state = extState,
                      onExportBackup = extViewModel::exportEncryptedBackup,
                      onRestoreBackup = extViewModel::restoreEncryptedBackup,
                      onClearMessages = extViewModel::clearBackupMessages,
                      onSuppressNextBackgroundLock = onSuppressNextBackgroundLock,
                      onBack = closeSubScreen,
                      modifier = tabFillModifier,
                    )
                    "ai_privacy" -> AiPrivacyScreen(
                      optedOutProviders = extState.aiPrivacyOptOutProviders,
                      onToggleOptOut = extViewModel::setAiPrivacyOptOut,
                      onBuildPayloadPreview = viewModel::previewAiInsightsPayload,
                      onOpenAiProviderSettings = { moreSubScreen = "ai_settings" },
                      onBack = closeSubScreen,
                      modifier = tabFillModifier,
                    )
                    "equb",
                    "equb_add",
                    "recurring",
                    "recurring_add",
                    "recurring_subscription_add",
                    "savings",
                    "savings_add" ->
                      MoneyPlanDestination(
                        destination = moreSubScreen.orEmpty(),
                        extState = extState,
                        onCreateEqubGroup = extViewModel::createEqubGroup,
                        onLogEqubContribution = extViewModel::logEqubContribution,
                        onMarkEqubPayout = extViewModel::markEqubPayoutReceived,
                        onArchiveEqubGroup = extViewModel::archiveEqubGroup,
                        onDeleteEqubGroup = extViewModel::deleteEqubGroup,
                        onCreateRecurringRule = extViewModel::createRecurringRule,
                        onToggleRecurringEnabled = extViewModel::toggleRecurringEnabled,
                        onLogRecurringNow = extViewModel::logRecurringNow,
                        onDeleteRecurringRule = extViewModel::deleteRecurringRule,
                        onCreateSavingsGoal = extViewModel::createSavingsGoal,
                        onContributeSavingsGoal = extViewModel::contributeToSavingsGoal,
                        onDeleteSavingsGoal = extViewModel::deleteSavingsGoal,
                        onBack = closeSubScreen,
                        modifier = tabFillModifier,
                      )
                    "review" -> Column(modifier = tabFillModifier) {
                      SubScreenBackHeader("Review Queue", onBack = closeSubScreen)
                      ReviewQueueScreen(
                        state = extState,
                        onApprove = extViewModel::approveLowConfidence,
                        onDismiss = extViewModel::dismissLowConfidence,
                        onBack = closeSubScreen,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    else -> MoreHubScreen(
                      onNavigateSubFeature = { key ->
                        when (key) {
                          "loans" -> { selectedTab = 1; ledgerSubTab = 2 }
                          "cash" -> { selectedTab = 1; ledgerSubTab = 1 }
                          else -> {
                            moreReturnTarget = null
                            moreSubScreen = key
                          }
                        }
                      },
                      listState = moreHubListState,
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
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Quick Actions & Features",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                showQuickManualDialog = true
              },
              leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Manual Entry") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_manual"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                moreReturnTarget = null
                selectedTab = 3
                moreSubScreen = "scanner"
                smsSubTab = 0
              },
              leadingIcon = { Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Paste SMS") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_paste_sms"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                selectedTab = 1
                ledgerSubTab = 2
              },
              leadingIcon = { Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Loan") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_loan"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                selectedTab = 1
                ledgerSubTab = 1
              },
              leadingIcon = { Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Log Cash Expense") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_cash"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                showQuickVoiceSheet = true
                viewModel.startVoiceRecording()
              },
              leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Record Voice Entry") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_voice"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                moreReturnTarget = null
                moreSubScreen = "equb"
                selectedTab = 3
              },
              leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Equb / Iqub Tracker") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_equb"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                moreReturnTarget = null
                moreSubScreen = "recurring"
                selectedTab = 3
              },
              leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Recurring Bills") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_recurring"),
            )
            FilterChip(
              selected = false,
              onClick = {
                showAddSheet = false
                moreReturnTarget = null
                moreSubScreen = "savings"
                selectedTab = 3
              },
              leadingIcon = { Icon(Icons.Filled.Savings, contentDescription = null, modifier = Modifier.size(18.dp)) },
              label = { Text("Savings Goals") },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_sheet_savings"),
            )
          }
        }
      }
    }

    if (showQuickManualDialog) {
      ManualTransactionDialog(
        accounts = uiState.accounts,
        categories = uiState.categories,
        savedNameSuggestions = savedNameSuggestions,
        usdExchangeRateToEtb = extState.usdExchangeRateToEtb,
        onDismiss = { showQuickManualDialog = false },
        onSmartParse = viewModel::smartParseDraftForManual,
        onCreateCategoryAndSelect = { name, onCreated ->
          viewModel.createCustomCategoryAndSelect(name = name, onCreated = onCreated)
        },
        onCreate = viewModel::addManualTransaction,
      )
    }

    if (showQuickVoiceSheet) {
      VoiceEntrySheet(
        voiceState = uiState.voiceEntryState,
        accounts = uiState.accounts,
        categories = uiState.categories,
        voiceAmplitude = voiceAmplitude,
        onDismiss = { showQuickVoiceSheet = false },
        onStartRecording = viewModel::startVoiceRecording,
        onStopRecordingAndParse = viewModel::stopVoiceRecordingAndParse,
        onCancelRecording = viewModel::cancelVoiceRecording,
        onParseText = viewModel::parseVoiceText,
        onResetState = viewModel::resetVoiceEntryState,
        onCreateCategoryAndSelect = { name, onCreated ->
          viewModel.createCustomCategoryAndSelect(name = name, onCreated = onCreated)
        },
        onOfflineQuickFill = viewModel::fillVoiceOfflineFallback,
        onConfirmSave = viewModel::confirmAndSaveVoiceEntry,
      )
    }

    if (showGuidedFirstImportDialog) {
      ModalBottomSheet(
        onDismissRequest = { showGuidedFirstImportDialog = false },
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 20.dp)
              .padding(bottom = 32.dp)
              .testTag("guided_first_import_sheet"),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Import Your First Transactions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Choose how to populate your ledger: scan local Ethiopian bank & Telebirr SMS alerts, paste a bank message directly, or log a quick cash expense.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          androidx.compose.material3.Button(
            onClick = {
              val hasSms =
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                  PackageManager.PERMISSION_GRANTED
              if (hasSms) {
                viewModel.selectScanRange(InboxScanRange.LAST_30_DAYS)
                viewModel.scanDeviceInbox()
                selectedTab = 3
                moreSubScreen = "scanner"
                smsSubTab = 0
                showGuidedFirstImportDialog = false
              } else {
                guidedSmsPermissionLauncher.launch(Manifest.permission.READ_SMS)
              }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("guided_import_scan_btn"),
          ) {
            Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Scan Bank & Telebirr SMS (Last 30 Days)")
          }
          androidx.compose.material3.OutlinedButton(
            onClick = {
              showGuidedFirstImportDialog = false
              selectedTab = 3
              moreSubScreen = "scanner"
              smsSubTab = 0
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("guided_import_paste_btn"),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Paste SMS / Try Built-in Bank Samples")
          }
          androidx.compose.material3.TextButton(
            onClick = {
              showGuidedFirstImportDialog = false
              selectedTab = 1
              ledgerSubTab = 1
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("guided_import_cash_btn"),
          ) {
            Text("Skip for Now · Log Cash Expense")
          }
        }
      }
    }

    uiState.actions.pendingAiConfirmation?.let { confirmation ->
      AiPayloadConfirmationDialog(
        confirmation = confirmation,
        onCancel = viewModel::cancelPendingAiRequest,
        onConfirmSend = viewModel::confirmAndSendPendingAiRequest,
      )
    }
  }
}

@Composable
fun AiPayloadConfirmationDialog(
  confirmation: PendingAiConfirmation,
  onCancel: () -> Unit,
  onConfirmSend: () -> Unit,
) {
  val payload = confirmation.payload
  AlertDialog(
    onDismissRequest = onCancel,
    title = {
      Text(
        text = "Review AI Request",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Feature: ${payload.featureLabel}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = "Provider",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = payload.targetProviderLabel,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.testTag("ai_confirm_provider_name"),
            )
          }
        }
        Text(
          text = "Exact anonymized payload to be sent:",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
        payload.audioBytes?.let { bytes ->
          Text(
            text = "Attached audio clip: ${bytes.size} bytes (${payload.audioMimeType ?: "audio/mp4"})",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = payload.request.prompt,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.padding(10.dp).testTag("ai_confirm_payload_text"),
          )
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag("ai_confirm_cancel_btn"),
      ) {
        Text("Cancel")
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmSend,
        enabled = payload.targetProvider != null,
        modifier = Modifier.testTag("ai_confirm_send_btn"),
      ) {
        Text("Send")
      }
    },
    modifier = Modifier.testTag("ai_confirm_send_dialog"),
  )
}

@Composable
private fun SubScreenBackHeader(
  title: String,
  onBack: () -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.size(48.dp).testTag("subscreen_back_btn"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowBack,
          contentDescription = "Back to More Hub",
        )
      }
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    }
    HorizontalDivider()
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

@Composable
internal fun MoneyPlanDestination(
  destination: String,
  extState: ExtendedFeaturesUiState,
  onCreateEqubGroup: (String, BigDecimal, String, Int, Int, EqubFrequency, Long, String?) -> Unit,
  onLogEqubContribution: (EqubGroup, Boolean, Long?, Long?) -> Unit,
  onMarkEqubPayout: (EqubGroup, Boolean, Long?) -> Unit,
  onArchiveEqubGroup: (EqubGroup, Boolean) -> Unit,
  onDeleteEqubGroup: (Long) -> Unit,
  onCreateRecurringRule: (String, BigDecimal, String, TransactionType, Long?, Long?, RecurringFrequency, Int, Long, Int, String?) -> Unit,
  onToggleRecurringEnabled: (RecurringRule, Boolean) -> Unit,
  onLogRecurringNow: (RecurringRule) -> Unit,
  onDeleteRecurringRule: (Long) -> Unit,
  onCreateSavingsGoal: (String, BigDecimal, Long?, String?) -> Unit,
  onContributeSavingsGoal: (SavingsGoal, BigDecimal) -> Unit,
  onDeleteSavingsGoal: (Long) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  when (destination) {
    "equb", "equb_add" -> Column(modifier = modifier) {
      SubScreenBackHeader("Equb / Iqub Tracker", onBack = onBack)
      EqubTrackerScreen(
        state = extState,
        onCreateGroup = onCreateEqubGroup,
        onLogContribution = onLogEqubContribution,
        onMarkPayout = onMarkEqubPayout,
        onArchiveGroup = onArchiveEqubGroup,
        onDeleteGroup = onDeleteEqubGroup,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        openAddOnStart = destination == "equb_add",
      )
    }
    "recurring", "recurring_add", "recurring_subscription_add" -> Column(modifier = modifier) {
      SubScreenBackHeader("Recurring Bills & Subscriptions", onBack = onBack)
      RecurringBillsScreen(
        state = extState,
        onCreateRule = onCreateRecurringRule,
        onToggleEnabled = onToggleRecurringEnabled,
        onLogNow = onLogRecurringNow,
        onDeleteRule = onDeleteRecurringRule,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        openAddOnStart = destination == "recurring_add" || destination == "recurring_subscription_add",
        initialIsSubscription = destination == "recurring_subscription_add",
      )
    }
    "savings", "savings_add" -> Column(modifier = modifier) {
      SubScreenBackHeader("Savings Goals", onBack = onBack)
      SavingsGoalsScreen(
        state = extState,
        onCreateGoal = onCreateSavingsGoal,
        onContribute = onContributeSavingsGoal,
        onDeleteGoal = onDeleteSavingsGoal,
        onBack = onBack,
        modifier = Modifier.fillMaxSize(),
        openAddOnStart = destination == "savings_add",
      )
    }
  }
}

