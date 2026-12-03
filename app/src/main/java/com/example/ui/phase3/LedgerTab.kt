package com.example.ui.phase3

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.data.ai.VoiceParsedDraft
import com.example.domain.calendar.EthiopianCalendar
import com.example.domain.categorization.PersonCategorySummary
import com.example.domain.model.Account
import com.example.domain.model.CalendarMode
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSplit
import com.example.domain.model.TransactionType
import com.example.domain.notifications.PeriodSummaryReport
import com.example.ui.phase4.VoiceEntrySheet
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SemanticBorrowed
import com.example.ui.theme.SemanticCash
import com.example.ui.theme.SemanticCashBg
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticExpenseBg
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticIncomeBg
import com.example.ui.theme.SemanticLent
import com.example.ui.theme.SemanticLentBg
import com.example.ui.theme.SemanticTransfer
import com.example.ui.theme.SemanticTransferBg
import com.example.ui.theme.birrStaggeredEntrance
import java.math.BigDecimal
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerTab(
  state: BirrTrackerUiState,
  onSelectMonth: (YearMonth?) -> Unit,
  onSelectTypeFilter: (LedgerTypeFilter) -> Unit,
  onClearAccountFilter: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onCategorizeTransaction: (Transaction, Long, Boolean, String?, String) -> Unit,
  onSuggestCategoryWithAi: (Transaction) -> Unit,
  onConfirmOwnTransfer: (Transaction) -> Unit,
  onUndoOwnTransfer: (Transaction) -> Unit,
  onAddManualTransaction: (Long, TransactionType, String, Long?, String, String, String, BigDecimal?) -> String?,
  onStartVoiceRecording: () -> Unit,
  onStopVoiceRecordingAndParse: () -> Unit,
  onCancelVoiceRecording: () -> Unit,
  onParseVoiceText: (String) -> Unit,
  onResetVoiceEntry: () -> Unit,
  onConfirmVoiceEntry: (Long?, TransactionType, String, Long?, String, String, String) -> String?,
  onGoToScanner: () -> Unit,
  modifier: Modifier = Modifier,
  onToggleBalanceMask: () -> Unit = {},
  onToggleItemBalanceMask: (String) -> Unit = { _ -> onToggleBalanceMask() },
  onOpenPeopleRules: () -> Unit = {},
  onDismissAutoScanBanner: () -> Unit = {},
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onSmartParseManual: (String, (VoiceParsedDraft) -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
  onAssignPersonCategory: (String, Long, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
  onFillVoiceOfflineFallback: ((String) -> Unit)? = null,
  onOpenCashLog: () -> Unit = {},
  onOpenLoanLedger: () -> Unit = {},
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  usdExchangeRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  savedNameSuggestions: List<String> = emptyList(),
  transactionSplitsMap: Map<Long, List<TransactionSplit>> = emptyMap(),
  voiceAmplitude: Int = 0,
  listState: LazyListState = rememberLazyListState(),
  onSaveSplits: (Long, List<TransactionSplit>) -> Unit = { _, _ -> },
  onUpdateTags: (Long, List<String>) -> Unit = { _, _ -> },
  onAttachReceipt: (Long, Uri) -> Unit = { _, _ -> },
  onRemoveReceipt: (Long) -> Unit = {},
  onSuppressNextBackgroundLock: () -> Unit = {},
  onDeleteTransaction: (Long) -> Unit = {},
  onBulkAssignCategory: (List<Long>, Long) -> Unit = { _, _ -> },
  onBulkAddTag: (List<Long>, String) -> Unit = { _, _ -> },
  onBulkSetExcluded: (List<Long>, Boolean) -> Unit = { _, _ -> },
  onBulkSoftDelete: (List<Long>) -> Unit = {},
) {
  val haptics = LocalHapticFeedback.current
  val reduceMotion = LocalReduceMotion.current
  val accountsById = remember(state.accounts) { state.accounts.associateBy { it.id } }
  val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }
  val security = state.securitySettings
  val heroMasked = security.isItemMasked(BalanceMaskKeys.HERO_LEDGER)
  val dailyMasked = security.isItemMasked(BalanceMaskKeys.GLANCE_DAILY)
  val weeklyMasked = security.isItemMasked(BalanceMaskKeys.GLANCE_WEEKLY)
  val monthlyMasked = security.isItemMasked(BalanceMaskKeys.GLANCE_MONTHLY)

  var selectedTxId by remember { mutableStateOf<Long?>(null) }
  var showManualDialog by remember { mutableStateOf(false) }
  var showVoiceSheet by remember { mutableStateOf(false) }
  var personToCategorize by remember { mutableStateOf<PersonCategorySummary?>(null) }

  // Bulk selection state
  var bulkSelectMode by remember { mutableStateOf(false) }
  var selectedTxIds by remember { mutableStateOf(emptySet<Long>()) }
  var showBulkCategoryDialog by remember { mutableStateOf(false) }
  var showBulkTagDialog by remember { mutableStateOf(false) }
  var bulkTagDraft by remember { mutableStateOf("") }

  val selectedTx = remember(selectedTxId, state.allTransactions) {
    selectedTxId?.let { id -> state.allTransactions.firstOrNull { it.id == id } }
  }
  val uncategorizedPeople = remember(state.peopleDirectory) {
    state.peopleDirectory.filter { it.uncategorizedCount > 0 || it.matchedCategory == null }
  }

  SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = selectedTx,
      contentKey = { it?.id },
      transitionSpec = {
        if (reduceMotion) {
          fadeIn(tween(0)) togetherWith fadeOut(tween(0))
        } else {
          fadeIn(tween(220)) togetherWith fadeOut(tween(180))
        }
      },
      label = "ledger_shared_element_detail",
    ) { detailTx ->
      if (detailTx != null) {
        BackHandler { selectedTxId = null }
        val suggestionForTx =
          state.actions.aiCategorySuggestion?.takeIf { it.first == detailTx.id }?.second
        val sharedMod =
          if (reduceMotion) Modifier
          else {
            Modifier.sharedBounds(
              sharedContentState = rememberSharedContentState(key = "tx_card_${detailTx.id}"),
              animatedVisibilityScope = this@AnimatedContent,
              boundsTransform = { _, _ -> spring(stiffness = Spring.StiffnessMediumLow) },
            )
          }

        Column(
          modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { selectedTxId = null },
                modifier = Modifier.size(48.dp).testTag("detail_back_btn"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Back to Ledger",
                )
              }
              Text(
                text = "Transaction Details",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
              )
            }
          }
          HorizontalDivider()
          TransactionDetailContent(
            transaction = detailTx,
            account = accountsById[detailTx.accountId],
            categories = state.categories,
            aiSuggestion = suggestionForTx,
            isAiSuggesting = state.actions.isSuggestingCategoryForId == detailTx.id,
            aiError = state.actions.aiSuggestionError,
            onDismiss = { selectedTxId = null },
            onSaveCategorization = { categoryId, alwaysApply, customPattern, notes ->
              onCategorizeTransaction(detailTx, categoryId, alwaysApply, customPattern, notes)
            },
            onSuggestWithAi = { onSuggestCategoryWithAi(detailTx) },
            onConfirmOwnTransfer = { onConfirmOwnTransfer(detailTx) },
            onUndoOwnTransfer = { onUndoOwnTransfer(detailTx) },
            onCreateCategoryAndSelect = onCreateCategoryAndSelect,
            calendarMode = calendarMode,
            isAmharic = isAmharic,
            existingSplits = transactionSplitsMap[detailTx.id].orEmpty(),
            onSaveSplits = { splits -> onSaveSplits(detailTx.id, splits) },
            onUpdateTags = { tags -> onUpdateTags(detailTx.id, tags) },
            onAttachReceipt = { uri -> onAttachReceipt(detailTx.id, uri) },
            onRemoveReceipt = { onRemoveReceipt(detailTx.id) },
            onSuppressNextBackgroundLock = onSuppressNextBackgroundLock,
            onDeleteTransaction = { onDeleteTransaction(detailTx.id) },
            headerCardModifier = sharedMod,
            modifier =
              Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 84.dp),
          )
        }
      } else {
        Box(modifier = Modifier.fillMaxSize()) {
          LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("ledger_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            // Auto-Scan Feedback Banner
            state.actions.autoScanBanner?.let { banner ->
              item {
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier.fillMaxWidth().testTag("auto_scan_banner"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = banner,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismissAutoScanBanner) { Text("Dismiss") }
                  }
                }
              }
            }

            // Hero Emerald Gradient Cashflow Card
            item {
              PeriodSummaryHeroCard(
                summary = state.periodSummary,
                selectedMonth = state.filter.selectedMonth,
                calendarMode = calendarMode,
                isAmharic = isAmharic,
                masked = heroMasked,
                onToggleItemMask = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_LEDGER) },
                onQuickAdd = { showManualDialog = true },
              )
            }

            // 4-Column Quick Action Strip (Scan SMS / Voice AI / Add Entry / People)
            item {
              QuickActionsStrip(
                onScanSms = onGoToScanner,
                onVoiceAi = { showVoiceSheet = true },
                onAddEntry = { showManualDialog = true },
                onPeople = {
                  val firstUncat = uncategorizedPeople.firstOrNull()
                  if (firstUncat != null) {
                    personToCategorize = firstUncat
                  } else {
                    onOpenPeopleRules()
                  }
                },
              )
            }

            // Compact Cash & Loans Pulse Strip
            item {
              val cashMasked = security.isItemMasked(BalanceMaskKeys.HERO_CASH)
              val loansMasked = security.isItemMasked(BalanceMaskKeys.HERO_LOANS)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                BirrCard(
                  onClick = onOpenCashLog,
                  modifier = Modifier.weight(1f).testTag("pulse_cash_card"),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = SemanticCashBg,
                      modifier = Modifier.size(34.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Filled.Payments,
                          contentDescription = null,
                          tint = SemanticCash,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Today Cash",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = Money.formatDisplayEtb(state.cashExpenseSummary.todayTotal, cashMasked),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }

                BirrCard(
                  onClick = onOpenLoanLedger,
                  modifier = Modifier.weight(1f).testTag("pulse_loans_card"),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    val hasOverdue = state.loanSummary.overdueCount > 0
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = if (hasOverdue) SemanticExpenseBg else SemanticLentBg,
                      modifier = Modifier.size(34.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Filled.Handshake,
                          contentDescription = null,
                          tint = if (hasOverdue) SemanticBorrowed else SemanticLent,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Open Loans (${state.loanSummary.openCount})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = Money.formatDisplayEtb(state.loanSummary.netLoanPosition, loansMasked, includeSign = true),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }

            // Today / Week / Month Selective-Mask Glance Strip
            if (state.allTransactions.isNotEmpty()) {
              item {
                Row(
                  modifier = Modifier.fillMaxWidth().testTag("quick_period_strip"),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  PeriodGlanceTile(
                    title = "Today",
                    report = state.dailySummary,
                    masked = dailyMasked,
                    toggleTag = "mask_btn_glance_daily",
                    onToggleMask = { onToggleItemBalanceMask(BalanceMaskKeys.GLANCE_DAILY) },
                    modifier = Modifier.weight(1f),
                  )
                  PeriodGlanceTile(
                    title = "Week",
                    report = state.weeklySummary,
                    masked = weeklyMasked,
                    toggleTag = "mask_btn_glance_weekly",
                    onToggleMask = { onToggleItemBalanceMask(BalanceMaskKeys.GLANCE_WEEKLY) },
                    modifier = Modifier.weight(1f),
                  )
                  PeriodGlanceTile(
                    title = "Month",
                    report = state.monthlySummary,
                    masked = monthlyMasked,
                    toggleTag = "mask_btn_glance_monthly",
                    onToggleMask = { onToggleItemBalanceMask(BalanceMaskKeys.GLANCE_MONTHLY) },
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }

            // 1-Tap Frequent People Shortcut (e.g. Abeba -> Gym)
            if (uncategorizedPeople.isNotEmpty()) {
              item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    text = "Tap Person to Assign Category (e.g. Abeba -> Gym)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    uncategorizedPeople.take(8).forEach { person ->
                      AssistChip(
                        onClick = { personToCategorize = person },
                        leadingIcon = {
                          Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        },
                        label = { Text("${person.displayName} (${person.transactionCount})") },
                        modifier = Modifier.testTag("quick_person_chip_${person.normalizedKey}"),
                      )
                    }
                  }
                }
              }
            }

            // Month Selector Chips (Ge'ez & Gregorian aware)
            if (state.availableMonths.isNotEmpty()) {
              item {
                val monthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.US) }
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilterChip(
                    selected = state.filter.selectedMonth == null,
                    onClick = { onSelectMonth(null) },
                    label = { Text("All Months") },
                  )
                  state.availableMonths.forEach { ym ->
                    val label =
                      if (calendarMode == CalendarMode.GREGORIAN) ym.format(monthFmt)
                      else EthiopianCalendar.formatMonthHeader(ym, calendarMode, isAmharic)
                    FilterChip(
                      selected = state.filter.selectedMonth == ym,
                      onClick = { onSelectMonth(ym) },
                      label = { Text(label) },
                    )
                  }
                }
              }
            }

            // Clean Search Input
            item(key = "ledger_search_bar") {
              OutlinedTextField(
                value = state.filter.searchQuery,
                onValueChange = onSearchQueryChange,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon =
                  if (state.filter.searchQuery.isNotEmpty()) {
                    {
                      IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("ledger_search_clear_btn"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.Close,
                          contentDescription = "Clear search",
                        )
                      }
                    }
                  } else null,
                placeholder = { Text("Search name, category, note, or amount") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  ),
                modifier = Modifier.fillMaxWidth().testTag("ledger_search_input"),
              )
            }

            // Type Filter Chips + Optional Account Scope Chip
            item {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                state.filter.selectedAccountId?.let { accId ->
                  val accName = accountsById[accId]?.displayName ?: "Account"
                  InputChip(
                    selected = true,
                    onClick = onClearAccountFilter,
                    label = { Text("Account: $accName") },
                    trailingIcon = {
                      Icon(Icons.Filled.Close, contentDescription = "Clear account filter", modifier = Modifier.size(16.dp))
                    },
                  )
                }
                LedgerTypeFilter.entries.forEach { filter ->
                  val countSuffix =
                    if (filter == LedgerTypeFilter.NEEDS_REVIEW && state.periodSummary.needsReviewCount > 0) {
                      " (${state.periodSummary.needsReviewCount})"
                    } else ""
                  FilterChip(
                    selected = state.filter.typeFilter == filter,
                    onClick = { onSelectTypeFilter(filter) },
                    label = { Text("${filter.label}$countSuffix") },
                    modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                  )
                }
              }
            }

            // Bulk Selection Bar (when active)
            if (bulkSelectMode || selectedTxIds.isNotEmpty()) {
              item {
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = RoundedCornerShape(16.dp),
                  modifier = Modifier.fillMaxWidth().testTag("ledger_bulk_bar"),
                ) {
                  Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = "${selectedTxIds.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                      )
                      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                          onClick = {
                            selectedTxIds = state.filteredTransactions.map { it.id }.toSet()
                          },
                        ) {
                          Text("Select All")
                        }
                        TextButton(
                          onClick = {
                            selectedTxIds = emptySet()
                            bulkSelectMode = false
                          },
                          modifier = Modifier.testTag("bulk_clear_btn"),
                        ) {
                          Text("Done")
                        }
                      }
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      AssistChip(
                        onClick = { showBulkCategoryDialog = true },
                        enabled = selectedTxIds.isNotEmpty(),
                        label = { Text("Category") },
                        modifier = Modifier.testTag("bulk_category_btn"),
                      )
                      AssistChip(
                        onClick = { showBulkTagDialog = true },
                        enabled = selectedTxIds.isNotEmpty(),
                        label = { Text("Add Tag") },
                        modifier = Modifier.testTag("bulk_tag_btn"),
                      )
                      AssistChip(
                        onClick = {
                          onBulkSetExcluded(selectedTxIds.toList(), true)
                          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                          selectedTxIds = emptySet()
                          bulkSelectMode = false
                        },
                        enabled = selectedTxIds.isNotEmpty(),
                        label = { Text("Exclude") },
                        modifier = Modifier.testTag("bulk_exclude_btn"),
                      )
                      AssistChip(
                        onClick = {
                          onBulkSoftDelete(selectedTxIds.toList())
                          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                          selectedTxIds = emptySet()
                          bulkSelectMode = false
                        },
                        enabled = selectedTxIds.isNotEmpty(),
                        leadingIcon = {
                          Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Delete") },
                        modifier = Modifier.testTag("bulk_delete_btn"),
                      )
                    }
                  }
                }
              }
            }

            // Section Header with Bulk Select Toggle
            item {
              BirrSectionHeader(
                title = "Recent Transactions",
                trailingContent = {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "${state.filteredTransactions.size} item(s)",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.filteredTransactions.isNotEmpty()) {
                      AssistChip(
                        onClick = {
                          bulkSelectMode = !bulkSelectMode
                          if (!bulkSelectMode) selectedTxIds = emptySet()
                        },
                        leadingIcon = {
                          Icon(
                            imageVector = Icons.Filled.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        },
                        label = { Text(if (bulkSelectMode) "Cancel" else "Select") },
                        modifier = Modifier.testTag("ledger_bulk_select_toggle"),
                      )
                    }
                  }
                },
              )
            }

            // Empty State
            if (state.filteredTransactions.isEmpty()) {
              item(key = "ledger_empty_state") {
                val hasActiveSearch = state.allTransactions.isNotEmpty() && state.filter.searchQuery.isNotBlank()
                BirrCard(modifier = Modifier.fillMaxWidth().testTag("ledger_empty_card")) {
                  Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text =
                        when {
                          state.allTransactions.isEmpty() -> "No Transactions Imported Yet"
                          hasActiveSearch -> "No matches"
                          else -> "No Matching Transactions"
                        },
                      style = MaterialTheme.typography.titleMedium,
                      modifier = Modifier.semantics { heading() },
                    )
                    Text(
                      text =
                        when {
                          state.allTransactions.isEmpty() ->
                            "Scan your device SMS inbox or import Ethiopian Telebirr, BOA, Awash & CBE SMS messages."
                          hasActiveSearch ->
                            "No transactions matched \"${state.filter.searchQuery.trim()}\"."
                          else ->
                            "Try switching the month or type filter."
                        },
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.allTransactions.isEmpty()) {
                      AssistChip(
                        onClick = onGoToScanner,
                        label = { Text("Open SMS & Fixture Lab") },
                        modifier = Modifier.testTag("empty_go_scanner_chip"),
                      )
                    } else if (hasActiveSearch) {
                      AssistChip(
                        onClick = { onSearchQueryChange("") },
                        leadingIcon = {
                          Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        },
                        label = { Text("Clear search") },
                        modifier = Modifier.testTag("empty_clear_search_btn"),
                      )
                    }
                  }
                }
              }
            } else {
              itemsIndexed(state.filteredTransactions, key = { _, tx -> tx.id }) { idx, tx ->
                val isSelectedForBulk = tx.id in selectedTxIds
                val rowSharedMod =
                  if (reduceMotion) Modifier
                  else {
                    Modifier.sharedBounds(
                      sharedContentState = rememberSharedContentState(key = "tx_card_${tx.id}"),
                      animatedVisibilityScope = this@AnimatedContent,
                      boundsTransform = { _, _ -> spring(stiffness = Spring.StiffnessMediumLow) },
                    )
                  }
                TransactionLedgerRow(
                  tx = tx,
                  account = accountsById[tx.accountId],
                  category = tx.categoryId?.let { categoriesById[it] },
                  masked = heroMasked,
                  calendarMode = calendarMode,
                  isAmharic = isAmharic,
                  splitCount = transactionSplitsMap[tx.id]?.size ?: 0,
                  isBulkMode = bulkSelectMode || selectedTxIds.isNotEmpty(),
                  isBulkSelected = isSelectedForBulk,
                  modifier = rowSharedMod.birrStaggeredEntrance(idx),
                  onClick = {
                    if (bulkSelectMode || selectedTxIds.isNotEmpty()) {
                      selectedTxIds =
                        if (isSelectedForBulk) selectedTxIds - tx.id else selectedTxIds + tx.id
                    } else {
                      selectedTxId = tx.id
                    }
                  },
                  onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    bulkSelectMode = true
                    selectedTxIds =
                      if (isSelectedForBulk) selectedTxIds - tx.id else selectedTxIds + tx.id
                  },
                  onConfirmOwnTransfer = { onConfirmOwnTransfer(tx) },
                  onUndoOwnTransfer = { onUndoOwnTransfer(tx) },
                )
              }
            }
          }

          Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SmallFloatingActionButton(
              onClick = { showManualDialog = true },
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.testTag("add_manual_tx_fab"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = "Add manual entry")
            }

            ExtendedFloatingActionButton(
              onClick = { showVoiceSheet = true },
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
              text = { Text("Voice Entry") },
              modifier = Modifier.testTag("voice_entry_fab"),
            )
          }
        }
      }
    }
  }

  if (showManualDialog) {
    ManualTransactionDialog(
      accounts = state.accounts,
      categories = state.categories,
      savedNameSuggestions = savedNameSuggestions,
      usdExchangeRateToEtb = usdExchangeRateToEtb,
      onDismiss = { showManualDialog = false },
      onSmartParse = onSmartParseManual,
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onCreate = onAddManualTransaction,
    )
  }

  if (showVoiceSheet) {
    VoiceEntrySheet(
      voiceState = state.voiceEntryState,
      accounts = state.accounts,
      categories = state.categories,
      voiceAmplitude = voiceAmplitude,
      onDismiss = { showVoiceSheet = false },
      onStartRecording = onStartVoiceRecording,
      onStopRecordingAndParse = onStopVoiceRecordingAndParse,
      onCancelRecording = onCancelVoiceRecording,
      onParseText = onParseVoiceText,
      onResetState = onResetVoiceEntry,
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onOfflineQuickFill = onFillVoiceOfflineFallback,
      onConfirmSave = onConfirmVoiceEntry,
    )
  }

  personToCategorize?.let { person ->
    AssignPersonCategorySheet(
      person = person,
      categories = state.categories,
      onDismiss = { personToCategorize = null },
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onSaveMapping = onAssignPersonCategory,
    )
  }

  if (showBulkCategoryDialog) {
    AlertDialog(
      onDismissRequest = { showBulkCategoryDialog = false },
      title = { Text("Assign Category to ${selectedTxIds.size} items") },
      text = {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          state.categories.forEach { cat ->
            AssistChip(
              onClick = {
                onBulkAssignCategory(selectedTxIds.toList(), cat.id)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                showBulkCategoryDialog = false
                selectedTxIds = emptySet()
                bulkSelectMode = false
              },
              label = { Text(cat.name) },
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBulkCategoryDialog = false }) { Text("Close") }
      },
    )
  }

  if (showBulkTagDialog) {
    AlertDialog(
      onDismissRequest = { showBulkTagDialog = false },
      title = { Text("Add Tag to ${selectedTxIds.size} items") },
      text = {
        OutlinedTextField(
          value = bulkTagDraft,
          onValueChange = { bulkTagDraft = it },
          label = { Text("Tag name (e.g. Tax, Travel)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("bulk_tag_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val clean = bulkTagDraft.trim()
            if (clean.isNotEmpty()) {
              onBulkAddTag(selectedTxIds.toList(), clean)
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              bulkTagDraft = ""
              showBulkTagDialog = false
              selectedTxIds = emptySet()
              bulkSelectMode = false
            }
          },
          enabled = bulkTagDraft.isNotBlank(),
        ) {
          Text("Apply Tag")
        }
      },
      dismissButton = {
        TextButton(onClick = { showBulkTagDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun QuickActionsStrip(
  onScanSms: () -> Unit,
  onVoiceAi: () -> Unit,
  onAddEntry: () -> Unit,
  onPeople: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    QuickActionTile(
      icon = Icons.Filled.Sms,
      label = "Scan SMS",
      tint = MaterialTheme.colorScheme.primary,
      onClick = onScanSms,
      modifier = Modifier.weight(1f).testTag("quick_action_scan"),
    )
    QuickActionTile(
      icon = Icons.Filled.Mic,
      label = "Voice AI",
      tint = SemanticIncome,
      onClick = onVoiceAi,
      modifier = Modifier.weight(1f).testTag("quick_action_voice"),
    )
    QuickActionTile(
      icon = Icons.Filled.Add,
      label = "Add Entry",
      tint = MaterialTheme.colorScheme.secondary,
      onClick = onAddEntry,
      modifier = Modifier.weight(1f).testTag("quick_action_add"),
    )
    QuickActionTile(
      icon = Icons.Filled.Group,
      label = "People",
      tint = SemanticTransfer,
      onClick = onPeople,
      modifier = Modifier.weight(1f).testTag("quick_action_people"),
    )
  }
}

@Composable
private fun QuickActionTile(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      shadowElevation = 2.dp,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
      modifier = Modifier.size(50.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = tint,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun PeriodGlanceTile(
  title: String,
  report: PeriodSummaryReport,
  masked: Boolean,
  toggleTag: String,
  onToggleMask: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BirrCard(
    shape = RoundedCornerShape(16.dp),
    shadowElevation = 2.dp,
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
        )
        IconButton(
          onClick = onToggleMask,
          modifier = Modifier.size(28.dp).testTag(toggleTag),
        ) {
          Icon(
            imageVector = if (masked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = if (masked) "Show $title balance" else "Hide $title balance",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
      Text(
        text = "-${Money.formatDisplayEtb(report.totalExpense, masked)}",
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
        color = SemanticExpense,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "+${Money.formatDisplayEtb(report.totalIncome, masked)}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = SemanticIncome,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PeriodSummaryHeroCard(
  summary: com.example.domain.ledger.PeriodLedgerSummary,
  selectedMonth: YearMonth?,
  calendarMode: CalendarMode,
  isAmharic: Boolean,
  masked: Boolean,
  onToggleItemMask: () -> Unit,
  onQuickAdd: () -> Unit,
) {
  val titleLabel =
    if (selectedMonth == null) "Net Cashflow"
    else if (calendarMode == CalendarMode.GREGORIAN) {
      selectedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
    } else {
      EthiopianCalendar.formatMonthHeader(selectedMonth, calendarMode, isAmharic)
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .shadow(
          elevation = 4.dp,
          shape = RoundedCornerShape(24.dp),
          ambientColor = Color.Black.copy(alpha = 0.16f),
          spotColor = Color.Black.copy(alpha = 0.18f),
        )
        .clip(RoundedCornerShape(24.dp))
        .background(
          Brush.linearGradient(
            colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd)
          )
        )
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      drawCircle(
        color = Color.White.copy(alpha = 0.06f),
        radius = size.maxDimension * 0.42f,
        center = Offset(size.width * 0.92f, size.height * 0.14f),
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.08f),
        radius = size.maxDimension * 0.28f,
        center = Offset(size.width * 0.85f, size.height * 0.85f),
        style = Stroke(width = 2.5f),
      )
    }

    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = titleLabel,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.82f),
          )
          Text(
            text = "${summary.includedCount} counted · Fee ${Money.formatDisplayEtb(summary.totalFees, masked)}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.68f),
          )
        }

        IconButton(
          onClick = onToggleItemMask,
          modifier = Modifier.size(40.dp).testTag("mask_btn_hero_ledger"),
        ) {
          Icon(
            imageVector = if (masked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription =
              stringResource(
                if (masked) R.string.action_unmask_balances else R.string.action_mask_balances
              ),
            tint = Color.White,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = Money.formatDisplayEtb(summary.netCashflow, masked, includeSign = true),
          style = MaterialTheme.typography.headlineMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
          ),
          color = Color.White,
          modifier = Modifier.weight(1f),
        )
        Surface(
          onClick = onQuickAdd,
          shape = CircleShape,
          color = HeroAccentGold,
          modifier = Modifier.size(44.dp).testTag("hero_quick_add_btn"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Add,
              contentDescription = "Add manual entry",
              tint = HeroOnGold,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        HeroStatPill(
          label = "Income",
          value = Money.formatDisplayEtb(summary.totalIncome, masked, includeSign = true),
          icon = Icons.AutoMirrored.Filled.CallReceived,
          accentColor = Color(0xFF6EE7B7),
          modifier = Modifier.weight(1f),
        )
        HeroStatPill(
          label = "Expense",
          value = "-${Money.formatDisplayEtb(summary.totalExpense, masked)}",
          icon = Icons.AutoMirrored.Filled.CallMade,
          accentColor = Color(0xFFFCA5A5),
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun HeroStatPill(
  label: String,
  value: String,
  icon: ImageVector,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.White.copy(alpha = 0.13f),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.18f),
        modifier = Modifier.size(28.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(15.dp),
          )
        }
      }
      Column {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.78f),
        )
        Text(
          text = value,
          style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransactionLedgerRow(
  tx: Transaction,
  account: Account?,
  category: Category?,
  masked: Boolean,
  calendarMode: CalendarMode,
  isAmharic: Boolean,
  splitCount: Int,
  isBulkMode: Boolean,
  isBulkSelected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onConfirmOwnTransfer: () -> Unit,
  onUndoOwnTransfer: () -> Unit,
) {
  val isOwnTransfer = tx.isExcludedFromTotals || tx.type == TransactionType.OWN_ACCOUNT_TRANSFER
  val isIncome = !isOwnTransfer && (tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN)

  val amountColor =
    when {
      isOwnTransfer -> SemanticTransfer
      isIncome -> SemanticIncome
      else -> SemanticExpense
    }
  val tileBg =
    when {
      isOwnTransfer -> SemanticTransferBg
      isIncome -> SemanticIncomeBg
      else -> SemanticExpenseBg
    }
  val tileIcon =
    when {
      isOwnTransfer -> Icons.Filled.SwapHoriz
      isIncome -> Icons.AutoMirrored.Filled.CallReceived
      else -> Icons.AutoMirrored.Filled.CallMade
    }
  val signedDisplay =
    when {
      isOwnTransfer -> Money.formatDisplayEtb(tx.amount, masked, tx.currency)
      isIncome -> Money.formatDisplayEtb(tx.amount, masked, tx.currency, includeSign = true)
      else -> "-${Money.formatDisplayEtb(tx.totalDebited, masked, tx.currency)}"
    }

  val formattedTime = remember(tx.timestamp, calendarMode, isAmharic) {
    EthiopianCalendar.formatDateWithTime(tx.timestamp, calendarMode, isAmharic)
  }

  BirrCard(
    shape = RoundedCornerShape(18.dp),
    shadowElevation = 2.dp,
    borderColor =
      if (isBulkSelected) MaterialTheme.colorScheme.primary
      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
    onClick = onClick,
    onLongClick = onLongClick,
    modifier = modifier.fillMaxWidth().testTag("tx_row_${tx.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (isBulkMode) {
          Icon(
            imageVector =
              if (isBulkSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = if (isBulkSelected) "Selected" else "Not selected",
            tint =
              if (isBulkSelected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = tileBg,
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = tileIcon,
              contentDescription = null,
              tint = amountColor,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text =
              tx.counterpartyName
                ?: tx.billerName
                ?: tx.packageName
                ?: "${account?.displayName ?: tx.rawSender} Entry",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${account?.displayName ?: tx.rawSender} · $formattedTime",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = signedDisplay,
            style = MaterialTheme.typography.titleSmall.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = amountColor,
          )
          if (tx.totalFees > Money.ZERO) {
            Text(
              text = if (masked) "Fee •••" else "Fee ${tx.totalFees.toPlainString()}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Surface(
          color =
            if (category == null) MaterialTheme.colorScheme.errorContainer
            else Color(category.colorHex).copy(alpha = 0.14f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = category?.name ?: "Tap to categorize",
            style = MaterialTheme.typography.labelSmall,
            color =
              if (category == null) MaterialTheme.colorScheme.onErrorContainer
              else Color(category.colorHex),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        if (splitCount > 0) {
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "Split ($splitCount)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        }

        tx.tags.take(3).forEach { tag ->
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "#$tag",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        }

        if (tx.source == TransactionSource.VOICE) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "Voice",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            )
          }
        }

        if (tx.isForSomeoneElse) {
          Text(
            text = "For someone else",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
        }

        if (tx.parseConfidence == ParseConfidence.LOW) {
          Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = "Balance discrepancy or low confidence",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      if (isOwnTransfer) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Own Transfer · Excluded from totals",
            style = MaterialTheme.typography.labelSmall,
            color = SemanticTransfer,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!tx.isTransferConfirmed) {
              AssistChip(
                onClick = onConfirmOwnTransfer,
                leadingIcon = {
                  Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Confirm") },
              )
            }
            AssistChip(
              onClick = onUndoOwnTransfer,
              label = { Text("Undo") },
              modifier = Modifier.testTag("undo_transfer_${tx.id}"),
            )
          }
        }
      }
    }
  }
}
