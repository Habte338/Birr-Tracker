package com.example.ui.phase4

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ai.VoiceParsedDraft
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.TransactionType
import com.example.ui.phase3.VoiceEntryUiState
import com.example.ui.theme.LocalReduceMotion

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceEntrySheet(
  voiceState: VoiceEntryUiState,
  accounts: List<Account>,
  categories: List<Category>,
  onDismiss: () -> Unit,
  onStartRecording: () -> Unit,
  onStopRecordingAndParse: () -> Unit,
  onCancelRecording: () -> Unit,
  onParseText: (String) -> Unit,
  onResetState: () -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onOfflineQuickFill: ((String) -> Unit)? = null,
  voiceAmplitude: Int = 0,
  onConfirmSave: (
    accountId: Long?,
    type: TransactionType,
    amountText: String,
    categoryId: Long?,
    counterparty: String,
    notes: String,
    confidenceLabel: String,
  ) -> String?,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var hasMicPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var permissionDeniedOnce by remember { mutableStateOf(false) }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasMicPermission = granted
      if (granted) {
        permissionDeniedOnce = false
        onStartRecording()
      } else {
        permissionDeniedOnce = true
      }
    }

  var phraseInput by remember { mutableStateOf("") }

  val quickSamples = remember {
    listOf(
      "Paid 350 birr for lunch at Tomoca from Telebirr",
      "ከቴሌብር ለትራንስፖርት 120 ብር ከፈልኩ",
      "Received 5,000 birr freelance income into CBE",
    )
  }

  ModalBottomSheet(
    onDismissRequest = {
      onResetState()
      onDismiss()
    },
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.voice_sheet_title),
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = stringResource(R.string.voice_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = "EN · አማ",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }

      if (!hasMicPermission) {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.voice_mic_permission_rationale),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (permissionDeniedOnce) {
              Text(
                text = "Microphone permission denied. Grant it to record voice, or type/dictate an English or Amharic phrase below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }

      // Recording / Capture Card
      Card(
        colors =
          CardDefaults.cardColors(
            containerColor =
              if (voiceState is VoiceEntryUiState.Recording) MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.primaryContainer
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          when (voiceState) {
            is VoiceEntryUiState.Recording -> {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.GraphicEq,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text = "Listening… speak amount, item & account",
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
              LiveVoiceWaveform(
                amplitude = voiceAmplitude,
                modifier = Modifier.fillMaxWidth().height(42.dp).testTag("live_voice_waveform"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = onCancelRecording,
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("voice_cancel_btn"),
                ) {
                  Text("Cancel")
                }
                Button(
                  onClick = onStopRecordingAndParse,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.error,
                      contentColor = MaterialTheme.colorScheme.onError,
                    ),
                  modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("voice_stop_btn"),
                ) {
                  Icon(Icons.Filled.Stop, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(stringResource(R.string.action_stop_recording))
                }
              }
            }

            is VoiceEntryUiState.Parsing -> {
              CircularProgressIndicator(modifier = Modifier.size(32.dp).testTag("voice_parsing_spinner"))
              Text(
                text = "Analyzing & extracting ETB details across active AI providers…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }

            else -> {
              Button(
                onClick = {
                  if (hasMicPermission) {
                    onStartRecording()
                  } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("voice_record_btn"),
              ) {
                Icon(Icons.Filled.Mic, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  if (hasMicPermission) stringResource(R.string.action_start_recording)
                  else "Enable Microphone & Speak"
                )
              }
            }
          }
        }
      }

      // Dictation / Quick Phrase Fallback (works with keyboard voice typing in EN & Amharic)
      AnimatedVisibility(visible = voiceState !is VoiceEntryUiState.DraftReady) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Or type / keyboard-dictate in English or አማርኛ",
            style = MaterialTheme.typography.labelLarge,
          )
          OutlinedTextField(
            value = phraseInput,
            onValueChange = { phraseInput = it },
            placeholder = { Text("e.g. \"Paid 250 birr at Kaldi's\" or \"ለምሳ 350 ብር ከፈልኩ\"") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("voice_phrase_input"),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            quickSamples.forEachIndexed { idx, sample ->
              AssistChip(
                onClick = { phraseInput = sample },
                label = { Text(sample, maxLines = 1) },
                modifier = Modifier.testTag("voice_sample_chip_$idx"),
              )
            }
          }
          OutlinedButton(
            onClick = { onParseText(phraseInput) },
            enabled = phraseInput.isNotBlank() && voiceState !is VoiceEntryUiState.Parsing,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("parse_voice_text_btn"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_parse_transcript))
          }
        }
      }

      if (voiceState is VoiceEntryUiState.Error) {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
          modifier = Modifier.fillMaxWidth().testTag("voice_error_card"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = voiceState.message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.testTag("voice_error_text"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (onOfflineQuickFill != null && phraseInput.isNotBlank()) {
                OutlinedButton(
                  onClick = { onOfflineQuickFill(phraseInput) },
                  modifier = Modifier.testTag("voice_offline_quick_fill_btn"),
                ) {
                  Text("Offline Quick Fill")
                }
              }
              TextButton(onClick = onResetState) { Text("Dismiss") }
            }
          }
        }
      }

      if (voiceState is VoiceEntryUiState.DraftReady) {
        VoiceConfirmationCard(
          draft = voiceState.draft,
          accounts = accounts,
          categories = categories,
          onReRecord = onResetState,
          onCreateCategoryAndSelect = onCreateCategoryAndSelect,
          onConfirmSave = { accId, type, amountText, catId, counterparty, notes, conf ->
            val err = onConfirmSave(accId, type, amountText, catId, counterparty, notes, conf)
            if (err == null) {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onDismiss()
            }
            err
          },
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceConfirmationCard(
  draft: VoiceParsedDraft,
  accounts: List<Account>,
  categories: List<Category>,
  onReRecord: () -> Unit,
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit,
  onConfirmSave: (
    accountId: Long?,
    type: TransactionType,
    amountText: String,
    categoryId: Long?,
    counterparty: String,
    notes: String,
    confidenceLabel: String,
  ) -> String?,
) {
  var selectedAccountId by remember(draft) { mutableStateOf(draft.matchedAccountId) }
  var selectedType by remember(draft) { mutableStateOf(draft.transactionType) }
  var amountInput by remember(draft) { mutableStateOf(draft.amount.toPlainString()) }
  var selectedCategoryId by remember(draft) { mutableStateOf(draft.matchedCategoryId) }
  var counterpartyInput by remember(draft) { mutableStateOf(draft.counterpartyOrMerchant.orEmpty()) }
  var notesInput by remember(draft) { mutableStateOf(draft.notes.orEmpty()) }
  var validationError by remember(draft) { mutableStateOf<String?>(null) }

  val selectableCategories = remember(categories) {
    categories.filter { !it.isInternalTransfer }.ifEmpty { categories }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    modifier = Modifier.fillMaxWidth().testTag("voice_confirmation_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Review & Confirm Entry",
          style = MaterialTheme.typography.titleMedium,
        )
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            text = "${draft.detectedLanguage} · ${draft.confidenceLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        text = "“${draft.transcript}”",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      val providerBadge = draft.attributionLabel ?: draft.statusBanner
      providerBadge?.let { banner ->
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth().testTag("voice_provider_attribution"),
        ) {
          Text(
            text = banner,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }

      HorizontalDivider()

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income")
          .forEach { (txType, label) ->
            FilterChip(
              selected = selectedType == txType,
              onClick = { selectedType = txType },
              label = { Text(label) },
              modifier = Modifier.testTag("voice_type_${txType.name.lowercase()}"),
            )
          }
      }

      OutlinedTextField(
        value = amountInput,
        onValueChange = {
          amountInput = it
          validationError = null
        },
        label = { Text("Amount (ETB)") },
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("voice_confirm_amount_input"),
      )

      Text(
        text =
          if (draft.accountHint != null) "Account (detected “${draft.accountHint}”)"
          else "Account",
        style = MaterialTheme.typography.labelLarge,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        accounts.forEach { acc ->
          FilterChip(
            selected = selectedAccountId == acc.id,
            onClick = { selectedAccountId = acc.id },
            leadingIcon =
              if (selectedAccountId == acc.id) {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else null,
            label = { Text(acc.displayName) },
            modifier = Modifier.testTag("voice_account_chip_${acc.id}"),
          )
        }
        val cashSelected = selectedAccountId == null
        FilterChip(
          selected = cashSelected,
          onClick = { selectedAccountId = null },
          leadingIcon =
            if (cashSelected) {
              { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
          label = { Text("Cash Wallet") },
          modifier = Modifier.testTag("voice_account_cash"),
        )
      }

      var showInlineNewCategory by remember { mutableStateOf(false) }
      var newCategoryDraft by remember { mutableStateOf("") }

      Text("Category", style = MaterialTheme.typography.labelLarge)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        selectableCategories.forEach { cat ->
          val isSelected = selectedCategoryId == cat.id
          FilterChip(
            selected = isSelected,
            onClick = { selectedCategoryId = cat.id },
            leadingIcon =
              if (isSelected) {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else null,
            label = { Text(cat.name) },
            modifier = Modifier.testTag("voice_category_chip_${cat.id}"),
          )
        }
        AssistChip(
          onClick = { showInlineNewCategory = !showInlineNewCategory },
          leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("New") },
        )
      }

      if (showInlineNewCategory) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = newCategoryDraft,
            onValueChange = { newCategoryDraft = it },
            label = { Text("Category name (e.g. Gym)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = {
              val clean = newCategoryDraft.trim()
              if (clean.isNotEmpty()) {
                onCreateCategoryAndSelect(clean) { createdId ->
                  selectedCategoryId = createdId
                  newCategoryDraft = ""
                  showInlineNewCategory = false
                }
              }
            },
            enabled = newCategoryDraft.isNotBlank(),
          ) {
            Text("Add")
          }
        }
      }

      OutlinedTextField(
        value = counterpartyInput,
        onValueChange = { counterpartyInput = it },
        label = { Text("Merchant / Counterparty (optional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("voice_confirm_counterparty_input"),
      )

      OutlinedTextField(
        value = notesInput,
        onValueChange = { notesInput = it },
        label = { Text("Notes (optional)") },
        maxLines = 2,
        modifier = Modifier.fillMaxWidth().testTag("voice_confirm_notes_input"),
      )

      validationError?.let { err ->
        Text(
          text = err,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onReRecord,
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("voice_rerecord_btn"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Try Again")
        }
        Button(
          onClick = {
            validationError =
              onConfirmSave(
                selectedAccountId,
                selectedType,
                amountInput,
                selectedCategoryId,
                counterpartyInput,
                notesInput,
                draft.confidenceLabel,
              )
          },
          modifier = Modifier.weight(1.5f).heightIn(min = 48.dp).testTag("confirm_voice_save_btn"),
        ) {
          Text(stringResource(R.string.action_confirm_voice_entry))
        }
      }
    }
  }
}

@Composable
private fun LiveVoiceWaveform(
  amplitude: Int,
  modifier: Modifier = Modifier,
) {
  val reduceMotion = LocalReduceMotion.current
  val barCount = 24
  val levels = remember { mutableStateListOf<Float>().apply { repeat(barCount) { add(0.18f) } } }

  LaunchedEffect(amplitude, reduceMotion) {
    if (reduceMotion) return@LaunchedEffect
    val normalized = (amplitude.coerceIn(0, 16_000) / 16_000f).coerceIn(0.14f, 1.0f)
    if (levels.isNotEmpty()) {
      levels.removeAt(0)
      levels.add(normalized)
    }
  }

  val barColor = MaterialTheme.colorScheme.error
  Canvas(modifier = modifier) {
    val gap = 4.dp.toPx()
    val totalGap = gap * (barCount - 1)
    val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(3f)
    val maxHeight = size.height
    levels.forEachIndexed { idx, level ->
      val barHeight = (maxHeight * level).coerceAtLeast(maxHeight * 0.16f)
      val x = idx * (barWidth + gap)
      val y = (maxHeight - barHeight) / 2f
      drawRoundRect(
        color = barColor.copy(alpha = 0.45f + 0.55f * level),
        topLeft = Offset(x, y),
        size = Size(barWidth, barHeight),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }
  }
}
