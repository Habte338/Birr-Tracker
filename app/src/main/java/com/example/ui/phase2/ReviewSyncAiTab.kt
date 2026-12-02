package com.example.ui.phase2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ai.AiProvider
import com.example.data.ai.AiStreamState
import com.example.domain.model.Transaction
import com.example.ui.theme.BirrCard
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticTransfer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewSyncAiTab(
  currentUserId: String,
  state: Phase2UiState,
  onSyncCloud: (String) -> Unit,
  onAskGemini: (String) -> Unit,
  onSuggestCategoryWithAi: (Transaction) -> Unit,
  onApplyCategory: (Long, Long) -> Unit,
  modifier: Modifier = Modifier,
  activeAiLabel: String = "Gemini (${AiProvider.GEMINI_FIREBASE_FREE_MODEL})",
  onOpenAiSettings: (() -> Unit)? = null,
  onBuildPayloadPreview: ((String) -> String)? = null,
  onToggleCloudSync: (Boolean) -> Unit = {},
) {
  var geminiPrompt by remember { mutableStateOf("Summarize my imported ETB balances, total fees, and transfers.") }
  var payloadPreviewDialogText by remember { mutableStateOf<String?>(null) }
  val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Cloud Firestore Backup & Auto-Sync Card
    BirrCard(
      modifier = Modifier.fillMaxWidth(),
    ) {
      val syncState = state.actions.cloudSyncState
      val isBusy = syncState is CloudSyncUiState.Syncing || syncState is CloudSyncUiState.Restoring
      val (badgeLabel, badgeContainer, badgeContent) =
        when {
          !state.cloudSyncEnabled ->
            Triple(
              "Sync off",
              MaterialTheme.colorScheme.surfaceVariant,
              MaterialTheme.colorScheme.onSurfaceVariant,
            )
          syncState is CloudSyncUiState.Restoring ->
            Triple(
              "Restoring…",
              MaterialTheme.colorScheme.primaryContainer,
              MaterialTheme.colorScheme.onPrimaryContainer,
            )
          syncState is CloudSyncUiState.Syncing ->
            Triple(
              "Syncing…",
              MaterialTheme.colorScheme.primaryContainer,
              MaterialTheme.colorScheme.onPrimaryContainer,
            )
          syncState is CloudSyncUiState.OfflineQueued ->
            Triple(
              "Offline (${syncState.pendingCount} queued)",
              MaterialTheme.colorScheme.secondaryContainer,
              MaterialTheme.colorScheme.onSecondaryContainer,
            )
          syncState is CloudSyncUiState.Error ->
            Triple(
              "Sync issue",
              MaterialTheme.colorScheme.errorContainer,
              MaterialTheme.colorScheme.onErrorContainer,
            )
          state.pendingSyncCount > 0 ->
            Triple(
              "${state.pendingSyncCount} pending",
              MaterialTheme.colorScheme.secondaryContainer,
              MaterialTheme.colorScheme.onSecondaryContainer,
            )
          else ->
            Triple(
              "Auto-sync on",
              SemanticIncome.copy(alpha = 0.14f),
              SemanticIncome,
            )
        }

      Column(
        modifier = Modifier.padding(16.dp),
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
              imageVector =
                when (syncState) {
                  is CloudSyncUiState.OfflineQueued -> Icons.Filled.CloudOff
                  is CloudSyncUiState.Syncing,
                  is CloudSyncUiState.Restoring -> Icons.Filled.CloudSync
                  is CloudSyncUiState.Error -> Icons.Filled.Warning
                  else -> Icons.Filled.CloudDone
                },
              contentDescription = null,
              tint =
                if (syncState is CloudSyncUiState.Error) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )
            Text(
              text = stringResource(R.string.cloud_sync_title),
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.semantics { heading() },
            )
          }
          Surface(
            color = badgeContainer,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("cloud_sync_status_badge"),
          ) {
            Text(
              text = badgeLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = badgeContent,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        val lastSyncedLabel =
          remember(state.lastCloudSyncAtMillis) {
            if (state.lastCloudSyncAtMillis > 0L) {
              val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
              "Last synced: ${fmt.format(Date(state.lastCloudSyncAtMillis))}"
            } else {
              "Initial backup pending"
            }
          }
        Text(
          text = "Account ${currentUserId.take(8)}… · $lastSyncedLabel",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_sync_counts_row"),
        ) {
          CloudMetricPill(label = "Categories", count = state.cloudCategoriesCount)
          CloudMetricPill(label = "Rules", count = state.cloudRulesCount)
          CloudMetricPill(label = "Accounts", count = state.cloudAccountsCount)
          CloudMetricPill(label = "Entries", count = state.cloudTransactionsCount)
          CloudMetricPill(label = "Budgets", count = state.cloudBudgetsCount)
          CloudMetricPill(label = "Loans", count = state.cloudLoansCount)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
              text = "Cloud Sync",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text =
                if (state.cloudSyncEnabled) {
                  "Auto-syncs structured ledger summaries to your Google account."
                } else {
                  "Off — Google Sign-In stays active, no data will be uploaded."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.cloudSyncEnabled,
            onCheckedChange = onToggleCloudSync,
            modifier = Modifier.testTag("cloud_sync_enabled_switch"),
          )
        }

        Text(
          text = stringResource(R.string.cloud_sync_privacy_note),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = { onSyncCloud(currentUserId) },
          enabled = state.cloudSyncEnabled && !isBusy,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sync_cloud_button"),
        ) {
          if (isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(
              imageVector = Icons.Filled.CloudUpload,
              contentDescription = null,
              modifier = Modifier.size(18.dp).padding(end = 4.dp),
            )
            Text(stringResource(R.string.action_sync_cloud))
          }
        }

        val syncFeedback =
          when (syncState) {
            is CloudSyncUiState.Success -> {
              val r = syncState.result
              buildString {
                append("Synced ${r.categoriesSynced} categories, ${r.rulesSynced} rules, ${r.accountsSynced} accounts, ${r.transactionsSynced} entries, ${r.budgetsSynced} budgets, ${r.loansSynced} loans.")
                if (r.restoredCount > 0) append(" (${r.restoredCount} restored from cloud)")
              }
            }
            is CloudSyncUiState.OfflineQueued ->
              "Waiting for internet — ${syncState.pendingCount} local change(s) will upload automatically when connected."
            is CloudSyncUiState.Error -> syncState.message
            else -> state.cloudListenerError
          }
        val isSyncError =
          syncState is CloudSyncUiState.Error || state.cloudListenerError != null
        if (syncFeedback != null) {
          Surface(
            color =
              if (isSyncError) MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("cloud_sync_feedback"),
          ) {
            Text(
              text = syncFeedback,
              color =
                if (isSyncError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onPrimaryContainer,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }

    // Gemini AI Insights Card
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
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column {
              Text(
                text = "AI Spending Insights",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
              )
              Text(
                text = "Active model: $activeAiLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("active_ai_model_label"),
              )
            }
          }
          if (onOpenAiSettings != null) {
            AssistChip(
              onClick = onOpenAiSettings,
              leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Providers") },
              modifier = Modifier.testTag("open_ai_providers_chip"),
            )
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AssistChip(
            onClick = { geminiPrompt = "Summarize my spending and fees in ETB." },
            label = { Text("Spending & fees") },
          )
          AssistChip(
            onClick = { geminiPrompt = "Which transactions need category review?" },
            label = { Text("Review items") },
          )
        }

        OutlinedTextField(
          value = geminiPrompt,
          onValueChange = { geminiPrompt = it },
          label = { Text("Ask about your parsed ETB ledger") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("gemini_prompt_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onBuildPayloadPreview != null) {
            OutlinedButton(
              onClick = { payloadPreviewDialogText = onBuildPayloadPreview(geminiPrompt) },
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("preview_ai_payload_btn"),
            ) {
              Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
              Text(" Payload")
            }
          }
          OutlinedButton(
            onClick = { onAskGemini(geminiPrompt) },
            enabled = state.actions.aiInsightState !is AiStreamState.Loading,
            modifier =
              Modifier.weight(if (onBuildPayloadPreview != null) 1.6f else 1f)
                .heightIn(min = 48.dp)
                .testTag("ask_gemini_button"),
          ) {
            if (state.actions.aiInsightState is AiStreamState.Loading) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Text(stringResource(R.string.action_ask_gemini))
            }
          }
        }

        when (val aiState = state.actions.aiInsightState) {
          is AiStreamState.Streaming ->
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (aiState.provider != null || aiState.modelName != null) {
                  Text(
                    text = "Streaming via ${aiState.provider?.displayName ?: "AI"} (${aiState.modelName ?: "free-tier"})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                Text(
                  text = aiState.text,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          is AiStreamState.Success ->
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                val badge =
                  aiState.attributionLabel.ifBlank {
                    aiState.provider?.let { p ->
                      "Answered by ${p.displayName} (${aiState.modelName ?: p.defaultModel})"
                    } ?: ""
                  }
                if (badge.isNotBlank()) {
                  Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("ai_insight_attribution"),
                  )
                }
                Text(
                  text = aiState.text,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          is AiStreamState.Error ->
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = MaterialTheme.shapes.medium,
              modifier = Modifier.fillMaxWidth().testTag("ai_insight_error"),
            ) {
              Text(
                text = aiState.message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
              )
            }
          else -> Unit
        }
      }
    }

    // Parsed Drafts + AI Category Suggestion
    Text(
      text = "Parsed Ledger Preview (${state.transactions.size})",
      style = MaterialTheme.typography.titleMedium,
      modifier = Modifier.semantics { heading() },
    )
    if (state.transactions.isEmpty()) {
      Text(
        text = "No transactions imported yet. Use the SMS & Parser tab to scan or test the 8 real SMS fixtures.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      state.transactions.take(15).forEach { tx ->
        val categoryName = tx.categoryId?.let { categoriesById[it]?.name } ?: "Uncategorized"
        val suggestionForThisTx =
          state.actions.aiCategorySuggestion?.takeIf { it.first == tx.id }?.second
        val amountColor =
          when {
            tx.isExcludedFromTotals -> SemanticTransfer
            tx.type.name == "INCOME" || tx.type.name == "TRANSFER_IN" -> SemanticIncome
            else -> SemanticExpense
          }

        BirrCard(
          modifier = Modifier.fillMaxWidth(),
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
              Text(
                text = tx.counterpartyName ?: tx.billerName ?: "${tx.rawSender} Entry",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "ETB ${tx.amount.toPlainString()}",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                color = amountColor,
              )
            }
            Text(
              text = "${tx.type.name} · $categoryName · Fees ${tx.totalFees.toPlainString()} · Conf ${tx.parseConfidence.name}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (tx.balanceAfter != null) {
              Text(
                text = "Balance after: ETB ${tx.balanceAfter.toPlainString()}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (tx.needsReview || tx.categoryId == null) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                AssistChip(
                  onClick = { onSuggestCategoryWithAi(tx) },
                  enabled = state.actions.isSuggestingCategoryForId != tx.id,
                  label = {
                    Text(
                      if (state.actions.isSuggestingCategoryForId == tx.id) "Asking AI..."
                      else "AI Suggest Category"
                    )
                  },
                )
                if (suggestionForThisTx != null) {
                  val matchedCategory =
                    state.categories.firstOrNull {
                      it.name.equals(suggestionForThisTx.categoryName, ignoreCase = true)
                    }
                  if (matchedCategory != null) {
                    AssistChip(
                      onClick = { onApplyCategory(tx.id, matchedCategory.id) },
                      label = { Text("Apply: ${matchedCategory.name}") },
                    )
                  }
                }
              }
              if (suggestionForThisTx != null) {
                val sourcePrefix =
                  suggestionForThisTx.attributionLabel
                    ?: suggestionForThisTx.provider?.displayName
                    ?: "AI"
                Text(
                  text = "$sourcePrefix · ${suggestionForThisTx.confidenceLabel}: ${suggestionForThisTx.rationale}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
              }
            }
          }
        }
      }
    }

    state.actions.aiSuggestionError?.let { aiErr ->
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = aiErr,
          color = MaterialTheme.colorScheme.onErrorContainer,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    // Unparsed SMS Review Queue
    if (state.unparsedSms.isNotEmpty()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text(
          text = "Unparsed / Low-Confidence Queue (${state.unparsedSms.size})",
          style = MaterialTheme.typography.titleMedium,
        )
      }
      state.unparsedSms.take(10).forEach { sms ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "${sms.senderAddress} · ${sms.parseStatus.name}",
              style = MaterialTheme.typography.labelLarge,
            )
            sms.parseError?.let { err ->
              Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }

  payloadPreviewDialogText?.let { payloadText ->
    AlertDialog(
      onDismissRequest = { payloadPreviewDialogText = null },
      title = { Text("Exact Data Sent to AI") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          Text(
            text = payloadText,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.testTag("dialog_ai_payload_preview_text"),
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { payloadPreviewDialogText = null }) { Text("Close") }
      },
    )
  }
}

@Composable
private fun CloudMetricPill(label: String, count: Int) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = count.toString(),
        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}
