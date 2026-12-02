package com.example.ui.phase2

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ai.VoiceParsedDraft
import com.example.data.sms.DetectedSmsMessage
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.Money
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import com.example.ui.phase3.ManualTransactionDialog
import com.example.ui.phase3.TransactionDetailSheet
import com.example.ui.theme.BirrCard
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetectSendersTab(
  state: Phase2UiState,
  onDetectSenders: () -> Unit,
  onBindSender: (String, SenderType) -> Unit,
  onAddOwnPhone: (String) -> Unit,
  onRemoveOwnPhone: (String) -> Unit,
  onAddOwnName: (String) -> Unit,
  onRemoveOwnName: (String) -> Unit,
  modifier: Modifier = Modifier,
  accounts: List<Account> = state.accounts,
  categories: List<Category> = state.categories,
  transactions: List<Transaction> = state.transactions,
  onInspectSender: (String) -> Unit = {},
  onCloseSenderInspector: () -> Unit = {},
  onImportSingleSms: (String, String, Long) -> Unit = { _, _, _ -> },
  onImportAllFromSender: (String, List<DetectedSmsMessage>) -> Unit = { _, _ -> },
  onCategorizeTransaction: (Transaction, Long, Boolean, String?, String) -> Unit = { _, _, _, _, _ -> },
  onSuggestCategoryWithAi: (Transaction) -> Unit = {},
  onConfirmOwnTransfer: (Transaction) -> Unit = {},
  onUndoOwnTransfer: (Transaction) -> Unit = {},
  onCreateCategoryAndSelect: (String, (Long) -> Unit) -> Unit = { _, _ -> },
  onAddManualFromSms: (Long, TransactionType, String, Long?, String, String, String, BigDecimal?) -> String? = { _, _, _, _, _, _, _, _ -> null },
  onSmartParseManual: (String, (VoiceParsedDraft) -> Unit, (String) -> Unit) -> Unit = { _, _, _ -> },
) {
  val context = LocalContext.current
  var hasSmsPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  val smsPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
      val granted = grants[Manifest.permission.READ_SMS] == true
      hasSmsPermission = granted
      if (granted) {
        onDetectSenders()
      }
    }

  var phoneDraft by remember { mutableStateOf("") }
  var nameDraft by remember { mutableStateOf("") }
  var selectedTxForDetailId by remember { mutableStateOf<Long?>(null) }
  var manualPrefillMessage by remember { mutableStateOf<DetectedSmsMessage?>(null) }

  val categoriesById = remember(categories) { categories.associateBy { it.id } }
  val accountsById = remember(accounts) { accounts.associateBy { it.id } }
  val senderStatsByAddress =
    remember(transactions) {
      transactions
        .groupBy { it.rawSender.lowercase(Locale.US) }
        .mapValues { (_, list) ->
          list.size to list.count { it.categoryId == null && !it.isExcludedFromTotals }
        }
    }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // Detect Real Senders Card
    BirrCard(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.detect_senders_title),
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text =
            "Scan SMS senders on your phone, bind a sender to Telebirr / BOA / CBE, or tap any sender card to inspect messages, import them, and assign categories.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
          onClick = {
            if (hasSmsPermission) {
              onDetectSenders()
            } else {
              smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
              )
            }
          },
          enabled = !state.actions.isDetectingSenders,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("scan_senders_button"),
        ) {
          if (state.actions.isDetectingSenders) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text(" " + stringResource(R.string.action_scan_senders))
          }
        }

        state.actions.senderActionBanner?.let { banner ->
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("sender_action_banner"),
          ) {
            Text(
              text = banner,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        if (state.actions.detectedSenders.isEmpty()) {
          Text(
            text =
              if (hasSmsPermission) {
                "No inbox senders loaded yet. Tap \"${stringResource(R.string.action_scan_senders)}\" above to inspect SMS senders and categorize messages."
              } else {
                "Tap \"${stringResource(R.string.action_scan_senders)}\" above to grant READ_SMS permission and inspect SMS senders."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          state.actions.detectedSenders.forEach { summary ->
            val (isTelebirr, isBoa, isCbe) =
              remember(summary.address, state.senderConfiguration) {
                Triple(
                  state.senderConfiguration.telebirrSenders.any {
                    it.equals(summary.address, ignoreCase = true)
                  },
                  state.senderConfiguration.boaSenders.any {
                    it.equals(summary.address, ignoreCase = true)
                  },
                  state.senderConfiguration.cbeSenders.any {
                    it.equals(summary.address, ignoreCase = true)
                  },
                )
              }
            val boundLabel =
              when {
                isTelebirr -> "Telebirr"
                isBoa -> "BOA"
                isCbe -> "CBE"
                else -> null
              }
            val (importedCount, uncategorizedCount) =
              senderStatsByAddress[summary.address.lowercase(Locale.US)] ?: (0 to 0)

            Card(
              onClick = { onInspectSender(summary.address) },
              colors =
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              modifier =
                Modifier.fillMaxWidth().testTag("detected_sender_card_${summary.address}"),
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
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Text(
                      text = summary.address,
                      style = MaterialTheme.typography.titleSmall,
                    )
                    if (boundLabel != null) {
                      Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                      ) {
                        Text(
                          text = boundLabel,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Text(
                    text = "${summary.messageCount} msgs",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }

                Text(
                  text = summary.samplePreviewRedacted,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (importedCount > 0) {
                  Text(
                    text =
                      if (uncategorizedCount > 0) {
                        "$importedCount imported · $uncategorizedCount need category — tap to categorize"
                      } else {
                        "$importedCount imported & categorized"
                      },
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (uncategorizedCount > 0) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.primary,
                  )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FilterChip(
                    selected = isTelebirr,
                    onClick = { onBindSender(summary.address, SenderType.TELEBIRR) },
                    leadingIcon =
                      if (isTelebirr) {
                        {
                          Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      } else null,
                    label = { Text(if (isTelebirr) "Telebirr" else "+ Telebirr") },
                    modifier = Modifier.testTag("bind_telebirr_${summary.address}"),
                  )
                  FilterChip(
                    selected = isBoa,
                    onClick = { onBindSender(summary.address, SenderType.BOA) },
                    leadingIcon =
                      if (isBoa) {
                        {
                          Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      } else null,
                    label = { Text(if (isBoa) "BOA" else "+ BOA") },
                    modifier = Modifier.testTag("bind_boa_${summary.address}"),
                  )
                  FilterChip(
                    selected = isCbe,
                    onClick = { onBindSender(summary.address, SenderType.CBE) },
                    leadingIcon =
                      if (isCbe) {
                        {
                          Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      } else null,
                    label = { Text(if (isCbe) "CBE" else "+ CBE") },
                    modifier = Modifier.testTag("bind_cbe_${summary.address}"),
                  )
                }

                OutlinedButton(
                  onClick = { onInspectSender(summary.address) },
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 44.dp)
                      .testTag("open_sender_messages_${summary.address}"),
                ) {
                  Icon(
                    Icons.Filled.Category,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("View Messages & Categorize")
                }
              }
            }
          }
        }
      }
    }

    // Active Sender Config Card
    BirrCard(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = stringResource(R.string.sender_config_title),
          style = MaterialTheme.typography.titleMedium,
        )
        SenderChannelRow("Telebirr", state.senderConfiguration.telebirrSenders)
        SenderChannelRow("BOA", state.senderConfiguration.boaSenders)
        SenderChannelRow("CBE", state.senderConfiguration.cbeSenders)
      }
    }

    // Own Phone Numbers & Name Aliases Card
    BirrCard(
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = stringResource(R.string.identity_settings_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
          )
        }
        Text(
          text = "Used to detect Telebirr packages purchased for someone else (Rule 13) and self-transfers between your accounts.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = phoneDraft,
            onValueChange = { phoneDraft = it },
            label = { Text("Own phone (e.g. 251911223344)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("own_phone_input"),
          )
          OutlinedButton(
            onClick = {
              onAddOwnPhone(phoneDraft)
              phoneDraft = ""
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("add_own_phone_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = "Add phone number")
          }
        }

        if (state.userIdentityConfig.ownPhoneNumbers.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.userIdentityConfig.ownPhoneNumbers.forEach { phone ->
              InputChip(
                selected = true,
                onClick = { onRemoveOwnPhone(phone) },
                label = { Text(phone) },
                trailingIcon = {
                  Icon(
                    Icons.Filled.Close,
                    contentDescription = "Remove $phone",
                    modifier = Modifier.size(16.dp),
                  )
                },
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = nameDraft,
            onValueChange = { nameDraft = it },
            label = { Text("Own name alias") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("own_name_input"),
          )
          OutlinedButton(
            onClick = {
              onAddOwnName(nameDraft)
              nameDraft = ""
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("add_own_name_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = "Add name alias")
          }
        }

        val unaddedSuggestions =
          remember(
            state.userIdentityConfig.suggestedNamesFromSms,
            state.userIdentityConfig.ownNameAliases,
          ) {
            state.userIdentityConfig.suggestedNamesFromSms.filter { suggested ->
              state.userIdentityConfig.ownNameAliases.none { it.equals(suggested, ignoreCase = true) }
            }
          }
        if (unaddedSuggestions.isNotEmpty()) {
          Text(
            text = "Suggested from SMS greetings (tap to confirm):",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            unaddedSuggestions.forEach { suggested ->
              AssistChip(
                onClick = { onAddOwnName(suggested) },
                label = { Text("+ $suggested") },
                modifier = Modifier.testTag("suggested_name_$suggested"),
              )
            }
          }
        }

        if (state.userIdentityConfig.ownNameAliases.isNotEmpty()) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.userIdentityConfig.ownNameAliases.forEach { alias ->
              InputChip(
                selected = true,
                onClick = { onRemoveOwnName(alias) },
                label = { Text(alias) },
                trailingIcon = {
                  Icon(
                    Icons.Filled.Close,
                    contentDescription = "Remove $alias",
                    modifier = Modifier.size(16.dp),
                  )
                },
              )
            }
          }
        }
      }
    }
  }

  // Modal Inspector for Detected Sender Messages & Categorization
  val inspectingSender = state.actions.inspectingSenderAddress
  if (inspectingSender != null) {
    val senderImportedTxs =
      remember(transactions, inspectingSender) {
        transactions.filter { it.rawSender.equals(inspectingSender, ignoreCase = true) }
      }
    SenderInspectorModalSheet(
      senderAddress = inspectingSender,
      messages = state.actions.inspectingSenderMessages,
      isLoadingMessages = state.actions.isLoadingSenderMessages,
      importedTransactions = senderImportedTxs,
      categoriesById = categoriesById,
      accountsById = accountsById,
      statusBanner = state.actions.senderActionBanner,
      onDismiss = onCloseSenderInspector,
      onImportAll = { onImportAllFromSender(inspectingSender, state.actions.inspectingSenderMessages) },
      onImportSingle = { msg -> onImportSingleSms(msg.address, msg.body, msg.timestampMillis) },
      onOpenManualForSms = { msg -> manualPrefillMessage = msg },
      onSelectTransaction = { tx -> selectedTxForDetailId = tx.id },
    )
  }

  val selectedTx =
    remember(selectedTxForDetailId, transactions) {
      selectedTxForDetailId?.let { id -> transactions.firstOrNull { it.id == id } }
    }
  if (selectedTx != null) {
    val suggestionForTx =
      state.actions.aiCategorySuggestion?.takeIf { it.first == selectedTx.id }?.second
    TransactionDetailSheet(
      transaction = selectedTx,
      account = accountsById[selectedTx.accountId],
      categories = categories,
      aiSuggestion = suggestionForTx,
      isAiSuggesting = state.actions.isSuggestingCategoryForId == selectedTx.id,
      aiError = state.actions.aiSuggestionError,
      onDismiss = { selectedTxForDetailId = null },
      onSaveCategorization = { categoryId, alwaysApply, customPattern, notes ->
        onCategorizeTransaction(selectedTx, categoryId, alwaysApply, customPattern, notes)
      },
      onSuggestWithAi = { onSuggestCategoryWithAi(selectedTx) },
      onConfirmOwnTransfer = { onConfirmOwnTransfer(selectedTx) },
      onUndoOwnTransfer = { onUndoOwnTransfer(selectedTx) },
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
    )
  }

  val pendingSmsForManual = manualPrefillMessage
  if (pendingSmsForManual != null) {
    val guessedAmount = remember(pendingSmsForManual.body) {
      extractFirstEtbAmountForManual(pendingSmsForManual.body)
    }
    ManualTransactionDialog(
      accounts = accounts,
      categories = categories,
      initialAmount = guessedAmount,
      initialCounterparty = pendingSmsForManual.address,
      initialNotes = pendingSmsForManual.redactedPreview.take(90),
      onDismiss = { manualPrefillMessage = null },
      onSmartParse = onSmartParseManual,
      onCreateCategoryAndSelect = onCreateCategoryAndSelect,
      onCreate = onAddManualFromSms,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SenderInspectorModalSheet(
  senderAddress: String,
  messages: List<DetectedSmsMessage>,
  isLoadingMessages: Boolean,
  importedTransactions: List<Transaction>,
  categoriesById: Map<Long, Category>,
  accountsById: Map<Long, Account>,
  statusBanner: String?,
  onDismiss: () -> Unit,
  onImportAll: () -> Unit,
  onImportSingle: (DetectedSmsMessage) -> Unit,
  onOpenManualForSms: (DetectedSmsMessage) -> Unit,
  onSelectTransaction: (Transaction) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM · HH:mm", Locale.US) }
  val addisZone = remember { ZoneId.of("Africa/Addis_Ababa") }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 28.dp)
          .testTag("sender_inspector_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Sender: $senderAddress",
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = "${importedTransactions.size} imported · ${messages.size} recent SMS",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(onClick = onDismiss) { Text("Close") }
      }

      statusBanner?.let { banner ->
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = banner,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      if (messages.isNotEmpty()) {
        Button(
          onClick = onImportAll,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("import_all_sender_btn"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Import All Recognized SMS (${messages.size})")
        }
      }

      if (importedTransactions.isNotEmpty()) {
        Text(
          text = "Imported Transactions (Tap to Categorize)",
          style = MaterialTheme.typography.titleSmall,
        )
        importedTransactions.take(15).forEach { tx ->
          val cat = tx.categoryId?.let { categoriesById[it] }
          val acc = accountsById[tx.accountId]
          val timeStr =
            remember(tx.timestamp, dateFmt, addisZone) {
              dateFmt.format(Instant.ofEpochMilli(tx.timestamp).atZone(addisZone))
            }
          Card(
            onClick = { onSelectTransaction(tx) },
            colors =
              CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth().testTag("sender_tx_item_${tx.id}"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = tx.counterpartyName ?: tx.billerName ?: acc?.displayName ?: tx.rawSender,
                  style = MaterialTheme.typography.titleSmall,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text = Money.formatEtb(tx.totalDebited, tx.currency),
                  style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${acc?.displayName ?: tx.rawSender} · $timeStr",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                  color =
                    if (cat == null) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                  shape = MaterialTheme.shapes.small,
                ) {
                  Text(
                    text = cat?.name ?: "Tap to categorize",
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (cat == null) MaterialTheme.colorScheme.onErrorContainer
                      else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }
        }
        HorizontalDivider()
      }

      Text(
        text = "Recent SMS Messages from $senderAddress",
        style = MaterialTheme.typography.titleSmall,
      )

      when {
        isLoadingMessages -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Reading SMS messages…", style = MaterialTheme.typography.bodySmall)
          }
        }
        messages.isEmpty() -> {
          Text(
            text = "No SMS messages loaded from device inbox for this sender.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        else -> {
          messages.forEachIndexed { idx, msg ->
            var showFullBody by remember(msg.timestampMillis, idx) { mutableStateOf(false) }
            val timeStr =
              remember(msg.timestampMillis, dateFmt, addisZone) {
                dateFmt.format(Instant.ofEpochMilli(msg.timestampMillis).atZone(addisZone))
              }
            Card(
              colors =
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth().testTag("sender_sms_msg_$idx"),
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
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  TextButton(onClick = { showFullBody = !showFullBody }) {
                    Text(if (showFullBody) "Mask Digits" else "Show Text")
                  }
                }
                Text(
                  text = if (showFullBody) msg.body else msg.redactedPreview,
                  style = MaterialTheme.typography.bodySmall,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = { onImportSingle(msg) },
                    modifier = Modifier.weight(1f).testTag("import_sms_msg_$idx"),
                  ) {
                    Icon(
                      Icons.Filled.MarkEmailRead,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import")
                  }
                  Button(
                    onClick = { onOpenManualForSms(msg) },
                    modifier = Modifier.weight(1.2f).testTag("categorize_sms_msg_$idx"),
                  ) {
                    Icon(
                      Icons.Filled.Category,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add & Categorize")
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

private fun extractFirstEtbAmountForManual(body: String): String {
  val match =
    Regex("""(?:ETB|Birr|ብር)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
      .find(body)
  return match?.groupValues?.getOrNull(1)?.replace(",", "").orEmpty()
}

@Composable
private fun SenderChannelRow(label: String, senders: Set<String>) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, style = MaterialTheme.typography.labelLarge)
    Text(
      text = senders.joinToString(", "),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
