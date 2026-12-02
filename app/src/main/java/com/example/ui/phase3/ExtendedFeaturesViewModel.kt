package com.example.ui.phase3

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiProvider
import com.example.core.logging.SecureLogger
import com.example.data.ai.BirrAiRepository
import com.example.data.backup.BackupExportSummary
import com.example.data.backup.BackupRestoreSummary
import com.example.data.backup.EncryptedBackupManager
import com.example.data.local.db.dao.EqubDao
import com.example.data.local.db.dao.RawSmsDao
import com.example.data.local.db.dao.RecurringRuleDao
import com.example.data.local.db.dao.SavingsGoalDao
import com.example.data.local.db.dao.TransactionSplitDao
import com.example.data.local.db.entity.EqubContributionEntity
import com.example.data.local.db.entity.EqubGroupEntity
import com.example.data.local.db.entity.RecurringRuleEntity
import com.example.data.local.db.entity.SavingsGoalEntity
import com.example.data.local.db.entity.TransactionSplitEntity
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.TransactionNotificationHelper
import com.example.domain.ledger.EqubAndRecurringCalculator
import com.example.domain.ledger.FeesAndForecastCalculator
import com.example.domain.ledger.FeesBreakdown
import com.example.domain.ledger.MonthOverMonthSummary
import com.example.domain.ledger.CashFlowForecast
import com.example.domain.ledger.TopCounterparty
import com.example.domain.ledger.UpcomingObligation
import com.example.domain.model.CalendarMode
import com.example.domain.model.EqubFrequency
import com.example.domain.model.EqubGroup
import com.example.domain.model.Money
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RecurringRule
import com.example.domain.model.SavingsGoal
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSplit
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.math.BigDecimal
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UndoSnackbarEvent(
  val nonce: String = UUID.randomUUID().toString(),
  val message: String,
  val deletedTransactionIds: List<Long>,
)

data class ExtendedFeaturesUiState(
  val equbGroups: List<EqubGroup> = emptyList(),
  val equbContributions: List<EqubContributionEntity> = emptyList(),
  val recurringRules: List<RecurringRule> = emptyList(),
  val savingsGoals: List<SavingsGoal> = emptyList(),
  val transactionSplitsMap: Map<Long, List<TransactionSplit>> = emptyMap(),
  val rawSmsReviewQueue: List<RawSmsRecord> = emptyList(),
  val onboardingCompleted: Boolean = false,
  val calendarMode: CalendarMode = CalendarMode.GREGORIAN,
  val usdExchangeRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  val recentCashCategoryIds: List<Long> = emptyList(),
  val aiPrivacyOptOutProviders: Set<AiProvider> = emptySet(),
  val quickAddNotificationEnabled: Boolean = false,
  val upcomingObligations: List<UpcomingObligation> = emptyList(),
  val currentMonthFees: FeesBreakdown = FeesBreakdown(),
  val currentYearFees: FeesBreakdown = FeesBreakdown(),
  val monthOverMonth: MonthOverMonthSummary = MonthOverMonthSummary(Money.ZERO, Money.ZERO, Money.ZERO, null, Money.ZERO, Money.ZERO, "No data"),
  val cashFlowForecast: CashFlowForecast = CashFlowForecast(Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO, Money.ZERO, null, "No data"),
  val topCounterparties: List<TopCounterparty> = emptyList(),
  val isBackupBusy: Boolean = false,
  val backupStatusMessage: String? = null,
  val backupError: String? = null,
  val undoSnackbarEvent: UndoSnackbarEvent? = null,
)

