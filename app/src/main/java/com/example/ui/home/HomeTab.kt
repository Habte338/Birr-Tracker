package com.example.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.security.BalanceMaskKeys
import com.example.domain.calendar.EthiopianCalendar
import com.example.domain.model.CalendarMode
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.theme.AnimatedBirrBalanceText
import com.example.ui.theme.BirrCard
import com.example.ui.theme.BirrSectionHeader
import com.example.ui.theme.BirrSkeletonCard
import com.example.ui.theme.birrStaggeredEntrance
import com.example.ui.theme.BudgetRingExceeded
import com.example.ui.theme.BudgetRingSafe
import com.example.ui.theme.BudgetRingWarning
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeTab(
  state: BirrTrackerUiState,
  onOpenAccounts: () -> Unit,
  onOpenReviewQueue: () -> Unit,
  onToggleBalanceMask: () -> Unit,
  onToggleItemBalanceMask: (String) -> Unit,
  modifier: Modifier = Modifier,
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  listState: LazyListState = rememberLazyListState(),
) {
  val masked = state.securitySettings.isItemMasked(BalanceMaskKeys.HERO_LEDGER)
  val nowMillis = remember { System.currentTimeMillis() }
  val ethiopianDate = remember(nowMillis) { EthiopianCalendar.toEthiopian(nowMillis) }
  val gregDateLabel = remember(nowMillis) {
    Instant.ofEpochMilli(nowMillis).atZone(ZoneId.of("Africa/Addis_Ababa"))
      .format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy", Locale.US))
  }

  val dateSubtitle =
    when (calendarMode) {
      CalendarMode.GREGORIAN -> gregDateLabel
      CalendarMode.ETHIOPIAN -> "${ethiopianDate.formatShort(isAmharic)} ${if (isAmharic) "ዓ.ም." else "E.C."}"
      CalendarMode.BOTH -> "${ethiopianDate.formatShort(isAmharic)} · $gregDateLabel"
    }
  val reviewCount = state.periodSummary.needsReviewCount + state.unparsedSms.size

  LazyColumn(
    state = listState,
    modifier = modifier.fillMaxSize().testTag("home_tab_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Total Net Balance Hero Card (3-second glanceability)
    item {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .shadow(
              elevation = 6.dp,
              shape = RoundedCornerShape(26.dp),
              ambientColor = Color.Black.copy(alpha = 0.18f),
              spotColor = Color.Black.copy(alpha = 0.2f),
            )
            .clip(RoundedCornerShape(26.dp))
            .background(
              Brush.linearGradient(
                colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd)
              )
            )
            .testTag("home_hero_card")
      ) {
        Canvas(modifier = Modifier.matchParentSize()) {
          drawCircle(
            color = Color.White.copy(alpha = 0.05f),
            radius = size.maxDimension * 0.4f,
            center = Offset(size.width * 0.88f, size.height * 0.15f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.07f),
            radius = size.maxDimension * 0.28f,
            center = Offset(size.width * 0.84f, size.height * 0.85f),
            style = Stroke(width = 3f),
          )
        }

        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Total Net Balance",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
              )
              Text(
                text = dateSubtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
              )
            }
            IconButton(
              onClick = onToggleBalanceMask,
              modifier = Modifier.size(40.dp).testTag("home_mask_toggle_btn"),
            ) {
              Icon(
                imageVector = if (masked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = null,
                tint = Color.White,
              )
            }
          }

          AnimatedBirrBalanceText(
            amount = state.totalNetAccountsBalance,
            masked = masked,
            style = MaterialTheme.typography.headlineLarge.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.testTag("home_total_net_balance"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              color = Color.White.copy(alpha = 0.15f),
              shape = RoundedCornerShape(10.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = HeroAccentGold, modifier = Modifier.size(14.dp))
                Text(
                  text = "Stored on your device",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
            }

            if (reviewCount > 0) {
              Surface(
                color = HeroAccentGold,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenReviewQueue).testTag("home_review_chip"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = HeroOnGold, modifier = Modifier.size(14.dp))
                  Text(
                    text = "$reviewCount Need Review",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = HeroOnGold,
                  )
                }
              }
            }
          }
        }
      }
    }

    // 2. Today / Week / Month Income-Expense Strip
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SummaryStripTile(
          label = "Month Income",
          amount = state.periodSummary.totalIncome,
          masked = masked,
          isIncome = true,
          modifier = Modifier.weight(1f),
          testTag = "home_strip_income",
        )
        SummaryStripTile(
          label = "Month Expense",
          amount = state.periodSummary.totalExpense,
          masked = masked,
          isIncome = false,
          modifier = Modifier.weight(1f),
          testTag = "home_strip_expense",
        )
      }
    }

    // 3. Horizontal Swipe Carousel of Account Cards
    item {
      BirrSectionHeader(
        title = "Accounts & Wallets",
        trailingText = "Manage (${state.accounts.size})",
        modifier = Modifier.clickable(onClick = onOpenAccounts).testTag("home_open_accounts_header"),
      )
    }

    if (state.accounts.isEmpty()) {
      item {
        BirrSkeletonCard(lines = 2)
      }
    } else {
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("home_accounts_carousel"),
        ) {
          items(state.accounts, key = { it.id }) { acc ->
            val accMasked = state.securitySettings.isItemMasked(BalanceMaskKeys.accountKey(acc.id))
            Card(
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.width(220.dp).testTag("home_account_card_${acc.id}"),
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
                    text = acc.senderType.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                  )
                  IconButton(
                    onClick = { onToggleItemBalanceMask(BalanceMaskKeys.accountKey(acc.id)) },
                    modifier = Modifier.size(32.dp).testTag("home_mask_btn_acc_${acc.id}"),
                  ) {
                    Icon(
                      imageVector = if (accMasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
                Text(
                  text = acc.displayName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = Money.formatDisplayEtb(acc.currentBalance ?: Money.ZERO, accMasked, acc.currency),
                  style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }

    // 4. Budget Progress Rings & Insights Snapshot
    item {
      BirrSectionHeader(title = "Monthly Budget Health")
    }

    item {
      BirrCard(modifier = Modifier.fillMaxWidth().testTag("home_budget_health_card")) {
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
              text = "Spending Pace & Budget Status",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Icon(Icons.Filled.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          }

          val exp = state.periodSummary.totalExpense
          val inc = state.periodSummary.totalIncome
          val ratio =
            remember(exp, inc) {
              if (inc > BigDecimal.ZERO) {
                exp.multiply(BigDecimal(100)).divide(inc, 0, java.math.RoundingMode.HALF_UP).toInt().coerceIn(0, 150)
              } else 0
            }

          val ringColor = when {
            ratio >= 100 -> BudgetRingExceeded
            ratio >= 80 -> BudgetRingWarning
            else -> BudgetRingSafe
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              color = ringColor.copy(alpha = 0.15f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.size(64.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = "$ratio%",
                  style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                  color = ringColor,
                )
              }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = when {
                  ratio >= 100 -> "Monthly expenses have exceeded income."
                  ratio >= 80 -> "High spending pace detected (>80% of income)."
                  else -> "Spending is within a safe savings margin."
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = "Spent ${Money.formatDisplayEtb(exp, masked)} of ${Money.formatDisplayEtb(inc, masked)} income",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    // 5. Short Recent Transactions List
    item {
      BirrSectionHeader(
        title = "Recent Transactions",
        trailingText = "${state.allTransactions.size} total",
      )
    }

    if (state.allTransactions.isEmpty()) {
      item {
        BirrCard(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "No transactions recorded yet. Scan SMS inbox or add a cash expense to get started.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      itemsIndexed(state.allTransactions.take(5), key = { _, tx -> tx.id }) { idx, tx ->
        HomeTransactionRowCard(
          tx = tx,
          masked = masked,
          calendarMode = calendarMode,
          isAmharic = isAmharic,
          modifier = Modifier.birrStaggeredEntrance(idx),
        )
      }
    }
  }
}

@Composable
private fun SummaryStripTile(
  label: String,
  amount: BigDecimal,
  masked: Boolean,
  isIncome: Boolean,
  modifier: Modifier = Modifier,
  testTag: String,
) {
  BirrCard(
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier.testTag(testTag),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (isIncome) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
          contentDescription = null,
          tint = if (isIncome) SemanticIncome else SemanticExpense,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      AnimatedBirrBalanceText(
        amount = amount,
        masked = masked,
        includeSign = true,
        style = MaterialTheme.typography.titleMedium.copy(
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        ),
        color = if (isIncome) SemanticIncome else SemanticExpense,
      )
    }
  }
}

@Composable
private fun HomeTransactionRowCard(
  tx: Transaction,
  masked: Boolean,
  calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  isAmharic: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val isIncome = tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN
  val timeText = remember(tx.timestamp, calendarMode, isAmharic) {
    EthiopianCalendar.formatDateWithTime(tx.timestamp, calendarMode, isAmharic)
  }

  BirrCard(modifier = modifier.fillMaxWidth().testTag("home_tx_row_${tx.id}")) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isIncome) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isIncome) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
            contentDescription = null,
            tint = if (isIncome) SemanticIncome else SemanticExpense,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = tx.counterpartyName ?: tx.notes ?: "Transaction",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = timeText,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      AnimatedBirrBalanceText(
        amount = if (isIncome) tx.amount else tx.totalDebited,
        masked = masked,
        includeSign = true,
        style = MaterialTheme.typography.titleSmall.copy(
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
        ),
        color = if (isIncome) SemanticIncome else SemanticExpense,
      )
    }
  }
}
