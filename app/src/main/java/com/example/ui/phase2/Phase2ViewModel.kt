package com.example.ui.phase2

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.unwrapFirestoreError
import com.example.data.ai.AiCategorySuggestion
import com.example.data.ai.AiStreamState
import com.example.data.ai.BirrAiRepository
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.remote.CloudAccount
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.CloudSyncResult
import com.example.data.remote.CloudTransaction
import com.example.data.remote.isTransientCloudSyncError
import com.example.data.sms.DetectedSenderSummary
import com.example.data.sms.DetectedSmsMessage
import com.example.data.sms.InboxScanRange
import com.example.data.sms.InboxScanSummary
import com.example.data.sms.SmsInboxReader
import com.example.domain.ingestion.IngestOutcome
import com.example.domain.ingestion.TransactionIngestionCoordinator
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.UserIdentityConfig
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CloudSyncUiState {
  data object Idle : CloudSyncUiState

  data object Restoring : CloudSyncUiState

  data object Syncing : CloudSyncUiState

  data class OfflineQueued(val pendingCount: Int) : CloudSyncUiState

  data class Success(val result: CloudSyncResult) : CloudSyncUiState

  data class Error(val message: String) : CloudSyncUiState
}

sealed interface PendingAiActionKind {
  data object SpendingInsights : PendingAiActionKind

  data class CategorySuggestion(val transactionId: Long) : PendingAiActionKind

  data object VoiceTranscript : PendingAiActionKind

  data object VoiceAudio : PendingAiActionKind

  data class ManualSmartParse(
    val onDraftReady: (com.example.data.ai.VoiceParsedDraft) -> Unit,
    val onError: (String) -> Unit,
  ) : PendingAiActionKind
}

data class PendingAiConfirmation(
  val payload: com.example.data.ai.PreparedAiPayload,
  val kind: PendingAiActionKind,
)

data class Phase2ActionState(
  val selectedScanRange: InboxScanRange = InboxScanRange.LAST_30_DAYS,
  val isScanningInbox: Boolean = false,
  val lastScanSummary: InboxScanSummary? = null,
  val lastIngestMessage: String? = null,
  val isDetectingSenders: Boolean = false,
  val detectedSenders: List<DetectedSenderSummary> = emptyList(),
  val inspectingSenderAddress: String? = null,
  val inspectingSenderMessages: List<DetectedSmsMessage> = emptyList(),
  val isLoadingSenderMessages: Boolean = false,
  val senderActionBanner: String? = null,
  val autoScanBanner: String? = null,
  val restoreBannerMessage: String? = null,
  val cloudSyncState: CloudSyncUiState = CloudSyncUiState.Idle,
  val aiCategorySuggestion: Pair<Long, AiCategorySuggestion>? = null,
  val aiSuggestionError: String? = null,
  val isSuggestingCategoryForId: Long? = null,
  val aiInsightState: AiStreamState = AiStreamState.Idle,
  val pendingAiConfirmation: PendingAiConfirmation? = null,
)

data class Phase2UiState(
  val accounts: List<Account> = emptyList(),
  val categories: List<Category> = emptyList(),
  val transactions: List<Transaction> = emptyList(),
  val unparsedSms: List<RawSmsRecord> = emptyList(),
  val senderConfiguration: SenderConfiguration = SenderConfiguration(),
  val userIdentityConfig: UserIdentityConfig = UserIdentityConfig(),
  val cloudSyncEnabled: Boolean = true,
  val cloudAccountsCount: Int = 0,
  val cloudTransactionsCount: Int = 0,
  val cloudCategoriesCount: Int = 0,
  val cloudRulesCount: Int = 0,
  val cloudBudgetsCount: Int = 0,
  val cloudLoansCount: Int = 0,
  val cloudPreferencesSynced: Boolean = false,
  val pendingSyncCount: Int = 0,
  val lastCloudSyncAtMillis: Long = 0L,
  val cloudListenerError: String? = null,
  val actions: Phase2ActionState = Phase2ActionState(),
)

private data class LedgerSnapshot(
  val accounts: List<Account>,
  val categories: List<Category>,
  val transactions: List<Transaction>,
  val unparsedSms: List<RawSmsRecord>,
)

private data class CloudObservationState(
  val accounts: List<CloudAccount> = emptyList(),
  val transactions: List<CloudTransaction> = emptyList(),
  val errorMessage: String? = null,
)