@HiltViewModel
class ExtendedFeaturesViewModel @Inject constructor(
  private val accountRepository: AccountRepository,
  private val transactionRepository: TransactionRepository,
  private val categoryRepository: CategoryRepository,
  private val equbDao: EqubDao,
  private val recurringRuleDao: RecurringRuleDao,
  private val savingsGoalDao: SavingsGoalDao,
  private val transactionSplitDao: TransactionSplitDao,
  private val rawSmsDao: RawSmsDao,
  private val preferencesRepository: UserPreferencesRepository,
  private val encryptedBackupManager: EncryptedBackupManager,
  private val birrAiRepository: BirrAiRepository,
  private val notificationHelper: TransactionNotificationHelper,
  @ApplicationContext private val context: Context,
) : ViewModel() {

  private val _isBackupBusy = kotlinx.coroutines.flow.MutableStateFlow(false)
  private val _backupStatusMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
  private val _backupError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
  private val _undoSnackbarEvent = kotlinx.coroutines.flow.MutableStateFlow<UndoSnackbarEvent?>(null)

  val uiState: StateFlow<ExtendedFeaturesUiState> =
    combine(
      equbDao.observeAllGroups(),
      equbDao.observeAllContributions(),
      recurringRuleDao.observeAll(),
      savingsGoalDao.observeAll(),
      transactionSplitDao.observeAll(),
      rawSmsDao.observeNeedsReview(),
      transactionRepository.observeAllTransactions(),
      preferencesRepository.onboardingCompleted,
      preferencesRepository.calendarMode,
      preferencesRepository.usdExchangeRateToEtb,
      preferencesRepository.recentCashCategoryIds,
      preferencesRepository.aiPrivacyOptOutProviders,
      preferencesRepository.quickAddNotificationEnabled,
      _isBackupBusy,
      _backupStatusMessage,
      _backupError,
      _undoSnackbarEvent,
    ) { args ->
      val groups = (args[0] as List<*>).map { (it as com.example.data.local.db.entity.EqubGroupEntity).toDomain() }
      val contribs = args[1] as List<EqubContributionEntity>
      val recurring = (args[2] as List<*>).map { (it as RecurringRuleEntity).toDomain() }
      val goals = (args[3] as List<*>).map { (it as SavingsGoalEntity).toDomain() }
      val splits = (args[4] as List<*>).map { (it as TransactionSplitEntity).toDomain() }
      val review = (args[5] as List<*>).map { (it as com.example.data.local.db.entity.RawSmsRecordEntity).toDomain() }
      val txs = args[6] as List<Transaction>
      val onboarding = args[7] as Boolean
      val calMode = args[8] as CalendarMode
      val usdRate = args[9] as BigDecimal
      val recentCats = args[10] as List<Long>
      val optOuts = args[11] as Set<AiProvider>
      val quickAddNotif = args[12] as Boolean
      val isBusy = args[13] as Boolean
      val statusMsg = args[14] as String?
      val backupErr = args[15] as String?
      val undoEvt = args[16] as UndoSnackbarEvent?

      val splitsMap = splits.groupBy { it.transactionId }
      val now = System.currentTimeMillis()
      val ym = YearMonth.now(java.time.ZoneId.of("Africa/Addis_Ababa"))

      val obligations = EqubAndRecurringCalculator.computeUpcomingObligations(recurring, groups, now, 30L, usdRate)
      val curFees = FeesAndForecastCalculator.computeFeesForMonth(txs, ym, usdRate)
      val yrFees = FeesAndForecastCalculator.computeFeesForYear(txs, ym.year, usdRate)
      val mom = FeesAndForecastCalculator.computeMonthOverMonth(txs, ym, usdRate)
      val forecast = FeesAndForecastCalculator.computeCashFlowForecast(emptyList(), txs, recurring, groups, now, usdRate)
      val topParties = FeesAndForecastCalculator.computeTopCounterparties(txs, 8, usdRate)

      ExtendedFeaturesUiState(
        equbGroups = groups,
        equbContributions = contribs,
        recurringRules = recurring,
        savingsGoals = goals,
        transactionSplitsMap = splitsMap,
        rawSmsReviewQueue = review,
        onboardingCompleted = onboarding,
        calendarMode = calMode,
        usdExchangeRateToEtb = usdRate,
        recentCashCategoryIds = recentCats,
        aiPrivacyOptOutProviders = optOuts,
        quickAddNotificationEnabled = quickAddNotif,
        upcomingObligations = obligations,
        currentMonthFees = curFees,
        currentYearFees = yrFees,
        monthOverMonth = mom,
        cashFlowForecast = forecast,
        topCounterparties = topParties,
        isBackupBusy = isBusy,
        backupStatusMessage = statusMsg,
        backupError = backupErr,
        undoSnackbarEvent = undoEvt,
      )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = ExtendedFeaturesUiState(),
    )

  fun setOnboardingCompleted(completed: Boolean) {
    viewModelScope.launch { preferencesRepository.setOnboardingCompleted(completed) }
  }

  fun setCalendarMode(mode: CalendarMode) {
    viewModelScope.launch { preferencesRepository.setCalendarMode(mode) }
  }

  fun setUsdRate(rate: BigDecimal) {
    viewModelScope.launch { preferencesRepository.setUsdExchangeRateToEtb(rate) }
  }

  fun setAiPrivacyOptOut(provider: AiProvider, optedOut: Boolean) {
    viewModelScope.launch { preferencesRepository.setAiPrivacyOptOut(provider, optedOut) }
  }

  fun setQuickAddNotificationEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setQuickAddNotificationEnabled(enabled)
      if (enabled) {
        notificationHelper.showQuickAddCashNotification()
      } else {
        notificationHelper.dismissQuickAddCashNotification()
      }
    }
  }

  fun createEqubGroup(
    name: String,
    contributionAmount: BigDecimal,
    currency: String,
    memberCount: Int,
    payoutTurn: Int,
    frequency: EqubFrequency,
    nextDueMillis: Long,
    notes: String?,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val entity = com.example.data.local.db.entity.EqubGroupEntity(
        name = name.trim().ifEmpty { "Equb Group" },
        contributionAmount = contributionAmount,
        currency = currency,
        memberCount = memberCount.coerceAtLeast(1),
        payoutTurn = payoutTurn.coerceAtLeast(1),
        frequency = frequency,
        nextDueMillis = nextDueMillis,
        notes = notes,
      )
      equbDao.insertGroup(entity)
    }
  }

  fun logEqubContribution(
    group: EqubGroup,
    alsoRecordExpense: Boolean,
    accountId: Long?,
    categoryId: Long?,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val nextRound = (uiState.value.equbContributions.count { it.equbId == group.id } + 1).coerceAtLeast(1)
      val contrib = EqubContributionEntity(
        equbId = group.id,
        roundNumber = nextRound,
        amount = group.contributionAmount,
        paidAtMillis = System.currentTimeMillis(),
        notes = "Equb round $nextRound contribution",
      )
      equbDao.insertContribution(contrib)

      val nextDue = EqubAndRecurringCalculator.nextEqubDueMillis(group.nextDueMillis, group.frequency)
      equbDao.updateGroup(com.example.data.local.db.entity.EqubGroupEntity.fromDomain(group.copy(nextDueMillis = nextDue)))

      if (alsoRecordExpense) {
        val tx = Transaction(
          accountId = accountId ?: 1L,
          categoryId = categoryId,
          amount = group.contributionAmount,
          totalDebited = group.contributionAmount,
          currency = group.currency,
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = "${group.name} Equb",
          dedupeHash = "equb_${group.id}_r${nextRound}_${System.currentTimeMillis()}",
          timestamp = System.currentTimeMillis(),
          rawSender = "EqubTracker",
          notes = "Equb contribution round $nextRound",
        )
        transactionRepository.insertTransaction(tx)
      }
    }
  }

  fun markEqubPayoutReceived(group: EqubGroup, alsoRecordIncome: Boolean, accountId: Long?) {
    viewModelScope.launch(Dispatchers.IO) {
      val pot = group.totalPotAmount
      val updated = group.copy(hasReceivedPayout = true, payoutReceivedMillis = System.currentTimeMillis())
      equbDao.updateGroup(com.example.data.local.db.entity.EqubGroupEntity.fromDomain(updated))

      if (alsoRecordIncome) {
        val tx = Transaction(
          accountId = accountId ?: 1L,
          amount = pot,
          totalDebited = pot,
          currency = group.currency,
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = "${group.name} Payout",
          dedupeHash = "equb_payout_${group.id}_${System.currentTimeMillis()}",
          timestamp = System.currentTimeMillis(),
          rawSender = "EqubTracker",
          notes = "Equb pot payout received for turn ${group.payoutTurn}",
        )
        transactionRepository.insertTransaction(tx)
      }
    }
  }

  fun archiveEqubGroup(group: EqubGroup, archived: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      equbDao.updateGroup(com.example.data.local.db.entity.EqubGroupEntity.fromDomain(group.copy(isArchived = archived)))
    }
  }

  fun deleteEqubGroup(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { equbDao.deleteGroupById(id) }
  }

  fun createRecurringRule(
    title: String,
    amount: BigDecimal,
    currency: String,
    type: TransactionType,
    categoryId: Long?,
    accountId: Long?,
    frequency: RecurringFrequency,
    customIntervalDays: Int,
    nextDueMillis: Long,
    reminderDaysBefore: Int,
    notes: String?,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val entity = RecurringRuleEntity(
        title = title.trim().ifEmpty { "Recurring Bill" },
        amount = amount,
        currency = currency,
        type = type,
        categoryId = categoryId,
        accountId = accountId,
        frequency = frequency,
        customIntervalDays = customIntervalDays,
        nextDueMillis = nextDueMillis,
        reminderDaysBefore = reminderDaysBefore,
        notes = notes,
      )
      recurringRuleDao.insert(entity)
    }
  }

  fun toggleRecurringEnabled(rule: RecurringRule, enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      recurringRuleDao.update(RecurringRuleEntity.fromDomain(rule.copy(isEnabled = enabled)))
    }
  }

  fun logRecurringNow(rule: RecurringRule) {
    viewModelScope.launch(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val nextDue = EqubAndRecurringCalculator.nextRecurringDueMillis(rule.nextDueMillis, rule.frequency, rule.customIntervalDays)
      recurringRuleDao.markTriggered(rule.id, now, nextDue)

      val tx = Transaction(
        accountId = rule.accountId ?: 1L,
        categoryId = rule.categoryId,
        amount = rule.amount,
        totalDebited = rule.amount,
        currency = rule.currency,
        type = rule.type,
        subtype = TransactionSubtype.BILL_PAYMENT,
        source = TransactionSource.MANUAL,
        counterpartyName = rule.title,
        dedupeHash = "recurring_${rule.id}_${now}",
        timestamp = now,
        rawSender = "RecurringBill",
        recurringRuleId = rule.id,
        notes = rule.notes,
      )
      transactionRepository.insertTransaction(tx)
    }
  }

  fun deleteRecurringRule(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { recurringRuleDao.deleteById(id) }
  }

  fun createSavingsGoal(name: String, targetAmount: BigDecimal, targetDateMillis: Long?, notes: String?) {
    viewModelScope.launch(Dispatchers.IO) {
      savingsGoalDao.insert(SavingsGoalEntity(name = name.trim().ifEmpty { "Savings Goal" }, targetAmount = targetAmount, targetDateMillis = targetDateMillis, notes = notes))
    }
  }

  fun contributeToSavingsGoal(goal: SavingsGoal, delta: BigDecimal) {
    viewModelScope.launch(Dispatchers.IO) {
      val newAmt = Money.normalizeScale(goal.currentAmount + delta)
      val completed = newAmt >= goal.targetAmount
      savingsGoalDao.update(SavingsGoalEntity.fromDomain(goal.copy(currentAmount = newAmt, isCompleted = completed)))
    }
  }

  fun deleteSavingsGoal(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { savingsGoalDao.deleteById(id) }
  }

  fun saveTransactionSplits(transactionId: Long, splits: List<TransactionSplit>) {
    viewModelScope.launch(Dispatchers.IO) {
      val entities = splits.map { TransactionSplitEntity.fromDomain(it.copy(transactionId = transactionId)) }
      transactionSplitDao.replaceForTransaction(transactionId, entities)
    }
  }

  fun updateTransactionTags(transactionId: Long, tags: List<String>) {
    viewModelScope.launch(Dispatchers.IO) { transactionRepository.updateTags(transactionId, tags) }
  }

  fun attachReceiptPhoto(transactionId: Long, sourceUri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }
        val destFile = File(receiptsDir, "tx_${transactionId}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(sourceUri)?.use { input ->
          destFile.outputStream().use { output -> input.copyTo(output) }
        }
        transactionRepository.updateReceiptImagePath(transactionId, destFile.absolutePath)
      }.onFailure { err ->
        SecureLogger.e("ExtVm", "Failed to attach receipt photo", err)
      }
    }
  }

  fun removeReceiptPhoto(transactionId: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      transactionRepository.updateReceiptImagePath(transactionId, null)
    }
  }

  fun bulkAssignCategory(ids: List<Long>, categoryId: Long) {
    viewModelScope.launch(Dispatchers.IO) { transactionRepository.bulkAssignCategory(ids, categoryId) }
  }

  fun bulkAddTag(ids: List<Long>, tag: String) {
    viewModelScope.launch(Dispatchers.IO) { transactionRepository.bulkAddTag(ids, tag) }
  }

  fun bulkSetExcluded(ids: List<Long>, excluded: Boolean) {
    viewModelScope.launch(Dispatchers.IO) { transactionRepository.bulkSetExcluded(ids, excluded) }
  }

  fun bulkSoftDelete(ids: List<Long>) {
    viewModelScope.launch(Dispatchers.IO) {
      transactionRepository.softDeleteTransactions(ids)
      _undoSnackbarEvent.value = UndoSnackbarEvent(
        message = "Moved ${ids.size} transaction(s) to trash",
        deletedTransactionIds = ids,
      )
    }
  }

  fun undoDeletedTransactions(ids: List<Long>) {
    viewModelScope.launch(Dispatchers.IO) {
      transactionRepository.restoreSoftDeletedTransactions(ids)
      _undoSnackbarEvent.value = null
    }
  }

  fun dismissUndoSnackbar() {
    _undoSnackbarEvent.value = null
  }

  fun approveLowConfidence(rawSmsId: Long, txId: Long?) {
    viewModelScope.launch(Dispatchers.IO) {
      rawSmsDao.updateParseOutcome(rawSmsId, com.example.domain.model.RawSmsParseStatus.PARSED, null, txId, 1, "HIGH")
      if (txId != null) {
        transactionRepository.approveLowConfidenceTransaction(txId, rawSmsId)
      }
    }
  }

  fun dismissLowConfidence(rawSmsId: Long, txId: Long?) {
    viewModelScope.launch(Dispatchers.IO) {
      rawSmsDao.updateParseOutcome(rawSmsId, com.example.domain.model.RawSmsParseStatus.IGNORED_OTP_OR_PROMO, "Dismissed by user", txId, 1, null)
      if (txId != null) {
        transactionRepository.dismissLowConfidenceTransaction(txId, rawSmsId)
      }
    }
  }

  fun exportEncryptedBackup(uri: Uri, passphrase: String, includeRawSms: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      _isBackupBusy.value = true
      _backupError.value = null
      runCatching {
        val summary = encryptedBackupManager.exportEncryptedBackup(uri, passphrase, includeRawSms)
        _backupStatusMessage.value = "Encrypted backup saved successfully (${summary.byteSize} bytes, ${summary.totalRecords} records)."
      }.onFailure { err ->
        _backupError.value = err.localizedMessage ?: "Backup export failed."
      }
      _isBackupBusy.value = false
    }
  }

  fun restoreEncryptedBackup(uri: Uri, passphrase: String) {
    viewModelScope.launch(Dispatchers.IO) {
      _isBackupBusy.value = true
      _backupError.value = null
      runCatching {
        val summary = encryptedBackupManager.restoreEncryptedBackup(uri, passphrase)
        _backupStatusMessage.value = "Backup restored: ${summary.transactionsRestored} transactions, ${summary.categoriesRestored} categories."
      }.onFailure { err ->
        _backupError.value = err.localizedMessage ?: "Backup restore failed. Check your passphrase."
      }
      _isBackupBusy.value = false
    }
  }

  fun clearBackupMessages() {
    _backupStatusMessage.value = null
    _backupError.value = null
  }
}
