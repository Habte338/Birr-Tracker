package com.example.ui.phase5

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.domain.budget.BudgetAlertEvent
import com.example.domain.calendar.EthiopianCalendar
import com.example.domain.ledger.BudgetAlertLevel
import com.example.domain.ledger.BudgetProgress
import com.example.domain.ledger.CashFlowForecast
import com.example.domain.ledger.DashboardInsightsSnapshot
import com.example.domain.ledger.FeesBreakdown
import com.example.domain.ledger.MonthOverMonthSummary
import com.example.domain.ledger.UpcomingObligation
import com.example.domain.model.CalendarMode
import com.example.domain.model.Money
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase3.ExtendedFeaturesUiState
import com.example.ui.theme.BirrCard
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.birrStaggeredEntrance
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun InsightsAndBudgetsTab(
  state: BirrTrackerUiState,
  onSelectInsightsMonth: (YearMonth) -> Unit,
  onSaveBudgetLimit: (categoryId: Long, month: YearMonth, limitText: String) -> String?,
  onDeleteBudget: (budgetId: Long) -> Unit,
  onDismissAlerts: () -> Unit,
  modifier: Modifier = Modifier,
  onToggleBalanceMask: () -> Unit = {},
  onToggleItemBalanceMask: (String) -> Unit = { _ -> onToggleBalanceMask() },
  extState: ExtendedFeaturesUiState = ExtendedFeaturesUiState(),
  calendarMode: CalendarMode = extState.calendarMode,
  isAmharic: Boolean = false,
  listState: LazyListState = rememberLazyListState(),
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val insights = state.dashboardInsights
  val isMasked = state.securitySettings.isItemMasked(BalanceMaskKeys.HERO_INSIGHTS)
  var showBudgetDialog by remember { mutableStateOf(false) }
  var editingCategoryId by remember { mutableStateOf<Long?>(null) }
  var useSparklineChart by remember { mutableStateOf(true) }

  var hasNotifPermission by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
    )
  }
  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted
    }

  val monthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.US) }

  LazyColumn(
    state = listState,
    modifier = modifier.fillMaxSize().testTag("insights_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Month Selector Chips
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        state.insightsAvailableMonths.forEach { ym ->
          val chipLabel =
            if (calendarMode == CalendarMode.GREGORIAN) ym.format(monthFmt)
            else EthiopianCalendar.formatMonthHeader(ym, calendarMode, isAmharic)
          FilterChip(
            selected = ym == insights.yearMonth,
            onClick = { onSelectInsightsMonth(ym) },
            label = { Text(chipLabel) },
            modifier = Modifier.testTag("insights_month_${ym}"),
          )
        }
      }
    }

    // Optional Notification Permission Prompt (API 33+)
    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Filled.NotificationsActive, contentDescription = null)
              Text("Enable Budget Alerts", style = MaterialTheme.typography.titleSmall)
            }
            Text(
              text = stringResource(R.string.budget_notif_permission_rationale),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            AssistChip(
              onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              label = { Text("Allow Notifications") },
              modifier = Modifier.testTag("allow_budget_notif_btn"),
            )
          }
        }
      }
    }

    // Newly Fired Threshold Alerts Banner
    if (state.recentBudgetAlerts.isNotEmpty()) {
      item {
        TriggeredAlertsBanner(
          alerts = state.recentBudgetAlerts,
          onDismiss = onDismissAlerts,
        )
      }
    }

    // Hero Monthly Summary & MoM Comparison Card
    item {
      MonthlyInsightsHeroCard(
        insights = insights,
        masked = isMasked,
        calendarMode = calendarMode,
        isAmharic = isAmharic,
        onToggleBalanceMask = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_INSIGHTS) },
      )
    }

    // Month-over-Month Detailed Comparison Card
    item {
      MonthOverMonthComparisonCard(
        mom = extState.monthOverMonth,
        masked = isMasked,
        modifier = Modifier.birrStaggeredEntrance(1),
      )
    }

    // Fees & 15% VAT Breakdown Card
    item {
      FeesAndVatBreakdownCard(
        monthFees = extState.currentMonthFees,
        yearFees = extState.currentYearFees,
        masked = isMasked,
        modifier = Modifier.birrStaggeredEntrance(2),
      )
    }

    // 30-Day Cash-Flow Forecast & Upcoming Obligations Card
    item {
      CashFlowForecastCard(
        forecast = extState.cashFlowForecast,
        obligations = extState.upcomingObligations,
        masked = isMasked,
        modifier = Modifier.birrStaggeredEntrance(3),
      )
    }

    // Monthly Budget Overview Card (Image 2 style)
    if (insights.budgetProgressList.isNotEmpty()) {
      item {
        val totalRemaining =
          Money.normalizeScale(insights.totalBudgeted.subtract(insights.totalBudgetSpent))
        val ratio =
          if (insights.totalBudgeted > BigDecimal.ZERO) {
            insights.totalBudgetSpent
              .divide(insights.totalBudgeted, 4, RoundingMode.HALF_UP)
              .toFloat()
              .coerceIn(0f, 1f)
          } else 0f

        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Monthly Budget",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (totalRemaining >= Money.ZERO) {
                  "${Money.formatDisplayEtb(totalRemaining, isMasked)} remaining"
                } else {
                  "${Money.formatDisplayEtb(totalRemaining.abs(), isMasked)} over limit"
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
              progress = { ratio },
              color = if (totalRemaining < Money.ZERO) SemanticExpense else SemanticIncome,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(8.dp)),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Spent ${Money.formatDisplayEtb(insights.totalBudgetSpent, isMasked)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = SemanticExpense,
              )
              Text(
                text = "Cap ${Money.formatDisplayEtb(insights.totalBudgeted, isMasked)}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    // Spending by Category Card (Donut left + Legend right on wider widths)
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = "Spending by Category",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
          )
          if (insights.categorySlices.isEmpty()) {
            Text(
              text = "No expenses recorded in ${insights.yearMonth.format(monthFmt)} yet.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
              val sideBySide = maxWidth >= 340.dp
              if (sideBySide) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  CategoryDonutChart(
                    slices = insights.categorySlices,
                    totalExpense = insights.summary.totalExpense,
                    masked = isMasked,
                    modifier = Modifier.size(144.dp),
                  )
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    insights.categorySlices.take(6).forEach { slice ->
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                          modifier = Modifier.weight(1f).padding(end = 6.dp),
                        ) {
                          Box(
                            modifier =
                              Modifier.size(9.dp)
                                .clip(CircleShape)
                                .background(Color(slice.colorHex))
                          )
                          Text(
                            text = slice.categoryName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        Text(
                          text = Money.formatDisplayEtb(slice.amount, isMasked),
                          style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                          ),
                        )
                      }
                    }
                  }
                }
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CategoryDonutChart(
                      slices = insights.categorySlices,
                      totalExpense = insights.summary.totalExpense,
                      masked = isMasked,
                    )
                  }
                  HorizontalDivider()
                  insights.categorySlices.forEach { slice ->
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
                        Box(
                          modifier =
                            Modifier.size(10.dp)
                              .clip(CircleShape)
                              .background(Color(slice.colorHex))
                        )
                        Text(
                          text = "${slice.categoryName} (${slice.transactionCount})",
                          style = MaterialTheme.typography.bodyMedium,
                        )
                      }
                      Text(
                        text = "${Money.formatDisplayEtb(slice.amount, isMasked)} · ${slice.percentOfTotal}%",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // Budgets Header
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Category Budgets",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
          )
          Text(
            text =
              if (insights.budgetProgressList.isEmpty()) {
                "Set ETB limits per category for 80% & 100% alerts"
              } else {
                "${insights.budgetProgressList.size} active category limit(s)"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = {
            editingCategoryId = null
            showBudgetDialog = true
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.testTag("add_budget_btn"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.action_set_budget))
        }
      }
    }

    if (insights.budgetProgressList.isEmpty()) {
      item {
        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "No Monthly Budgets Set for ${insights.yearMonth.format(monthFmt)}",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = "Tap “Set Budget” to cap categories like Food, Gym, or Transport. Birr Tracker alerts you automatically at 80% and 100%.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      itemsIndexed(insights.budgetProgressList, key = { _, it -> it.budget.id }) { idx, progress ->
        BudgetProgressCard(
          progress = progress,
          masked = isMasked,
          modifier = Modifier.birrStaggeredEntrance(idx),
          onEdit = {
            editingCategoryId = progress.category.id
            showBudgetDialog = true
          },
          onDelete = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onDeleteBudget(progress.budget.id)
          },
        )
      }
    }

    // Daily Expense Trend Chart (Interactive Sparkline / Bar toggle)
    item {
      BirrCard(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
              text = "Daily Expense Trend",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.semantics { heading() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = useSparklineChart,
                onClick = { useSparklineChart = true },
                label = { Text("Sparkline") },
                modifier = Modifier.testTag("chart_mode_sparkline"),
              )
              FilterChip(
                selected = !useSparklineChart,
                onClick = { useSparklineChart = false },
                label = { Text("Bars") },
                modifier = Modifier.testTag("chart_mode_bars"),
              )
            }
          }
          if (useSparklineChart) {
            DailyExpenseSparklineChart(points = insights.dailyTrend, masked = isMasked)
          } else {
            DailyExpenseBarChart(points = insights.dailyTrend, masked = isMasked)
          }
        }
      }
    }

    // Top Merchants / Payees
    if (insights.topMerchants.isNotEmpty()) {
      item {
        BirrCard(
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = "Top Merchants & People",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.semantics { heading() },
            )
            insights.topMerchants.forEachIndexed { idx, (name, amount) ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(30.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                  Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = Money.formatDisplayEtb(amount, isMasked),
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                  ),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showBudgetDialog) {
    BudgetEditorDialog(
      yearMonth = insights.yearMonth,
      categories = state.categories,
      existingBudgets = insights.budgetProgressList.map { it.budget },
      initialCategoryId = editingCategoryId,
      onDismiss = { showBudgetDialog = false },
      onSave = { catId, limitText ->
        val err = onSaveBudgetLimit(catId, insights.yearMonth, limitText)
        if (err == null) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        err
      },
    )
  }
}

@Composable
private fun TriggeredAlertsBanner(
  alerts: List<BudgetAlertEvent>,
  onDismiss: () -> Unit,
) {
  val hasExceeded = alerts.any { it.level == BudgetAlertLevel.EXCEEDED_100 }
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (hasExceeded) MaterialTheme.colorScheme.errorContainer
          else MaterialTheme.colorScheme.tertiaryContainer
      ),
    shape = RoundedCornerShape(18.dp),
    modifier = Modifier.fillMaxWidth().testTag("budget_alert_banner"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
          Text("Budget Threshold Triggered", style = MaterialTheme.typography.titleSmall)
        }
        TextButton(onClick = onDismiss) { Text("Dismiss") }
      }
      alerts.forEach { alert ->
        Text(
          text = alert.toBannerMessage(),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

@Composable
private fun MonthlyInsightsHeroCard(
  insights: DashboardInsightsSnapshot,
  masked: Boolean,
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  onToggleBalanceMask: () -> Unit,
) {
  val monthTitle = remember(insights.yearMonth, calendarMode, isAmharic) {
    if (calendarMode == CalendarMode.GREGORIAN) {
      insights.yearMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
    } else {
      EthiopianCalendar.formatMonthHeader(insights.yearMonth, calendarMode, isAmharic)
    }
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
        .testTag("insights_hero_card")
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      drawCircle(
        color = Color.White.copy(alpha = 0.06f),
        radius = size.maxDimension * 0.40f,
        center = Offset(size.width * 0.90f, size.height * 0.14f),
      )
      drawCircle(
        color = Color.White.copy(alpha = 0.08f),
        radius = size.maxDimension * 0.24f,
        center = Offset(size.width * 0.86f, size.height * 0.88f),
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
        Text(
          text = "$monthTitle Overview",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White.copy(alpha = 0.92f),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          insights.savingsRatePercent?.let { rate ->
            Surface(
              color = Color.White.copy(alpha = 0.18f),
              shape = RoundedCornerShape(10.dp),
            ) {
              Text(
                text = "Savings $rate%",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
          IconButton(
            onClick = onToggleBalanceMask,
            modifier = Modifier.size(36.dp).testTag("mask_btn_hero_insights"),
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
      }

      Text(
        text = Money.formatDisplayEtb(insights.summary.netCashflow, masked, includeSign = true),
        style = MaterialTheme.typography.headlineMedium.copy(
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        ),
        color = Color.White,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = "Income",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
          )
          Text(
            text = Money.formatDisplayEtb(insights.summary.totalIncome, masked, includeSign = true),
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color(0xFF6EE7B7),
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          val deltaText =
            insights.expenseDeltaPercent?.let { delta ->
              if (delta >= 0) " (+$delta% vs prev)" else " ($delta% vs prev)"
            }.orEmpty()
          Text(
            text = "Expenses$deltaText",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
          )
          Text(
            text = "-${Money.formatDisplayEtb(insights.summary.totalExpense, masked)}",
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color(0xFFFCA5A5),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Fees: ${Money.formatDisplayEtb(insights.summary.totalFees, masked)}",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.72f),
        )
        Text(
          text = "${insights.activeAlertCount} alert(s) · ${insights.summary.includedCount} counted",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.72f),
        )
      }
    }
  }
}

@Composable
private fun BudgetProgressCard(
  progress: BudgetProgress,
  masked: Boolean,
  modifier: Modifier = Modifier,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  val statusLabel =
    when (progress.alertLevel) {
      BudgetAlertLevel.EXCEEDED_100 -> "100% Exceeded"
      BudgetAlertLevel.WARNING_80 -> "80% Warning"
      BudgetAlertLevel.NORMAL -> "On Track"
    }
  val indicatorColor =
    when (progress.alertLevel) {
      BudgetAlertLevel.EXCEEDED_100 -> SemanticExpense
      BudgetAlertLevel.WARNING_80 -> SemanticWarning
      BudgetAlertLevel.NORMAL -> MaterialTheme.colorScheme.primary
    }
  val ratio =
    if (progress.budget.monthlyLimit > BigDecimal.ZERO) {
      (progress.percentUsed.toFloat() / 100f).coerceIn(0f, 1f)
    } else 0f

  BirrCard(
    shape = RoundedCornerShape(18.dp),
    modifier = modifier.fillMaxWidth().testTag("budget_card_${progress.budget.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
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
          Box(
            modifier =
              Modifier.size(12.dp)
                .clip(CircleShape)
                .background(Color(progress.category.colorHex))
          )
          Text(
            text = progress.category.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Surface(
            color = indicatorColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "$statusLabel · ${progress.percentUsed}%",
              style = MaterialTheme.typography.labelSmall,
              color = indicatorColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Row {
          IconButton(
            onClick = onEdit,
            modifier = Modifier.testTag("edit_budget_${progress.budget.id}"),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Edit ${progress.category.name} budget")
          }
          IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("delete_budget_${progress.budget.id}"),
          ) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete ${progress.category.name} budget")
          }
        }
      }

      LinearProgressIndicator(
        progress = { ratio },
        color = indicatorColor,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Spent: ${Money.formatDisplayEtb(progress.spent, masked)}",
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
        Text(
          text =
            if (progress.remaining >= Money.ZERO) {
              "Left: ${Money.formatDisplayEtb(progress.remaining, masked)}"
            } else {
              "Over by ${Money.formatDisplayEtb(progress.remaining.abs(), masked)}"
            },
          style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          color =
            if (progress.remaining < Money.ZERO) SemanticExpense
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun MonthOverMonthComparisonCard(
  mom: MonthOverMonthSummary,
  masked: Boolean,
  modifier: Modifier = Modifier,
) {
  BirrCard(
    modifier = modifier.fillMaxWidth().testTag("mom_comparison_card"),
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
        Text(
          text = "Month-over-Month Comparison",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { heading() },
        )
        mom.spendDeltaPercent?.let { pct ->
          val isHigher = mom.spendDelta > Money.ZERO
          Surface(
            color =
              if (isHigher) SemanticExpense.copy(alpha = 0.14f)
              else SemanticIncome.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = if (pct >= 0) "+$pct%" else "$pct%",
              style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
              ),
              color = if (isHigher) SemanticExpense else SemanticIncome,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }
      Text(
        text = mom.plainLanguageHeadline,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      HorizontalDivider()
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("This Month Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = Money.formatDisplayEtb(mom.currentSpend, masked),
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
            color = SemanticExpense,
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text("Last Month Spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = Money.formatDisplayEtb(mom.previousSpend, masked),
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text("This Month Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = Money.formatDisplayEtb(mom.currentIncome, masked),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = SemanticIncome,
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text("Last Month Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(
            text = Money.formatDisplayEtb(mom.previousIncome, masked),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          )
        }
      }
    }
  }
}

@Composable
private fun FeesAndVatBreakdownCard(
  monthFees: FeesBreakdown,
  yearFees: FeesBreakdown,
  masked: Boolean,
  modifier: Modifier = Modifier,
) {
  BirrCard(
    modifier = modifier.fillMaxWidth().testTag("fees_breakdown_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Fees & 15% VAT Breakdown",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = "${monthFees.transactionsWithFeesCount} txns",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      InsightsBreakdownLine("Service Fees (${monthFees.periodLabel})", Money.formatDisplayEtb(monthFees.serviceFees, masked))
      InsightsBreakdownLine("15% VAT on Fees", Money.formatDisplayEtb(monthFees.vatFees, masked))
      InsightsBreakdownLine("Disaster & Other Charges", Money.formatDisplayEtb(monthFees.disasterAndOtherFees, masked))
      HorizontalDivider()
      InsightsBreakdownLine("This Month Total Fees", Money.formatDisplayEtb(monthFees.totalFees, masked), bold = true)
      InsightsBreakdownLine("Year-to-Date (${yearFees.periodLabel}) Fees", Money.formatDisplayEtb(yearFees.totalFees, masked))
    }
  }
}

@Composable
private fun CashFlowForecastCard(
  forecast: CashFlowForecast,
  obligations: List<UpcomingObligation>,
  masked: Boolean,
  modifier: Modifier = Modifier,
) {
  val isDeficit = forecast.projectedBalanceAfterBills < Money.ZERO
  BirrCard(
    borderColor =
      if (isDeficit) SemanticExpense.copy(alpha = 0.45f)
      else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f),
    modifier = modifier.fillMaxWidth().testTag("cashflow_forecast_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "30-Day Cash-Flow Forecast",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { heading() },
        )
        forecast.estimatedRunwayDays?.let { days ->
          Surface(
            color = if (isDeficit) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = if (isDeficit) "Deficit Risk" else "$days d runway",
              style = MaterialTheme.typography.labelSmall,
              color = if (isDeficit) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }
      Text(
        text = forecast.summaryLine,
        style = MaterialTheme.typography.bodySmall,
        color = if (isDeficit) SemanticExpense else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      HorizontalDivider()
      InsightsBreakdownLine("Upcoming Recurring Bills (30d)", Money.formatDisplayEtb(forecast.upcomingRecurring30d, masked))
      InsightsBreakdownLine("Upcoming Equb Rounds (30d)", Money.formatDisplayEtb(forecast.upcomingEqub30d, masked))
      InsightsBreakdownLine("Avg Daily Spend (30d)", Money.formatDisplayEtb(forecast.avgDailySpend30d, masked))
      InsightsBreakdownLine(
        "Projected Net After Obligations",
        Money.formatDisplayEtb(forecast.projectedBalanceAfterBills, masked, includeSign = true),
        bold = true,
      )
      if (obligations.isNotEmpty()) {
        HorizontalDivider()
        Text(
          text = "Upcoming Commitments (${obligations.size})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        obligations.take(4).forEach { ob ->
          InsightsBreakdownLine(
            label = ob.title + if (ob.isOverdue) " (Overdue)" else "",
            value = Money.formatDisplayEtb(ob.amountEtb, masked),
          )
        }
      }
    }
  }
}

@Composable
private fun InsightsBreakdownLine(
  label: String,
  value: String,
  bold: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
      color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f).padding(end = 8.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
      ),
    )
  }
}