@HiltViewModel
class Phase2ViewModel @Inject constructor(
  private val accountRepository: AccountRepository,
  private val categoryRepository: CategoryRepository,
  private val transactionRepository: TransactionRepository,
  private val preferencesRepository: UserPreferencesRepository,
  private val smsInboxReader: SmsInboxReader,
  private val ingestionCoordinator: TransactionIngestionCoordinator,
  private val cloudSyncRepository: CloudSyncRepository,
  private val birrAiRepository: BirrAiRepository,
) : ViewModel() {

  private val actionState = MutableStateFlow(Phase2ActionState())
  private val cloudObservation = MutableStateFlow(CloudObservationState())
  private var boundUserId: String? = null
  private var cloudAccountsJob: Job? = null
  private var cloudTransactionsJob: Job? = null
  private var aiStreamJob: Job? = null

  private val ledgerSnapshot =
    combine(
      accountRepository.observeActiveAccounts(),
      categoryRepository.observeCategories(),
      transactionRepository.observeAllTransactions(),
      transactionRepository.observeUnparsedSms(),
    ) { accounts, categories, transactions, unparsed ->
      LedgerSnapshot(accounts, categories, transactions, unparsed)
    }

  private val configFlow =
    combine(
      preferencesRepository.senderConfiguration,
      preferencesRepository.userIdentityConfig,
      preferencesRepository.lastCloudSyncAtMillis,
      cloudSyncRepository.observeLocalPendingSyncCount(),
    ) { senderConfig, identity, lastSyncAt, pendingCount ->
      ConfigMetaBundle(senderConfig, identity, lastSyncAt, pendingCount)
    }

  val uiState: StateFlow<Phase2UiState> =
    combine(ledgerSnapshot, configFlow, cloudObservation, actionState) {
        ledger,
        meta,
        cloud,
        actions ->
        Phase2UiState(
          accounts = ledger.accounts,
          categories = ledger.categories,
          transactions = ledger.transactions,
          unparsedSms = ledger.unparsedSms,
          senderConfiguration = meta.senderConfig,
          userIdentityConfig = meta.identity,
          cloudAccountsCount = cloud.accounts.size,
          cloudTransactionsCount = cloud.transactions.size,
          pendingSyncCount = meta.pendingCount,
          lastCloudSyncAtMillis = meta.lastSyncAt,
          cloudListenerError = cloud.errorMessage,
          actions = actions,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = Phase2UiState(),
      )

  fun bindAuthenticatedUser(userId: String) {
    if (boundUserId == userId) return
    stopCloudListeners()
    boundUserId = userId

    cloudAccountsJob =
      viewModelScope.launch {
        cloudSyncRepository
          .observeCloudAccounts(userId)
          .catch { error ->
            val root = unwrapFirestoreError(error)
            if (root == error && error is CancellationException) throw error
            Log.w(TAG, "Error observing cloud accounts", root)
            cloudObservation.update {
              it.copy(errorMessage = root.localizedMessage ?: "Failed observing cloud accounts.")
            }
          }
          .collect { accounts ->
            cloudObservation.update { it.copy(accounts = accounts, errorMessage = null) }
          }
      }

    cloudTransactionsJob =
      viewModelScope.launch {
        cloudSyncRepository
          .observeCloudTransactions(userId)
          .catch { error ->
            val root = unwrapFirestoreError(error)
            if (root == error && error is CancellationException) throw error
            Log.w(TAG, "Error observing cloud transactions", root)
            cloudObservation.update {
              it.copy(
                errorMessage = root.localizedMessage ?: "Failed observing cloud transactions."
              )
            }
          }
          .collect { txs ->
            cloudObservation.update { it.copy(transactions = txs, errorMessage = null) }
          }
      }

    syncLedgerToCloud(userId)
  }

  fun stopCloudListeners() {
    cloudAccountsJob?.cancel()
    cloudAccountsJob = null
    cloudTransactionsJob?.cancel()
    cloudTransactionsJob = null
    boundUserId = null
  }

  fun selectScanRange(range: InboxScanRange) {
    actionState.update { it.copy(selectedScanRange = range) }
  }

  fun scanDeviceInbox() {
    viewModelScope.launch {
      actionState.update { it.copy(isScanningInbox = true, lastIngestMessage = null) }
      try {
        val summary = smsInboxReader.scanInbox(actionState.value.selectedScanRange)
        preferencesRepository.setInitialScanCompleted(true)
        actionState.update {
          it.copy(
            isScanningInbox = false,
            lastScanSummary = summary,
            lastIngestMessage =
              "Scanned ${summary.scannedCount} SMS: ${summary.importedCount} imported, ${summary.duplicateCount} duplicates, ${summary.ignoredCount} ignored, ${summary.unparsedCount} unparsed.",
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        actionState.update {
          it.copy(
            isScanningInbox = false,
            lastIngestMessage = e.localizedMessage ?: "Failed scanning SMS inbox.",
          )
        }
      }
    }
  }

  fun ingestSampleOrRawSms(senderAddress: String, rawBody: String, receivedAtMillis: Long) {
    viewModelScope.launch {
      if (senderAddress.isBlank() || rawBody.isBlank()) {
        actionState.update {
          it.copy(lastIngestMessage = "Enter both a sender ID and an SMS body to parse.")
        }
        return@launch
      }
      val outcome =
        ingestionCoordinator.ingestSms(
          senderAddress = senderAddress.trim(),
          rawBody = rawBody,
          receivedAtMillis = receivedAtMillis,
        )
      val message =
        when (outcome) {
          is IngestOutcome.Imported ->
            "Imported transaction #${outcome.transactionId} (${outcome.parseConfidence.name} confidence)."
          is IngestOutcome.Duplicate -> "Skipped duplicate (${outcome.reason})."
          is IngestOutcome.Ignored -> "Ignored (${outcome.reason})."
          is IngestOutcome.Unparsed ->
            "Saved to unparsed queue #${outcome.rawSmsId}: ${outcome.reason}"
        }
      actionState.update { it.copy(lastIngestMessage = message) }
    }
  }

  fun detectRecentSenders() {
    viewModelScope.launch {
      actionState.update { it.copy(isDetectingSenders = true) }
      try {
        val senders = smsInboxReader.detectRecentSenders()
        actionState.update { it.copy(isDetectingSenders = false, detectedSenders = senders) }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        actionState.update { it.copy(isDetectingSenders = false) }
      }
    }
  }

  fun bindSenderToChannel(senderAddress: String, target: SenderType) {
    viewModelScope.launch {
      val current = uiState.value.senderConfiguration
      val clean = senderAddress.trim()
      if (clean.isEmpty()) return@launch
      when (target) {
        SenderType.TELEBIRR ->
          preferencesRepository.updateSenderIds(
            current.telebirrSenders + clean,
            current.boaSenders,
            current.cbeSenders,
          )
        SenderType.BOA ->
          preferencesRepository.updateSenderIds(
            current.telebirrSenders,
            current.boaSenders + clean,
            current.cbeSenders,
          )
        SenderType.CBE ->
          preferencesRepository.updateSenderIds(
            current.telebirrSenders,
            current.boaSenders,
            current.cbeSenders + clean,
          )
        SenderType.CUSTOM -> Unit
      }
    }
  }

  fun addOwnPhoneNumber(phone: String) {
    viewModelScope.launch { preferencesRepository.addOwnPhoneNumber(phone) }
  }

  fun removeOwnPhoneNumber(phone: String) {
    viewModelScope.launch { preferencesRepository.removeOwnPhoneNumber(phone) }
  }

  fun addOwnNameAlias(name: String) {
    viewModelScope.launch { preferencesRepository.addOwnNameAlias(name) }
  }

  fun removeOwnNameAlias(name: String) {
    viewModelScope.launch { preferencesRepository.removeOwnNameAlias(name) }
  }

  fun assignTransactionCategory(transactionId: Long, categoryId: Long) {
    viewModelScope.launch { transactionRepository.assignCategory(transactionId, categoryId) }
  }

  fun syncLedgerToCloud(userId: String) {
    viewModelScope.launch {
      actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Syncing) }
      val result = cloudSyncRepository.syncAndRestoreLedger(userId)
      result
        .onSuccess { summary ->
          actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Success(summary)) }
        }
        .onFailure { error ->
          actionState.update {
            val nextState =
              if (isTransientCloudSyncError(error)) {
                CloudSyncUiState.OfflineQueued(uiState.value.pendingSyncCount.coerceAtLeast(1))
              } else {
                CloudSyncUiState.Error(
                  error.localizedMessage ?: "Failed to sync cloud backup."
                )
              }
            it.copy(cloudSyncState = nextState)
          }
        }
    }
  }

  fun suggestCategoryWithAi(transaction: Transaction) {
    viewModelScope.launch {
      actionState.update {
        it.copy(
          isSuggestingCategoryForId = transaction.id,
          aiSuggestionError = null,
          aiCategorySuggestion = null,
        )
      }
      val result = birrAiRepository.suggestCategory(transaction, uiState.value.categories)
      result
        .onSuccess { suggestion ->
          actionState.update {
            it.copy(
              isSuggestingCategoryForId = null,
              aiCategorySuggestion = transaction.id to suggestion,
            )
          }
        }
        .onFailure { error ->
          actionState.update {
            it.copy(
              isSuggestingCategoryForId = null,
              aiSuggestionError = error.message ?: error.localizedMessage ?: "AI category suggestion failed.",
            )
          }
        }
    }
  }

  fun askGeminiInsights(question: String) {
    val cleanQuestion = question.trim()
    if (cleanQuestion.isEmpty()) return
    aiStreamJob?.cancel()
    val snapshot = uiState.value
    aiStreamJob =
      viewModelScope.launch {
        birrAiRepository
          .streamSpendingInsights(
            userQuestion = cleanQuestion,
            accounts = snapshot.accounts,
            transactions = snapshot.transactions,
            categories = snapshot.categories,
          )
          .collect { streamState ->
            actionState.update { it.copy(aiInsightState = streamState) }
          }
      }
  }

  override fun onCleared() {
    super.onCleared()
    stopCloudListeners()
    aiStreamJob?.cancel()
  }

  private companion object {
    const val TAG = "Phase2VM"
  }
}

private data class ConfigMetaBundle(
  val senderConfig: SenderConfiguration,
  val identity: UserIdentityConfig,
  val lastSyncAt: Long,
  val pendingCount: Int,
)
