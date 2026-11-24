package com.example.ui.phase2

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.core.ai.AiProvider
import com.example.data.ai.AiStreamState
import com.example.domain.model.Transaction
import com.example.ui.theme.SemanticExpense
import com.example.ui.theme.SemanticIncome
import com.example.ui.theme.SemanticTransfer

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
) {
  var geminiPrompt by remember { mutableStateOf("Summarize my imported ETB balances, total fees, and transfers.") }
  val categoriesById = remember(state.categories) { state.categories.associateBy { it.id } }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Cloud Firestore Backup Card
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = stringResource(R.string.cloud_sync_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
        }
        Text(
          text = "Live Firestore backup for user ${currentUserId.take(8)}… · Cloud accounts: ${state.cloudAccountsCount} · Cloud transactions: ${state.cloudTransactionsCount}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = { onSyncCloud(currentUserId) },
          enabled = state.actions.cloudSyncState !is CloudSyncUiState.Syncing,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sync_cloud_button"),
        ) {
          if (state.actions.cloudSyncState is CloudSyncUiState.Syncing) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Text(stringResource(R.string.action_sync_cloud))
          }
        }

        val syncFeedback =
          when (val sync = state.actions.cloudSyncState) {
            is CloudSyncUiState.Success ->
              "Synced ${sync.result.accountsSynced} accounts and ${sync.result.transactionsSynced} parsed entries to Firestore."
            is CloudSyncUiState.Error -> sync.message
            else -> state.cloudListenerError
          }
        val isSyncError =
          state.actions.cloudSyncState is CloudSyncUiState.Error || state.cloudListenerError != null
        if (syncFeedback != null) {
          Surface(
            color =
              if (isSyncError) MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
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
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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

        OutlinedButton(
          onClick = { onAskGemini(geminiPrompt) },
          enabled = state.actions.aiInsightState !is AiStreamState.Loading,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ask_gemini_button"),
        ) {
          if (state.actions.aiInsightState is AiStreamState.Loading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          } else {
            Text(stringResource(R.string.action_ask_gemini))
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

        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
}
