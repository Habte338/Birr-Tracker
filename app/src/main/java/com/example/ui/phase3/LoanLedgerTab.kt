package com.example.ui.phase3

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.domain.categorization.NameSuggestionHelper
import com.example.domain.ledger.LoanAndCashCalculator
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.Money
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.LoanHeroGradientEnd
import com.example.ui.theme.LoanHeroGradientMid
import com.example.ui.theme.LoanHeroGradientStart
import com.example.ui.theme.SemanticBorrowed
import com.example.ui.theme.SemanticBorrowedBg
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticLent
import com.example.ui.theme.SemanticLentBg
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class LoanFilter(val label: String) {
  OPEN("Open"),
  LENT("I Lent"),
  BORROWED("I Borrowed"),
  PAID("Paid"),
  ALL("All"),
}

@Composable
fun LoanLedgerTab(
  state: BirrTrackerUiState,
  onAddLoan: (String, String, LoanDirection, Long, Long?, String) -> String?,
  onMarkPaid: (Long) -> Unit,
  onReopenLoan: (Long) -> Unit,
  onDeleteLoan: (Long) -> Unit,
  onSendWeeklyReminderNow: () -> String,
  onToggleItemBalanceMask: (String) -> Unit,
  modifier: Modifier = Modifier,
  savedNameSuggestions: List<String> = emptyList(),
  listState: LazyListState = rememberLazyListState(),
) {
  val haptics = LocalHapticFeedback.current
  val summary = state.loanSummary
  val masked = state.securitySettings.isItemMasked(BalanceMaskKeys.HERO_LOANS)
  var selectedFilter by remember { mutableStateOf(LoanFilter.OPEN) }
  var showAddDialog by remember { mutableStateOf(false) }
  var reminderFeedback by remember { mutableStateOf<String?>(null) }

  val displayedLoans =
    remember(state.loans, selectedFilter) {
      when (selectedFilter) {
        LoanFilter.OPEN -> state.loans.filter { !it.isPaid }
        LoanFilter.LENT -> state.loans.filter { !it.isPaid && it.direction == LoanDirection.LENT }
        LoanFilter.BORROWED ->
          state.loans.filter { !it.isPaid && it.direction == LoanDirection.BORROWED }
        LoanFilter.PAID -> state.loans.filter { it.isPaid }
        LoanFilter.ALL -> state.loans
      }
    }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize().testTag("loans_list"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Hero Loan Position Card
      item {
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
                  colors = listOf(LoanHeroGradientStart, LoanHeroGradientMid, LoanHeroGradientEnd)
                )
              )
        ) {
          Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
              color = Color.White.copy(alpha = 0.06f),
              radius = size.maxDimension * 0.38f,
              center = Offset(size.width * 0.92f, size.height * 0.14f),
            )
            drawCircle(
              color = Color.White.copy(alpha = 0.08f),
              radius = size.maxDimension * 0.24f,
              center = Offset(size.width * 0.85f, size.height * 0.86f),
              style = Stroke(width = 2.5f),
            )
          }

          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Loan Ledger · Net Position",
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White.copy(alpha = 0.85f),
                )
                Text(
                  text = "${summary.openCount} open · ${summary.paidCount} settled",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.70f),
                )
              }
              IconButton(
                onClick = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_LOANS) },
                modifier = Modifier.size(40.dp).testTag("mask_btn_hero_loans"),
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
                text = Money.formatDisplayEtb(summary.netLoanPosition, masked, includeSign = true),
                style =
                  MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                color = Color.White,
                modifier = Modifier.weight(1f).testTag("loan_net_balance_text"),
              )
              Button(
                onClick = { showAddDialog = true },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = HeroAccentGold,
                    contentColor = HeroOnGold,
                  ),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 44.dp).testTag("add_loan_btn"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Loan", fontWeight = FontWeight.Bold)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              LoanStatMiniPill(
                label = "I Lent (Owed to me)",
                value = Money.formatDisplayEtb(summary.totalLentOpen, masked),
                accent = Color(0xFF6EE7B7),
                modifier = Modifier.weight(1f),
              )
              LoanStatMiniPill(
                label = "I Borrowed (I owe)",
                value = Money.formatDisplayEtb(summary.totalBorrowedOpen, masked),
                accent = Color(0xFFFDBA74),
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }

      // Weekly Open Loans Reminder Card
      item {
        val hasOverdue = summary.overdueCount > 0
        val reminderContainer =
          if (hasOverdue) MaterialTheme.colorScheme.errorContainer
          else MaterialTheme.colorScheme.surface
        val reminderTitleColor =
          if (hasOverdue) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurface
        val reminderSecondaryColor =
          if (hasOverdue) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurfaceVariant
        val reminderBorderColor =
          if (hasOverdue) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.outlineVariant
        val reminderBadgeBg =
          if (hasOverdue) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.primaryContainer
        val reminderBadgeFg =
          if (hasOverdue) MaterialTheme.colorScheme.onError
          else MaterialTheme.colorScheme.onPrimaryContainer

        BirrCard(
          containerColor = reminderContainer,
          borderColor = reminderBorderColor,
          modifier = Modifier.fillMaxWidth().testTag("weekly_loan_reminder_card"),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = reminderBadgeBg,
                  modifier = Modifier.size(38.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector =
                        if (hasOverdue) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                      contentDescription = null,
                      tint = reminderBadgeFg,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                }
                Column {
                  Text(
                    text = "Weekly Open Loan Reminder",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = reminderTitleColor,
                  )
                  Text(
                    text =
                      when {
                        summary.openCount == 0 -> "All loans settled · no open reminders"
                        summary.overdueCount > 0 ->
                          "${summary.openCount} open · ${summary.overdueCount} overdue"
                        summary.dueThisWeekCount > 0 ->
                          "${summary.openCount} open · ${summary.dueThisWeekCount} due within 7 days"
                        else -> "${summary.openCount} open entry(ies) tracked weekly"
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = reminderSecondaryColor,
                    fontWeight = if (hasOverdue) FontWeight.SemiBold else FontWeight.Normal,
                  )
                }
              }
            }

            if (summary.openLoans.isNotEmpty()) {
              HorizontalDivider(
                color =
                  if (hasOverdue) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                  else MaterialTheme.colorScheme.outlineVariant,
              )
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                summary.openLoans.take(4).forEach { openLoan ->
                  val isLent = openLoan.direction == LoanDirection.LENT
                  val isItemOverdue = LoanAndCashCalculator.isOverdue(openLoan)
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text =
                          "${openLoan.personName} · ${if (isLent) "Lent" else "Borrowed"}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = reminderTitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = LoanAndCashCalculator.dueStatusLabel(openLoan.dueDateMillis, openLoan.isPaid),
                        style = MaterialTheme.typography.labelSmall,
                        color =
                          when {
                            hasOverdue -> MaterialTheme.colorScheme.onErrorContainer
                            isItemOverdue -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                          },
                        fontWeight = if (isItemOverdue) FontWeight.SemiBold else FontWeight.Normal,
                      )
                    }
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Text(
                        text = Money.formatDisplayEtb(openLoan.amount, masked),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                        color =
                          when {
                            hasOverdue -> MaterialTheme.colorScheme.onErrorContainer
                            isLent -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                          },
                      )
                      TextButton(
                        onClick = { onMarkPaid(openLoan.id) },
                        colors = ButtonDefaults.textButtonColors(contentColor = reminderTitleColor),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                      ) {
                        Text("Paid", fontWeight = FontWeight.SemiBold)
                      }
                    }
                  }
                }
              }
            }

            OutlinedButton(
              onClick = { reminderFeedback = onSendWeeklyReminderNow() },
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  contentColor = if (hasOverdue) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                ),
              border =
                BorderStroke(
                  1.dp,
                  if (hasOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("send_loan_reminder_btn"),
            ) {
              Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Send Weekly Reminder Now")
            }

            reminderFeedback?.let { msg ->
              Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = reminderTitleColor,
                modifier = Modifier.testTag("loan_reminder_status"),
              )
            }
          }
        }
      }

      // Filter Chips
      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          LoanFilter.entries.forEach { filter ->
            FilterChip(
              selected = selectedFilter == filter,
              onClick = { selectedFilter = filter },
              label = { Text(filter.label) },
              modifier = Modifier.testTag("loan_filter_${filter.name.lowercase()}"),
            )
          }
        }
      }

      // Section Header
      item {
        BirrSectionHeader(
          title = "${selectedFilter.label} Loans",
          trailingText = "${displayedLoans.size} item(s)",
        )
      }

      if (displayedLoans.isEmpty()) {
        item {
          BirrCard(modifier = Modifier.fillMaxWidth()) {
            Column(
              modifier = Modifier.padding(22.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.Handshake,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Text(
                text =
                  if (state.loans.isEmpty()) "No Loans Recorded Yet"
                  else "No Loans in \"${selectedFilter.label}\"",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  "Track money you lend to friends/family or borrow from others with due dates and weekly reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(displayedLoans, key = { it.id }) { loan ->
          LoanEntryCard(
            loan = loan,
            masked = masked,
            onMarkPaid = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onMarkPaid(loan.id)
            },
            onReopen = { onReopenLoan(loan.id) },
            onDelete = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onDeleteLoan(loan.id)
            },
          )
        }
      }
    }
    if (showAddDialog) {
      AddLoanDialog(
        savedNameSuggestions = savedNameSuggestions,
        onDismiss = { showAddDialog = false },
        onSave = { name, amountText, dir, loanDate, dueDate, notes ->
          val err = onAddLoan(name, amountText, dir, loanDate, dueDate, notes)
          if (err == null) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            showAddDialog = false
          }
          err
        },
      )
    }
  }
}

