package com.example.ui.phase3

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.security.BalanceMaskKeys
import com.example.domain.model.Account
import com.example.domain.model.Money
import com.example.ui.theme.HeroAccentGold
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.HeroOnGold
import com.example.ui.theme.SemanticExpenseBg
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticIncomeBg
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AccountsTab(
  state: BirrTrackerUiState,
  onRenameAccount: (Long, String) -> Unit,
  onVerifyAllBalances: () -> Unit,
  onOpenAccountTransactions: (Long) -> Unit,
  modifier: Modifier = Modifier,
  onToggleBalanceMask: () -> Unit = {},
  onToggleItemBalanceMask: (String) -> Unit = { _ -> onToggleBalanceMask() },
) {
  var accountToRename by remember { mutableStateOf<Account?>(null) }
  val security = state.securitySettings
  val heroMasked = security.isItemMasked(BalanceMaskKeys.HERO_ACCOUNTS)

  val txCountByAccount = remember(state.allTransactions) {
    state.allTransactions.groupingBy { it.accountId }.eachCount()
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("accounts_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Box(
        modifier =
          Modifier.fillMaxWidth()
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
            radius = size.maxDimension * 0.40f,
            center = Offset(size.width * 0.90f, size.height * 0.16f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = size.maxDimension * 0.25f,
            center = Offset(size.width * 0.86f, size.height * 0.85f),
            style = Stroke(width = 2.5f),
          )
        }

        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                Icons.Filled.AccountBalanceWallet,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
              )
              Text(
                text = "Total Net Balance (${state.accounts.size} Accounts)",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.semantics { heading() },
              )
            }
            IconButton(
              onClick = { onToggleItemBalanceMask(BalanceMaskKeys.HERO_ACCOUNTS) },
              modifier = Modifier.size(40.dp).testTag("mask_btn_hero_accounts"),
            ) {
              Icon(
                imageVector = if (heroMasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription =
                  stringResource(
                    if (heroMasked) R.string.action_unmask_balances else R.string.action_mask_balances
                  ),
                tint = Color.White,
              )
            }
          }

          Text(
            text = Money.formatDisplayEtb(state.totalNetAccountsBalance, heroMasked),
            style = MaterialTheme.typography.headlineMedium.copy(
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.testTag("hero_accounts_balance_text"),
          )

          Button(
            onClick = onVerifyAllBalances,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = HeroAccentGold,
                contentColor = HeroOnGold,
              ),
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("verify_balances_button"),
          ) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_verify_balances), fontWeight = FontWeight.SemiBold)
          }

          state.extras.balanceAuditBanner?.let { banner ->
            Surface(
              color = Color.White.copy(alpha = 0.14f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = banner,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    }

    if (state.accounts.isEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "No Telebirr or bank accounts created yet. Scan SMS or import sample fixtures to auto-discover accounts.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(18.dp),
          )
        }
      }
    } else {
      items(state.accounts, key = { it.id }) { account ->
        val txCount = txCountByAccount[account.id] ?: 0
        val accountMaskKey = BalanceMaskKeys.accountKey(account.id)
        val accountMasked = security.isItemMasked(accountMaskKey)
        val updatedLabel = remember(account.lastBalanceUpdatedAt) {
          account.lastBalanceUpdatedAt?.let { ts ->
            val dt = Instant.ofEpochMilli(ts).atZone(ZoneId.of("Africa/Addis_Ababa"))
            DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm", Locale.US).format(dt)
          } ?: "No SMS balance yet"
        }

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth().testTag("account_card_${account.id}"),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.primaryContainer,
                  modifier = Modifier.size(44.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = account.displayName.take(2).uppercase(Locale.US),
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${account.senderType.name} · ${account.maskedNumber ?: "Default Wallet"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { onToggleItemBalanceMask(accountMaskKey) },
                  modifier = Modifier.testTag("mask_btn_account_${account.id}"),
                ) {
                  Icon(
                    imageVector =
                      if (accountMasked) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription =
                      if (accountMasked) "Show ${account.displayName} balance"
                      else "Hide ${account.displayName} balance",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = { accountToRename = account },
                  modifier = Modifier.testTag("rename_account_${account.id}"),
                ) {
                  Icon(Icons.Filled.Edit, contentDescription = "Rename ${account.displayName}")
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  account.currentBalance?.let {
                    Money.formatDisplayEtb(it, accountMasked, account.currency)
                  } ?: "Balance pending",
                style = MaterialTheme.typography.titleLarge.copy(
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("account_balance_${account.id}"),
              )
              Surface(
                color =
                  if (account.hasBalanceDiscrepancy) SemanticExpenseBg else SemanticIncomeBg,
                shape = RoundedCornerShape(10.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector =
                      if (account.hasBalanceDiscrepancy) Icons.Filled.Warning
                      else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint =
                      if (account.hasBalanceDiscrepancy) MaterialTheme.colorScheme.error
                      else SemanticIncome,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text =
                      if (account.hasBalanceDiscrepancy) "Check chain"
                      else "Chain verified",
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (account.hasBalanceDiscrepancy) MaterialTheme.colorScheme.error
                      else SemanticIncome,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "$txCount tx · $updatedLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              AssistChip(
                onClick = { onOpenAccountTransactions(account.id) },
                label = { Text("View Ledger") },
              )
            }
          }
        }
      }
    }
  }

  accountToRename?.let { target ->
    var draftName by remember(target.id) { mutableStateOf(target.displayName) }
    AlertDialog(
      onDismissRequest = { accountToRename = null },
      title = { Text("Rename Account") },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it },
          label = { Text("Display name (e.g. CBE main)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_account_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameAccount(target.id, draftName)
            accountToRename = null
          },
          enabled = draftName.isNotBlank(),
          modifier = Modifier.testTag("confirm_rename_account_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { accountToRename = null }) { Text("Cancel") }
      },
    )
  }
}