@Composable
private fun LoanStatMiniPill(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = Color.White.copy(alpha = 0.13f),
    shape = RoundedCornerShape(14.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.80f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
        color = accent,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun LoanEntryCard(
  loan: LoanEntry,
  masked: Boolean,
  onMarkPaid: () -> Unit,
  onReopen: () -> Unit,
  onDelete: () -> Unit,
) {
  val isLent = loan.direction == LoanDirection.LENT
  val isOverdue = LoanAndCashCalculator.isOverdue(loan)
  val badgeBg = if (isLent) SemanticLentBg else SemanticBorrowedBg
  val badgeFg = if (isLent) SemanticLent else SemanticBorrowed
  val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US) }
  val zone = remember { ZoneId.of("Africa/Addis_Ababa") }
  val loanDateText =
    remember(loan.loanDateMillis) {
      Instant.ofEpochMilli(loan.loanDateMillis).atZone(zone).toLocalDate().format(dateFmt)
    }
  val dueText =
    remember(loan.dueDateMillis, loan.isPaid, loan.paidAtMillis) {
      if (loan.isPaid && loan.paidAtMillis != null) {
        val paidDate = Instant.ofEpochMilli(loan.paidAtMillis).atZone(zone).toLocalDate().format(dateFmt)
        "Paid on $paidDate"
      } else {
        LoanAndCashCalculator.dueStatusLabel(loan.dueDateMillis, loan.isPaid)
      }
    }

  BirrCard(
    borderColor =
      when {
        isOverdue -> SemanticExpense.copy(alpha = 0.45f)
        loan.isPaid -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outlineVariant
      },
    modifier = Modifier.fillMaxWidth().testTag("loan_card_${loan.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = badgeBg,
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector =
                if (isLent) Icons.AutoMirrored.Filled.CallMade
                else Icons.AutoMirrored.Filled.CallReceived,
              contentDescription = null,
              tint = badgeFg,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = loan.personName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
              Text(
                text = loan.direction.label,
                style = MaterialTheme.typography.labelSmall,
                color = badgeFg,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
            if (loan.isPaid) {
              Surface(
                color = SemanticIncome.copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = "Settled",
                  style = MaterialTheme.typography.labelSmall,
                  color = SemanticIncome,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
              }
            }
          }
        }

        Text(
          text = Money.formatDisplayEtb(loan.amount, masked),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
          color = if (loan.isPaid) MaterialTheme.colorScheme.onSurfaceVariant else badgeFg,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Date: $loanDateText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = dueText,
          style = MaterialTheme.typography.labelSmall,
          color =
            when {
              isOverdue -> SemanticExpense
              loan.isPaid -> SemanticIncome
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
          fontWeight = if (isOverdue) FontWeight.Bold else FontWeight.Medium,
        )
      }

      loan.notes?.takeIf { it.isNotBlank() }?.let { note ->
        Text(
          text = note,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (!loan.isPaid) {
          Button(
            onClick = onMarkPaid,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("mark_loan_paid_${loan.id}"),
          ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Mark as Paid", fontWeight = FontWeight.SemiBold)
          }
        } else {
          OutlinedButton(
            onClick = onReopen,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("reopen_loan_${loan.id}"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reopen")
          }
        }

        Spacer(modifier = Modifier.width(8.dp))

        IconButton(
          onClick = onDelete,
          modifier = Modifier.size(44.dp).testTag("delete_loan_${loan.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Delete loan entry for ${loan.personName}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddLoanDialog(
  savedNameSuggestions: List<String> = emptyList(),
  onDismiss: () -> Unit,
  onSave: (String, String, LoanDirection, Long, Long?, String) -> String?,
) {
  val zone = remember { ZoneId.of("Africa/Addis_Ababa") }
  val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US) }
  val todayMillis = remember { System.currentTimeMillis() }

  var direction by remember { mutableStateOf(LoanDirection.LENT) }
  var personName by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var loanDateMillis by remember { mutableLongStateOf(todayMillis) }
  var dueDateMillis by remember { mutableStateOf<Long?>(todayMillis + 7L * 86_400_000L) }
  var notes by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  var pickingLoanDate by remember { mutableStateOf(false) }
  var pickingDueDate by remember { mutableStateOf(false) }

  val filteredNameSuggestions =
    remember(savedNameSuggestions, personName) {
      NameSuggestionHelper.filterSuggestions(savedNameSuggestions, personName, limit = 5)
    }

  val loanDateStr =
    remember(loanDateMillis) {
      Instant.ofEpochMilli(loanDateMillis).atZone(zone).toLocalDate().format(dateFmt)
    }
  val dueDateStr =
    remember(dueDateMillis) {
      dueDateMillis?.let {
        Instant.ofEpochMilli(it).atZone(zone).toLocalDate().format(dateFmt)
      } ?: "No due date"
    }

  BackHandler(onBack = onDismiss)
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
          .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
    )
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 4.dp,
      shadowElevation = 8.dp,
      modifier =
        Modifier.padding(20.dp)
          .fillMaxWidth()
          .widthIn(max = 440.dp)
          .heightIn(max = 640.dp)
          .pointerInput(Unit) { detectTapGestures {} },
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text("New Loan Entry", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Column(
          modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("Direction", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            LoanDirection.entries.forEach { dir ->
              FilterChip(
                selected = direction == dir,
                onClick = { direction = dir },
                label = { Text(dir.label) },
                modifier = Modifier.weight(1f).testTag("loan_dir_${dir.name.lowercase()}"),
              )
            }
          }

          OutlinedTextField(
            value = personName,
            onValueChange = {
              personName = it
              errorText = null
            },
            label = { Text("Person Name") },
            placeholder = { Text("e.g. Dawit / Abeba") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("loan_person_input"),
          )

          if (filteredNameSuggestions.isNotEmpty()) {
            FlowRow(
              modifier = Modifier.fillMaxWidth().testTag("loan_name_suggestions_row"),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              filteredNameSuggestions.forEachIndexed { idx, suggestion ->
                AssistChip(
                  onClick = {
                    personName = suggestion
                    errorText = null
                  },
                  label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  modifier = Modifier.testTag("loan_name_suggestion_$idx"),
                )
              }
            }
          }

          OutlinedTextField(
            value = amountText,
            onValueChange = {
              amountText = it
              errorText = null
            },
            label = { Text("Amount (ETB)") },
            placeholder = { Text("e.g. 2500") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("loan_amount_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { pickingLoanDate = true },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).testTag("loan_date_picker_btn"),
            ) {
              Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Date: $loanDateStr", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }

          Text("Due Date: $dueDateStr", style = MaterialTheme.typography.labelLarge)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(7L to "+7d", 14L to "+14d", 30L to "+30d").forEach { (days, label) ->
              val targetMs = loanDateMillis + days * 86_400_000L
              FilterChip(
                selected = dueDateMillis == targetMs,
                onClick = { dueDateMillis = targetMs },
                label = { Text(label) },
              )
            }
            FilterChip(
              selected = dueDateMillis == null,
              onClick = { dueDateMillis = null },
              label = { Text("None") },
            )
            OutlinedButton(
              onClick = { pickingDueDate = true },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("loan_due_picker_btn"),
            ) {
              Icon(Icons.Filled.EventAvailable, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Pick")
            }
          }

          OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Note (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("loan_notes_input"),
          )

          errorText?.let { err ->
            Text(
              text = err,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val err = onSave(personName, amountText, direction, loanDateMillis, dueDateMillis, notes)
              if (err != null) errorText = err
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("save_loan_btn"),
          ) {
            Text("Save Loan")
          }
        }
      }
    }
  }

  if (pickingLoanDate) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = loanDateMillis)
    DatePickerDialog(
      onDismissRequest = { pickingLoanDate = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { loanDateMillis = it }
            pickingLoanDate = false
          }
        ) { Text("OK") }
      },
      dismissButton = {
        TextButton(onClick = { pickingLoanDate = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }

  if (pickingDueDate) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueDateMillis ?: loanDateMillis)
    DatePickerDialog(
      onDismissRequest = { pickingDueDate = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { dueDateMillis = it }
            pickingDueDate = false
          }
        ) { Text("OK") }
      },
      dismissButton = {
        TextButton(onClick = { pickingDueDate = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}
