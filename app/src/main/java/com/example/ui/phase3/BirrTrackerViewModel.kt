package com.example.ui.phase3

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiKeySecureStorage
import com.example.core.ai.AiKeyTestResult
import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderClient
import com.example.core.ai.AiProviderConfigUi
import com.example.core.ai.AiProviderPreferences
import com.example.core.firebase.AppCheckDiagnostics
import com.example.core.firebase.AppCheckProbeResult
import com.example.core.firebase.AppCheckStatusInfo
import com.example.core.firebase.unwrapFirestoreError
import com.example.core.logging.SecureLogger
import com.example.core.security.AnimationMode
import com.example.core.security.AppLanguage
import com.example.core.security.AppThemeMode
import com.example.core.security.BirrNumberFormat
import com.example.core.security.LedgerDefaultPeriod
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.PinHashManager
import com.example.core.security.SecuritySettingsConfig
import com.example.data.ai.AiStreamState
import com.example.data.ai.BirrAiRepository
import com.example.data.ai.VoiceParsedDraft
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.LoanReminderScheduler
import com.example.data.notifications.SummaryScheduler
import com.example.data.notifications.TransactionNotificationHelper
import com.example.data.remote.CloudAccount
import com.example.data.remote.CloudBudget
import com.example.data.remote.CloudCategory
import com.example.data.remote.CloudCategoryRule
import com.example.data.remote.CloudLoan
import com.example.data.remote.CloudProfilePreferences
import com.example.data.remote.CloudSyncGuard
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.CloudSyncScheduler
import com.example.data.remote.CloudTransaction
import com.example.data.remote.isTransientCloudSyncError
import com.example.data.report.ReportFileExporter
import com.example.data.sms.DetectedSmsMessage
import com.example.data.sms.InboxScanRange
import com.example.data.sms.SmsInboxReader
import com.example.data.voice.VoiceAudioRecorder
import com.example.domain.budget.BudgetAlertEvaluator
import com.example.domain.budget.BudgetAlertEvent
import com.example.domain.categorization.PeopleDirectoryCalculator
import com.example.domain.categorization.PersonCategorySummary
import com.example.domain.categorization.RuleCategorizer
import com.example.domain.ingestion.IngestOutcome
import com.example.domain.ingestion.TransactionIngestionCoordinator
import com.example.domain.ledger.CashExpenseDailySnapshot
import com.example.domain.ledger.DashboardAnalytics
import com.example.domain.ledger.DashboardInsightsSnapshot
import com.example.domain.ledger.LedgerCalculator
import com.example.domain.ledger.LoanAndCashCalculator
import com.example.domain.ledger.LoanSummarySnapshot
import com.example.domain.ledger.PeriodLedgerSummary
import com.example.domain.model.Account
import com.example.domain.model.Budget
import com.example.domain.model.Category
import com.example.domain.model.CategoryRule
import com.example.domain.model.LoanDirection
import com.example.domain.model.LoanEntry
import com.example.domain.model.Money
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsRecord
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderConfiguration
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.notifications.PeriodSummaryReport
import com.example.domain.notifications.SummaryCalculator
import com.example.domain.notifications.SummaryPeriod
import com.example.domain.parser.TextNormalizer
import com.example.domain.report.FinancialReportSnapshot
import com.example.domain.report.ReportFilterSpec
import com.example.domain.report.ReportGroupingPeriod
import com.example.domain.report.ReportSnapshotBuilder
import com.example.domain.repository.AccountRepository
import com.example.domain.repository.BudgetRepository
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.LoanRepository
import com.example.domain.repository.TransactionRepository
import com.example.ui.phase2.CloudSyncUiState
import com.example.ui.phase2.PendingAiActionKind
import com.example.ui.phase2.PendingAiConfirmation
import com.example.ui.phase2.Phase2ActionState
import com.example.ui.phase2.Phase2UiState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LedgerTypeFilter(val label: String) {
  ALL("All"),
  INCOME("Income"),
  EXPENSE("Expense"),
  TRANSFERS("Own Transfers"),
  NEEDS_REVIEW("Needs Review"),
}

data class LedgerFilterState(
  val selectedMonth: YearMonth? = null,
  val typeFilter: LedgerTypeFilter = LedgerTypeFilter.ALL,
  val selectedAccountId: Long? = null,
  val searchQuery: String = "",
  val periodFilter: LedgerDefaultPeriod? = null,
)

data class QuickCashUndoEvent(
  val nonce: String = UUID.randomUUID().toString(),
  val message: String,
  val transactionId: Long,
)

data class Phase3ExtrasState(
  val balanceAuditBanner: String? = null,
  val ruleActionBanner: String? = null,
)

sealed interface VoiceEntryUiState {
  data object Idle : VoiceEntryUiState

  data object Recording : VoiceEntryUiState

  data object Parsing : VoiceEntryUiState

  data class DraftReady(val draft: VoiceParsedDraft) : VoiceEntryUiState

  data class Error(val message: String) : VoiceEntryUiState
}

data class ReportUiState(
  val selectedMonth: YearMonth? = null,
  val groupingPeriod: ReportGroupingPeriod = ReportGroupingPeriod.MONTHLY,
  val includeOwnTransfersInRows: Boolean = true,
  val filterSpec: ReportFilterSpec = ReportFilterSpec(),
  val includeTaxSummaryInCsv: Boolean = false,
  val isExporting: Boolean = false,
  val exportStatusMessage: String? = null,
  val exportError: String? = null,
  val pendingShareUri: Uri? = null,
  val pendingShareMimeType: String? = null,
  val pendingShareTitle: String? = null,
)

data class BirrTrackerUiState(
  val accounts: List<Account> = emptyList(),
  val categories: List<Category> = emptyList(),
  val rules: List<CategoryRule> = emptyList(),
  val allTransactions: List<Transaction> = emptyList(),
  val filteredTransactions: List<Transaction> = emptyList(),
  val availableMonths: List<YearMonth> = emptyList(),
  val periodSummary: PeriodLedgerSummary = PeriodLedgerSummary(),
  val totalNetAccountsBalance: BigDecimal = Money.ZERO,
  val unparsedSms: List<RawSmsRecord> = emptyList(),
  val senderConfiguration: SenderConfiguration = SenderConfiguration(),
  val userIdentityConfig: UserIdentityConfig = UserIdentityConfig(),
  val filter: LedgerFilterState = LedgerFilterState(),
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
  val extras: Phase3ExtrasState = Phase3ExtrasState(),
  val voiceEntryState: VoiceEntryUiState = VoiceEntryUiState.Idle,
  val dashboardInsights: DashboardInsightsSnapshot = DashboardInsightsSnapshot(),
  val insightsAvailableMonths: List<YearMonth> = listOf(DashboardAnalytics.currentYearMonth()),
  val recentBudgetAlerts: List<BudgetAlertEvent> = emptyList(),
  val reportUiState: ReportUiState = ReportUiState(),
  val reportSnapshot: FinancialReportSnapshot =
    ReportSnapshotBuilder.build(
      selectedMonth = null,
      includeOwnTransfersInRows = true,
      accounts = emptyList(),
      categories = emptyList(),
      transactions = emptyList(),
      generatedAtMillis = 0L,
    ),
  val securitySettings: SecuritySettingsConfig = SecuritySettingsConfig(),
  val notificationSettings: NotificationSettingsConfig = NotificationSettingsConfig(),
  val peopleDirectory: List<PersonCategorySummary> = emptyList(),
  val dailySummary: PeriodSummaryReport =
    SummaryCalculator.compute(SummaryPeriod.DAILY, emptyList(), emptyList(), 0L),
  val weeklySummary: PeriodSummaryReport =
    SummaryCalculator.compute(SummaryPeriod.WEEKLY, emptyList(), emptyList(), 0L),
  val monthlySummary: PeriodSummaryReport =
    SummaryCalculator.compute(SummaryPeriod.MONTHLY, emptyList(), emptyList(), 0L),
  val aiProviderConfigs: List<AiProviderConfigUi> = emptyList(),
  val aiKeyTestResults: Map<AiProvider, AiKeyTestResult> = emptyMap(),
  val testingAiProvider: AiProvider? = null,
  val appCheckStatus: AppCheckStatusInfo = AppCheckDiagnostics.lastStatus,
  val appCheckProbeResult: AppCheckProbeResult? = null,
  val isProbingAppCheck: Boolean = false,
  val loans: List<LoanEntry> = emptyList(),
  val loanSummary: LoanSummarySnapshot = LoanSummarySnapshot(),
  val cashExpenseSummary: CashExpenseDailySnapshot = CashExpenseDailySnapshot(),
  val disabledSenders: Set<String> = emptySet(),
  val ownTransferMatchingEnabled: Boolean = true,
  val ledgerDefaultPeriod: LedgerDefaultPeriod = LedgerDefaultPeriod.MONTHLY,
  val widgetEnabled: Boolean = true,
  val widgetAccountIds: Set<Long> = emptySet(),
) {
  val activeAiBadgeLabel: String
    get() {
      val top = aiProviderConfigs.firstOrNull { it.isEnabled }
      return if (top != null) {
        "${top.provider.displayName} (${top.activeModelName})"
      } else {
        "All AI Providers Disabled"
      }
    }
  fun toPhase2Snapshot(): Phase2UiState =
    Phase2UiState(
      accounts = accounts,
      categories = categories,
      transactions = allTransactions,
      unparsedSms = unparsedSms,
      senderConfiguration = senderConfiguration,
      userIdentityConfig = userIdentityConfig,
      cloudSyncEnabled = cloudSyncEnabled,
      cloudAccountsCount = cloudAccountsCount,
      cloudTransactionsCount = cloudTransactionsCount,
      cloudCategoriesCount = cloudCategoriesCount,
      cloudRulesCount = cloudRulesCount,
      cloudBudgetsCount = cloudBudgetsCount,
      cloudLoansCount = cloudLoansCount,
      cloudPreferencesSynced = cloudPreferencesSynced,
      pendingSyncCount = pendingSyncCount,
      lastCloudSyncAtMillis = lastCloudSyncAtMillis,
      cloudListenerError = cloudListenerError,
      actions = actions,
    )
}

private data class LedgerCoreData(
  val accounts: List<Account>,
  val categories: List<Category>,
  val rules: List<CategoryRule>,
  val transactions: List<Transaction>,
  val unparsedSms: List<RawSmsRecord>,
  val loans: List<LoanEntry> = emptyList(),
)

private data class CloudObservationSnapshot(
  val categories: List<CloudCategory> = emptyList(),
  val rules: List<CloudCategoryRule> = emptyList(),
  val accounts: List<CloudAccount> = emptyList(),
  val transactions: List<CloudTransaction> = emptyList(),
  val budgets: List<CloudBudget> = emptyList(),
  val loans: List<CloudLoan> = emptyList(),
  val preferences: CloudProfilePreferences? = null,
  val errorMessage: String? = null,
)

private data class ConfigAndCloudBundle(
  val senderConfig: SenderConfiguration,
  val identity: UserIdentityConfig,
  val cloud: CloudObservationSnapshot,
  val securitySettings: SecuritySettingsConfig,
  val notificationSettings: NotificationSettingsConfig,
  val aiProviderPreferences: AiProviderPreferences = AiProviderPreferences(),
  val usdExchangeRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
  val pendingSyncCount: Int = 0,
  val lastCloudSyncAtMillis: Long = 0L,
  val cloudSyncEnabled: Boolean = true,
  val disabledSenders: Set<String> = emptySet(),
  val ownTransferMatchingEnabled: Boolean = true,
  val ledgerDefaultPeriod: LedgerDefaultPeriod = LedgerDefaultPeriod.MONTHLY,
  val widgetEnabled: Boolean = true,
  val widgetAccountIds: Set<Long> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class BirrTrackerViewModel @Inject constructor(
  private val accountRepository: AccountRepository,
  private val categoryRepository: CategoryRepository,
  private val transactionRepository: TransactionRepository,
  private val budgetRepository: BudgetRepository,
  private val loanRepository: LoanRepository,
  private val budgetAlertEvaluator: BudgetAlertEvaluator,
  private val preferencesRepository: UserPreferencesRepository,
  private val smsInboxReader: SmsInboxReader,
  private val ingestionCoordinator: TransactionIngestionCoordinator,
  private val ruleCategorizer: RuleCategorizer,
  private val cloudSyncRepository: CloudSyncRepository,
  private val cloudSyncScheduler: CloudSyncScheduler,
  private val birrAiRepository: BirrAiRepository,
  private val aiKeySecureStorage: AiKeySecureStorage,
  private val aiProviderClient: AiProviderClient,
  private val voiceAudioRecorder: VoiceAudioRecorder,
  private val reportFileExporter: ReportFileExporter,
  private val transactionNotificationHelper: TransactionNotificationHelper,
  private val summaryScheduler: SummaryScheduler,
  private val loanReminderScheduler: LoanReminderScheduler,
) : ViewModel() {

  private val filterState = MutableStateFlow(LedgerFilterState())
  private val actionState = MutableStateFlow(Phase2ActionState())
  private val extrasState = MutableStateFlow(Phase3ExtrasState())
  private val voiceState = MutableStateFlow<VoiceEntryUiState>(VoiceEntryUiState.Idle)
  private val insightsMonthState = MutableStateFlow(DashboardAnalytics.currentYearMonth())
  private val recentBudgetAlertsState = MutableStateFlow<List<BudgetAlertEvent>>(emptyList())
  private val reportStateFlow = MutableStateFlow(ReportUiState())
  private val cloudObservation = MutableStateFlow(CloudObservationSnapshot())
  private val remoteUpdateSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  private val aiKeyVersion = MutableStateFlow(0)
  private val aiTestResultsState = MutableStateFlow<Map<AiProvider, AiKeyTestResult>>(emptyMap())
  private val testingAiProviderState = MutableStateFlow<AiProvider?>(null)
  private val appCheckProbeState = MutableStateFlow<AppCheckProbeResult?>(null)
  private val probingAppCheckState = MutableStateFlow(false)

  private val voiceAmplitudeState = MutableStateFlow(0)
  val voiceAmplitude: StateFlow<Int> = voiceAmplitudeState.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val snackbarEvents = _snackbarEvents.asSharedFlow()

  private val _quickCashUndoEvents = MutableSharedFlow<QuickCashUndoEvent>(extraBufferCapacity = 8)
  val quickCashUndoEvents = _quickCashUndoEvents.asSharedFlow()

  private var boundUserId: String? = null
  private var initialRestoreCompleted: Boolean = false
  private var initialRestoreJob: Job? = null
  private val cloudListenerJobs = mutableListOf<Job>()
  private var remoteMergeJob: Job? = null
  private var autoSyncJob: Job? = null
  private var aiStreamJob: Job? = null
  private var voiceParseJob: Job? = null
  private var voiceAmplitudeJob: Job? = null
  private var lastAutoScanAttemptMillis: Long = 0L

  private val coreDataFlow =
    combine(
      accountRepository.observeActiveAccounts(),
      categoryRepository.observeCategories(),
      categoryRepository.observeRules(),
      combine(
        transactionRepository.observeAllTransactions(),
        loanRepository.observeAllLoans(),
      ) { txs, loans -> txs to loans },
      transactionRepository.observeUnparsedSms(),
    ) { accounts, categories, rules, (transactions, loans), unparsed ->
      LedgerCoreData(accounts, categories, rules, transactions, unparsed, loans)
    }

  private val extraPrefsFlow =
    combine(
      preferencesRepository.disabledSenders,
      preferencesRepository.ownTransferMatchingEnabled,
      preferencesRepository.ledgerDefaultPeriod,
      preferencesRepository.widgetEnabled,
      preferencesRepository.widgetAccountIds,
    ) { disabledSenders, ownTransfer, defaultPeriod, widgetOn, widgetAccounts ->
      ExtraPrefsBundle(disabledSenders, ownTransfer, defaultPeriod, widgetOn, widgetAccounts)
    }

  private data class ExtraPrefsBundle(
    val disabledSenders: Set<String>,
    val ownTransferMatchingEnabled: Boolean,
    val ledgerDefaultPeriod: LedgerDefaultPeriod,
    val widgetEnabled: Boolean,
    val widgetAccountIds: Set<Long>,
  )

  private val configAndCloudFlow =
    combine(
      combine(
        preferencesRepository.senderConfiguration,
        preferencesRepository.userIdentityConfig,
        cloudObservation,
      ) { senderConfig, identity, cloud -> Triple(senderConfig, identity, cloud) },
      combine(
        preferencesRepository.securitySettings,
        extraPrefsFlow,
      ) { security, extraPrefs -> security to extraPrefs },
      preferencesRepository.notificationSettings,
      combine(
        preferencesRepository.aiProviderPreferences,
        preferencesRepository.usdExchangeRateToEtb,
      ) { aiPrefs, usdRate -> aiPrefs to usdRate },
      combine(
        cloudSyncRepository.observeLocalPendingSyncCount(),
        preferencesRepository.lastCloudSyncAtMillis,
        preferencesRepository.cloudSyncEnabled,
      ) { pendingCount, lastSyncAt, syncEnabled -> Triple(pendingCount, lastSyncAt, syncEnabled) },
    ) { (senderConfig, identity, cloud), (security, extraPrefs), notifications, (aiPrefs, usdRate), (pendingCount, lastSyncAt, syncEnabled) ->
      ConfigAndCloudBundle(
        senderConfig = senderConfig,
        identity = identity,
        cloud = cloud,
        securitySettings = security,
        notificationSettings = notifications,
        aiProviderPreferences = aiPrefs,
        usdExchangeRateToEtb = usdRate,
        pendingSyncCount = pendingCount,
        lastCloudSyncAtMillis = lastSyncAt,
        cloudSyncEnabled = syncEnabled,
        disabledSenders = extraPrefs.disabledSenders,
        ownTransferMatchingEnabled = extraPrefs.ownTransferMatchingEnabled,
        ledgerDefaultPeriod = extraPrefs.ledgerDefaultPeriod,
        widgetEnabled = extraPrefs.widgetEnabled,
        widgetAccountIds = extraPrefs.widgetAccountIds,
      )
    }

  private val aiConfigUiFlow =
    combine(
      preferencesRepository.aiProviderPreferences,
      aiKeyVersion,
      aiTestResultsState,
      testingAiProviderState,
      combine(appCheckProbeState, probingAppCheckState) { probe, probing -> probe to probing },
    ) { aiPrefs, _, testResults, testingProvider, (probeResult, isProbing) ->
      val savedKeys = aiKeySecureStorage.getAllSavedKeys()
      val configs =
        aiPrefs.providerOrder.mapIndexed { idx, provider ->
          val hasSaved = !savedKeys[provider].isNullOrBlank()
          val modelName =
            if (provider == AiProvider.GEMINI && hasSaved) AiProvider.GEMINI_DIRECT_FREE_MODEL
            else provider.defaultModel
          AiProviderConfigUi(
            provider = provider,
            isEnabled = provider in aiPrefs.enabledProviders,
            hasSavedKey = hasSaved,
            maskedKeyPreview = savedKeys[provider]?.let { AiKeySecureStorage.maskKey(it) },
            activeModelName = modelName,
            isFreeTierOnly = provider == AiProvider.GEMINI,
            priorityIndex = idx,
          )
        }
      AiConfigUiBundle(
        configs = configs,
        testResults = testResults,
        testingProvider = testingProvider,
        appCheckStatus = AppCheckDiagnostics.lastStatus,
        appCheckProbeResult = probeResult,
        isProbingAppCheck = isProbing,
      )
    }

  private val budgetsForSelectedMonthFlow =
    insightsMonthState.flatMapLatest { month ->
      budgetRepository.observeBudgetsForMonth(month.toString()).map { budgets -> month to budgets }
    }

  private val phase4To6Flow =
    combine(
      extrasState,
      voiceState,
      budgetsForSelectedMonthFlow,
      recentBudgetAlertsState,
      combine(reportStateFlow, aiConfigUiFlow) { reportUi, aiUi -> reportUi to aiUi },
    ) { extras, voice, (insightsMonth, monthBudgets), alerts, (reportUi, aiUi) ->
      Phase4To6UiBundle(extras, voice, insightsMonth, monthBudgets, alerts, reportUi, aiUi)
    }

  private val baseUiStateFlow =
    combine(coreDataFlow, configAndCloudFlow, actionState, phase4To6Flow) {
        core,
        configBundle,
        actions,
        bundle ->
        val senderConfig = configBundle.senderConfig
        val identity = configBundle.identity
        val cloud = configBundle.cloud
        val securitySettings = configBundle.securitySettings
        val notificationSettings = configBundle.notificationSettings
        val extras = bundle.extras
        val voice = bundle.voice
        val months = LedgerCalculator.availableMonths(core.transactions)

        val totalBalance =
          core.accounts
            .filter { !it.isArchived }
            .mapNotNull { it.currentBalance }
            .fold(Money.ZERO) { acc, value -> acc + value }

        val insightsMonths =
          (months + DashboardAnalytics.currentYearMonth() + bundle.insightsMonth)
            .distinct()
            .sortedDescending()
        val insightsSnapshot =
          DashboardAnalytics.buildDashboardInsights(
            yearMonth = bundle.insightsMonth,
            allTransactions = core.transactions,
            categories = core.categories,
            budgetsForMonth = bundle.monthBudgets,
          )

        val reportSnapshot =
          ReportSnapshotBuilder.build(
            selectedMonth = bundle.reportUi.selectedMonth,
            includeOwnTransfersInRows = bundle.reportUi.includeOwnTransfersInRows,
            accounts = core.accounts,
            categories = core.categories,
            transactions = core.transactions,
            groupingPeriod = bundle.reportUi.groupingPeriod,
            filterSpec = bundle.reportUi.filterSpec,
            includeTaxSummaryInCsv = bundle.reportUi.includeTaxSummaryInCsv,
            usdRateToEtb = configBundle.usdExchangeRateToEtb,
          )

        val peopleDirectory =
          PeopleDirectoryCalculator.buildDirectory(
            transactions = core.transactions,
            categories = core.categories,
            rules = core.rules,
          )
        val nowMs = System.currentTimeMillis()
        val dailySummary =
          SummaryCalculator.compute(SummaryPeriod.DAILY, core.transactions, core.categories, nowMs)
        val weeklySummary =
          SummaryCalculator.compute(SummaryPeriod.WEEKLY, core.transactions, core.categories, nowMs)
        val monthlySummary =
          SummaryCalculator.compute(SummaryPeriod.MONTHLY, core.transactions, core.categories, nowMs)
        val loanSummary = LoanAndCashCalculator.computeLoanSummary(core.loans, nowMs)
        val cashSummary =
          LoanAndCashCalculator.computeCashExpenseSummary(core.transactions, core.accounts, nowMs)

        BirrTrackerUiState(
          accounts = core.accounts,
          categories = core.categories,
          rules = core.rules,
          allTransactions = core.transactions,
          filteredTransactions = core.transactions,
          availableMonths = months,
          totalNetAccountsBalance = Money.normalizeScale(totalBalance),
          unparsedSms = core.unparsedSms,
          senderConfiguration = senderConfig,
          userIdentityConfig = identity,
          cloudSyncEnabled = configBundle.cloudSyncEnabled,
          cloudAccountsCount = cloud.accounts.size,
          cloudTransactionsCount = cloud.transactions.size,
          cloudCategoriesCount = cloud.categories.size,
          cloudRulesCount = cloud.rules.size,
          cloudBudgetsCount = cloud.budgets.size,
          cloudLoansCount = cloud.loans.size,
          cloudPreferencesSynced = cloud.preferences != null,
          pendingSyncCount = configBundle.pendingSyncCount,
          lastCloudSyncAtMillis = configBundle.lastCloudSyncAtMillis,
          cloudListenerError = cloud.errorMessage,
          actions = actions,
          extras = extras,
          voiceEntryState = voice,
          dashboardInsights = insightsSnapshot,
          insightsAvailableMonths = insightsMonths,
          recentBudgetAlerts = bundle.alerts,
          reportUiState = bundle.reportUi,
          reportSnapshot = reportSnapshot,
          securitySettings = securitySettings,
          notificationSettings = notificationSettings,
          peopleDirectory = peopleDirectory,
          dailySummary = dailySummary,
          weeklySummary = weeklySummary,
          monthlySummary = monthlySummary,
          aiProviderConfigs = bundle.aiConfigUi.configs,
          aiKeyTestResults = bundle.aiConfigUi.testResults,
          testingAiProvider = bundle.aiConfigUi.testingProvider,
          appCheckStatus = bundle.aiConfigUi.appCheckStatus,
          appCheckProbeResult = bundle.aiConfigUi.appCheckProbeResult,
          isProbingAppCheck = bundle.aiConfigUi.isProbingAppCheck,
          loans = core.loans,
          loanSummary = loanSummary,
          cashExpenseSummary = cashSummary,
          disabledSenders = configBundle.disabledSenders,
          ownTransferMatchingEnabled = configBundle.ownTransferMatchingEnabled,
          ledgerDefaultPeriod = configBundle.ledgerDefaultPeriod,
          widgetEnabled = configBundle.widgetEnabled,
          widgetAccountIds = configBundle.widgetAccountIds,
        )
      }
      .flowOn(Dispatchers.Default)

  val uiState: StateFlow<BirrTrackerUiState> =
    combine(baseUiStateFlow, filterState) { baseState, filter ->
        val months = baseState.availableMonths
        val effectiveMonth = filter.selectedMonth?.takeIf { months.contains(it) }
        val accountScoped =
          if (filter.selectedAccountId != null) {
            baseState.allTransactions.filter { it.accountId == filter.selectedAccountId }
          } else {
            baseState.allTransactions
          }
        val periodSummary = LedgerCalculator.computePeriodSummary(accountScoped, effectiveMonth)

        val query = filter.searchQuery.trim()
        val addisZone = ZoneId.of("Africa/Addis_Ababa")
        val todayAddis = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(addisZone).toLocalDate()
        val activePeriod = filter.periodFilter ?: baseState.ledgerDefaultPeriod
        val categoryNamesById = baseState.categories.associate { it.id to it.name }
        val accountNamesById = baseState.accounts.associate { it.id to it.displayName }

        val filtered =
          accountScoped.filter { tx ->
            val monthMatch =
              effectiveMonth == null || LedgerCalculator.yearMonthOf(tx.timestamp) == effectiveMonth
            val periodMatch =
              if (effectiveMonth != null) {
                true
              } else {
                val txDate = Instant.ofEpochMilli(tx.timestamp).atZone(addisZone).toLocalDate()
                when (activePeriod) {
                  LedgerDefaultPeriod.DAILY -> txDate == todayAddis
                  LedgerDefaultPeriod.WEEKLY -> !txDate.isBefore(todayAddis.minusDays(6))
                  LedgerDefaultPeriod.YEARLY -> txDate.year == todayAddis.year
                  LedgerDefaultPeriod.MONTHLY -> true
                }
              }
            val typeMatch =
              when (filter.typeFilter) {
                LedgerTypeFilter.ALL -> true
                LedgerTypeFilter.INCOME ->
                  !tx.isExcludedFromTotals &&
                    (tx.type == TransactionType.INCOME || tx.type == TransactionType.TRANSFER_IN)
                LedgerTypeFilter.EXPENSE ->
                  !tx.isExcludedFromTotals &&
                    (tx.type == TransactionType.EXPENSE || tx.type == TransactionType.TRANSFER_OUT)
                LedgerTypeFilter.TRANSFERS ->
                  tx.type == TransactionType.OWN_ACCOUNT_TRANSFER || tx.isExcludedFromTotals
                LedgerTypeFilter.NEEDS_REVIEW -> tx.needsReview
              }
            val queryMatch =
              LedgerCalculator.matchesSearchQuery(
                tx = tx,
                rawQuery = query,
                categoryName = tx.categoryId?.let { categoryNamesById[it] },
                accountName = accountNamesById[tx.accountId],
              )
            monthMatch && periodMatch && typeMatch && queryMatch
          }

        baseState.copy(
          filteredTransactions = filtered,
          periodSummary = periodSummary,
          filter = filter.copy(selectedMonth = effectiveMonth),
        )
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BirrTrackerUiState(),
      )

  fun bindAuthenticatedUser(userId: String) {
    if (boundUserId == userId) return
    stopCloudListeners()
    boundUserId = userId
    initialRestoreCompleted = false

    viewModelScope.launch {
      if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
        actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Idle) }
        return@launch
      }
      if (boundUserId == userId) {
        startCloudListenersAndSync(userId)
      }
    }
  }

  private fun startCloudListenersAndSync(userId: String) {
    stopSyncJobsOnly()

    fun <T> launchCloudListener(
      flow: kotlinx.coroutines.flow.Flow<T>,
      label: String,
      onValue: (CloudObservationSnapshot, T) -> CloudObservationSnapshot,
    ) {
      val job =
        viewModelScope.launch {
          flow
            .catch { error ->
              val root = unwrapFirestoreError(error)
              if (root == error && error is CancellationException) throw error
              Log.w(TAG, "Error observing $label", root)
              cloudObservation.update {
                it.copy(errorMessage = root.localizedMessage ?: "Failed observing $label.")
              }
            }
            .collect { value ->
              cloudObservation.update { current -> onValue(current, value).copy(errorMessage = null) }
              if (initialRestoreCompleted) {
                remoteUpdateSignal.tryEmit(Unit)
              }
            }
        }
      cloudListenerJobs += job
    }

    launchCloudListener(cloudSyncRepository.observeCloudCategories(userId), "cloud categories") { s, v ->
      s.copy(categories = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudRules(userId), "cloud rules") { s, v ->
      s.copy(rules = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudAccounts(userId), "cloud accounts") { s, v ->
      s.copy(accounts = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudTransactions(userId), "cloud transactions") { s, v ->
      s.copy(transactions = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudBudgets(userId), "cloud budgets") { s, v ->
      s.copy(budgets = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudLoans(userId), "cloud loans") { s, v ->
      s.copy(loans = v)
    }
    launchCloudListener(cloudSyncRepository.observeCloudPreferences(userId), "cloud preferences") { s, v ->
      s.copy(preferences = v)
    }

    // Automatic full restore & two-way merge right after Google Sign-In
    initialRestoreJob =
      viewModelScope.launch {
        if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
          actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Idle) }
          return@launch
        }
        actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Restoring) }
        val restoreResult = cloudSyncRepository.syncAndRestoreLedger(userId)
        initialRestoreCompleted = true
        restoreResult
          .onSuccess { summary ->
            val banner =
              if (summary.restoredCount > 0) {
                "Restored ${summary.restoredCount} cloud item(s): ${summary.categoriesSynced} categories, ${summary.transactionsSynced} entries, ${summary.loansSynced} loans."
              } else {
                null
              }
            actionState.update {
              it.copy(
                cloudSyncState = CloudSyncUiState.Success(summary),
                restoreBannerMessage = banner ?: it.restoreBannerMessage,
              )
            }
          }
          .onFailure { error ->
            if (isTransientCloudSyncError(error)) {
              if (CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
                cloudSyncScheduler.enqueueConnectedSync()
              }
              actionState.update {
                it.copy(
                  cloudSyncState =
                    CloudSyncUiState.OfflineQueued(uiState.value.pendingSyncCount.coerceAtLeast(1))
                )
              }
            } else {
              actionState.update {
                it.copy(
                  cloudSyncState =
                    CloudSyncUiState.Error(
                      error.localizedMessage ?: "Cloud restore failed."
                    )
                )
              }
            }
          }
      }

    // Apply live multi-device snapshot changes into Room
    remoteMergeJob =
      viewModelScope.launch {
        remoteUpdateSignal
          .debounce(800L)
          .collect {
            if (!initialRestoreCompleted || boundUserId != userId) return@collect
            if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) return@collect
            val snap = cloudObservation.value
            cloudSyncRepository.applyRemoteSnapshotsToLocal(
              userId = userId,
              remoteCategories = snap.categories,
              remoteAccounts = snap.accounts,
              remoteRules = snap.rules,
              remoteBudgets = snap.budgets,
              remoteLoans = snap.loans,
              remoteTransactions = snap.transactions,
              remotePreferences = snap.preferences,
            )
          }
      }

    // Reactive debounced auto-sync whenever local Room entities or synced DataStore prefs change
    autoSyncJob =
      viewModelScope.launch {
        combine(
            cloudSyncRepository.observeLocalPendingSyncCount(),
            preferencesRepository.prefsUpdatedAtMillis,
            preferencesRepository.lastCloudSyncAtMillis,
          ) { pendingCount, prefsUpdatedAt, lastSyncAt ->
            Triple(pendingCount, prefsUpdatedAt, lastSyncAt)
          }
          .collectLatest { (pendingCount, prefsUpdatedAt, lastSyncAt) ->
            if (!initialRestoreCompleted || boundUserId != userId) return@collectLatest
            if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) return@collectLatest
            val hasDirtyPrefs = prefsUpdatedAt > lastSyncAt
            if (pendingCount == 0 && !hasDirtyPrefs) return@collectLatest
            delay(1_500L)
            if (boundUserId != userId || !CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
              return@collectLatest
            }

            actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Syncing) }
            cloudSyncRepository
              .pushDirtyChangesOnly(userId)
              .onSuccess { result ->
                actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Success(result)) }
              }
              .onFailure { error ->
                if (isTransientCloudSyncError(error)) {
                  if (CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
                    cloudSyncScheduler.enqueueConnectedSync()
                  }
                  actionState.update {
                    it.copy(
                      cloudSyncState =
                        CloudSyncUiState.OfflineQueued(pendingCount.coerceAtLeast(1))
                    )
                  }
                } else {
                  actionState.update {
                    it.copy(
                      cloudSyncState =
                        CloudSyncUiState.Error(
                          error.localizedMessage ?: "Auto-sync failed."
                        )
                    )
                  }
                }
              }
          }
      }
  }

  private fun stopSyncJobsOnly() {
    initialRestoreJob?.cancel()
    initialRestoreJob = null
    remoteMergeJob?.cancel()
    remoteMergeJob = null
    autoSyncJob?.cancel()
    autoSyncJob = null
    cloudListenerJobs.forEach { it.cancel() }
    cloudListenerJobs.clear()
    cloudSyncScheduler.cancelPendingSync()
    initialRestoreCompleted = false
  }

  fun setCloudSyncEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setCloudSyncEnabled(enabled)
      if (!enabled) {
        stopSyncJobsOnly()
        cloudObservation.value = CloudObservationSnapshot()
        actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Idle) }
      } else {
        val uid = boundUserId
        if (uid != null && cloudListenerJobs.isEmpty()) {
          startCloudListenersAndSync(uid)
        }
      }
    }
  }

  fun stopCloudListeners() {
    stopSyncJobsOnly()
    boundUserId = null
  }

  fun dismissRestoreBanner() {
    actionState.update { it.copy(restoreBannerMessage = null) }
  }

  // --- Phase 3 Ledger Filtering & Actions ---

  fun selectMonth(month: YearMonth?) {
    filterState.update { it.copy(selectedMonth = month) }
  }

  fun selectLedgerPeriod(period: LedgerDefaultPeriod?) {
    filterState.update { it.copy(periodFilter = period, selectedMonth = null) }
  }

  fun selectTypeFilter(typeFilter: LedgerTypeFilter) {
    filterState.update { it.copy(typeFilter = typeFilter) }
  }

  fun selectAccountFilter(accountId: Long?) {
    filterState.update { it.copy(selectedAccountId = accountId) }
  }

  fun updateSearchQuery(query: String) {
    filterState.update { it.copy(searchQuery = query) }
  }

  fun categorizeTransaction(
    tx: Transaction,
    categoryId: Long,
    alwaysApplyRule: Boolean,
    customPattern: String? = null,
    notes: String? = tx.notes,
  ) {
    viewModelScope.launch {
      transactionRepository.assignCategory(tx.id, categoryId)
      if (notes != tx.notes) {
        transactionRepository.updateNotes(tx.id, notes)
      }

      if (alwaysApplyRule) {
        val (pattern, matchType) =
          when {
            !customPattern.isNullOrBlank() -> customPattern.trim() to RuleMatchType.KEYWORD
            !tx.billerName.isNullOrBlank() -> tx.billerName.trim() to RuleMatchType.BILLER
            !tx.counterpartyName.isNullOrBlank() ->
              tx.counterpartyName.trim() to RuleMatchType.COUNTERPARTY_EXACT
            else -> null to RuleMatchType.KEYWORD
          }
        if (pattern != null) {
          categoryRepository.addOrUpdateRule(
            pattern = pattern,
            matchType = matchType,
            categoryId = categoryId,
            priority = 20,
            isUserLearned = true,
          )
          val updated = rerunRulesInternal()
          extrasState.update {
            it.copy(
              ruleActionBanner =
                "Saved rule \"$pattern\" (${matchType.name}) and matched $updated existing entries."
            )
          }
        }
      }
      evaluateBudgetAlerts(LedgerCalculator.yearMonthOf(tx.timestamp))
    }
  }

  fun saveTransactionNotes(transactionId: Long, notes: String) {
    viewModelScope.launch { transactionRepository.updateNotes(transactionId, notes) }
  }

  fun confirmOwnTransfer(tx: Transaction) {
    viewModelScope.launch {
      val internalCategoryId =
        uiState.value.categories.firstOrNull { it.isInternalTransfer }?.id
      val groupId = tx.linkedTransferGroupId
      if (groupId != null) {
        transactionRepository.setTransferConfirmation(groupId, confirmed = true, excluded = true)
      } else {
        transactionRepository.updateTransferStatus(
          transactionId = tx.id,
          newType = TransactionType.OWN_ACCOUNT_TRANSFER,
          categoryId = internalCategoryId ?: tx.categoryId,
          excluded = true,
          confirmed = true,
          needsReview = false,
        )
      }
    }
  }

  fun undoOwnTransfer(tx: Transaction) {
    viewModelScope.launch {
      val internalCategoryId =
        uiState.value.categories.firstOrNull { it.isInternalTransfer }?.id
      val groupId = tx.linkedTransferGroupId
      if (groupId != null) {
        val paired = uiState.value.allTransactions.filter { it.linkedTransferGroupId == groupId }
        paired.forEach { item ->
          val restoredType = inferOriginalType(item)
          val restoredCategory = if (item.categoryId == internalCategoryId) null else item.categoryId
          transactionRepository.updateTransferStatus(
            transactionId = item.id,
            newType = restoredType,
            categoryId = restoredCategory,
            excluded = false,
            confirmed = false,
            needsReview = restoredCategory == null,
          )
        }
      } else {
        val restoredType = inferOriginalType(tx)
        val restoredCategory = if (tx.categoryId == internalCategoryId) null else tx.categoryId
        transactionRepository.updateTransferStatus(
          transactionId = tx.id,
          newType = restoredType,
          categoryId = restoredCategory,
          excluded = false,
          confirmed = false,
          needsReview = restoredCategory == null,
        )
      }
    }
  }

  private fun inferOriginalType(tx: Transaction): TransactionType {
    if (tx.counterpartyName?.contains("Tele Birr", ignoreCase = true) == true) {
      return TransactionType.INCOME
    }
    return when (tx.subtype) {
      TransactionSubtype.P2P_TRANSFER -> TransactionType.TRANSFER_OUT
      TransactionSubtype.PACKAGE_PURCHASE,
      TransactionSubtype.BILL_PAYMENT,
      TransactionSubtype.MERCHANT -> TransactionType.EXPENSE
      TransactionSubtype.OTHER -> TransactionType.EXPENSE
    }
  }

  fun addManualTransaction(
    accountId: Long,
    type: TransactionType,
    amountText: String,
    categoryId: Long?,
    counterparty: String,
    notes: String,
    currency: String = Money.DEFAULT_CURRENCY,
    exchangeRateToEtb: BigDecimal? = null,
  ): String? {
    val cleanCurrency = currency.trim().uppercase().ifEmpty { Money.DEFAULT_CURRENCY }
    val parsedAmount = Money.parseEtb(amountText)
    if (parsedAmount == null || parsedAmount <= BigDecimal.ZERO) {
      return "Enter a valid positive $cleanCurrency amount."
    }
    val account = uiState.value.accounts.firstOrNull { it.id == accountId }
      ?: return "Select an account."

    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val dedupeHash = TextNormalizer.sha256("MANUAL|${account.accountKey}|$now|${UUID.randomUUID()}")
      val tx =
        Transaction(
          accountId = account.id,
          categoryId = categoryId,
          amount = Money.normalizeScale(parsedAmount),
          totalDebited = Money.normalizeScale(parsedAmount),
          currency = cleanCurrency,
          exchangeRateToEtb =
            if (cleanCurrency == Money.DEFAULT_CURRENCY) null else exchangeRateToEtb,
          type = type,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = counterparty.trim().takeIf { it.isNotEmpty() },
          accountMasked = account.maskedNumber,
          dedupeHash = dedupeHash,
          timestamp = now,
          rawSender = "Manual",
          parseConfidence = ParseConfidence.HIGH,
          needsReview = categoryId == null && type != TransactionType.OWN_ACCOUNT_TRANSFER,
          isExcludedFromTotals = type == TransactionType.OWN_ACCOUNT_TRANSFER,
          notes = notes.trim().takeIf { it.isNotEmpty() },
        )
      transactionRepository.insertTransaction(tx)
      _snackbarEvents.tryEmit("Saved ${Money.formatEtb(tx.amount, cleanCurrency)}")
      evaluateBudgetAlerts(LedgerCalculator.yearMonthOf(now))
    }
    return null
  }

  // --- Phase 3 Accounts Actions ---

  fun renameAccount(accountId: Long, newName: String) {
    viewModelScope.launch { accountRepository.renameAccount(accountId, newName) }
  }

  fun verifyAllBalanceChains() {
    viewModelScope.launch {
      val snapshot = uiState.value
      var checkedAccounts = 0
      var totalDiscrepancies = 0
      snapshot.accounts.forEach { account ->
        val txs = snapshot.allTransactions.filter { it.accountId == account.id }
        val audit = LedgerCalculator.verifyAccountBalanceChain(account, txs)
        checkedAccounts++
        totalDiscrepancies += audit.discrepancies.size
        if (audit.latestBalance != null && audit.latestTimestamp != null) {
          accountRepository.updateBalance(
            accountId = account.id,
            balance = audit.latestBalance,
            updatedAt = audit.latestTimestamp,
            hasDiscrepancy = audit.hasDiscrepancy,
          )
        }
      }
      extrasState.update {
        it.copy(
          balanceAuditBanner =
            if (totalDiscrepancies == 0) {
              "Verified $checkedAccounts accounts · 0 balance discrepancies."
            } else {
              "Verified $checkedAccounts accounts · $totalDiscrepancies balance mismatch(es) flagged for review."
            }
        )
      }
    }
  }

  // --- Phase 3 Categorization Rules Actions ---

  fun createRule(pattern: String, matchType: RuleMatchType, categoryId: Long, priority: Int) {
    val clean = pattern.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      categoryRepository.addOrUpdateRule(
        pattern = clean,
        matchType = matchType,
        categoryId = categoryId,
        priority = priority,
        isUserLearned = true,
      )
      val matched = rerunRulesInternal()
      extrasState.update {
        it.copy(ruleActionBanner = "Added rule \"$clean\" · categorized $matched entries.")
      }
      evaluateBudgetAlerts(insightsMonthState.value)
    }
  }

  fun createCustomCategory(name: String, colorHex: Long = 0xFF0F5C46) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      categoryRepository.createCustomCategory(clean, "label", colorHex)
      extrasState.update { it.copy(ruleActionBanner = "Created category \"$clean\".") }
    }
  }

  fun createCustomCategoryAndSelect(
    name: String,
    colorHex: Long = 0xFF0F5C46,
    onCreated: (Long) -> Unit,
  ) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      val id = categoryRepository.createCustomCategory(clean, "label", colorHex)
      extrasState.update { it.copy(ruleActionBanner = "Created category \"$clean\".") }
      onCreated(id)
    }
  }

  fun assignCategoryToPerson(
    personName: String,
    categoryId: Long,
    applyToPastTransactions: Boolean,
    alwaysApplyFuture: Boolean,
    matchType: RuleMatchType = RuleMatchType.COUNTERPARTY_EXACT,
  ) {
    val cleanName = personName.trim()
    if (cleanName.isEmpty()) return
    viewModelScope.launch {
      val catName =
        uiState.value.categories.firstOrNull { it.id == categoryId }?.name ?: "Selected category"
      if (alwaysApplyFuture) {
        categoryRepository.addOrUpdateRule(
          pattern = cleanName,
          matchType = matchType,
          categoryId = categoryId,
          priority = 5,
          isUserLearned = true,
        )
      }
      var updatedCount = 0
      if (applyToPastTransactions) {
        updatedCount = transactionRepository.assignCategoryToCounterparty(cleanName, categoryId)
      }
      val extraRerun = if (alwaysApplyFuture) rerunRulesInternal() else 0
      val totalUpdated = updatedCount + extraRerun
      extrasState.update {
        it.copy(
          ruleActionBanner =
            "Mapped \"$cleanName\" -> $catName · updated $totalUpdated transaction(s)."
        )
      }
      evaluateBudgetAlerts(insightsMonthState.value)
    }
  }

  fun smartParseDraftForManual(
    rawText: String,
    onDraftReady: (VoiceParsedDraft) -> Unit,
    onError: (String) -> Unit,
  ) {
    val cleanText = rawText.trim()
    if (cleanText.isEmpty()) {
      onError("Type what you paid or received first (e.g. \"Paid 500 birr to Abeba\").")
      return
    }
    val snapshot = uiState.value
    viewModelScope.launch {
      birrAiRepository
        .prepareVoiceTranscriptPayload(
          spokenText = cleanText,
          categories = snapshot.categories,
          accounts = snapshot.accounts,
          rules = snapshot.rules,
          featureLabel = "Smart Fill Entry",
        )
        .onSuccess { payload ->
          actionState.update {
            it.copy(
              pendingAiConfirmation =
                PendingAiConfirmation(
                  payload = payload,
                  kind = PendingAiActionKind.ManualSmartParse(onDraftReady, onError),
                )
            )
          }
        }
        .onFailure { err ->
          onError(err.message ?: err.localizedMessage ?: "AI preparation failed.")
        }
    }
  }

  fun toggleRule(ruleId: Long, enabled: Boolean) {
    viewModelScope.launch { categoryRepository.setRuleEnabled(ruleId, enabled) }
  }

  fun deleteRule(ruleId: Long) {
    viewModelScope.launch { categoryRepository.deleteRule(ruleId) }
  }

  fun rerunRulesOnUncategorized() {
    viewModelScope.launch {
      val updated = rerunRulesInternal()
      extrasState.update {
        it.copy(ruleActionBanner = "Applied rules to $updated uncategorized transaction(s).")
      }
      evaluateBudgetAlerts(insightsMonthState.value)
    }
  }

  private suspend fun rerunRulesInternal(): Int {
    val snapshot = uiState.value
    var updated = 0
    snapshot.allTransactions
      .filter { it.categoryId == null }
      .forEach { tx ->
        val matchedCategoryId =
          ruleCategorizer.categorizeExistingTransaction(tx, snapshot.categories, snapshot.rules)
        if (matchedCategoryId != null) {
          transactionRepository.assignCategory(tx.id, matchedCategoryId)
          updated++
        }
      }
    return updated
  }

  // --- Phase 2 SMS, Senders, Cloud Sync & Gemini AI Actions ---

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

  fun autoScanIncomingSms(hasReadSmsPermission: Boolean) {
    if (!hasReadSmsPermission) return
    val notifConfig = uiState.value.notificationSettings
    if (!notifConfig.autoScanOnOpenEnabled) return

    val now = System.currentTimeMillis()
    if (now - lastAutoScanAttemptMillis < 15_000L || actionState.value.isScanningInbox) return
    lastAutoScanAttemptMillis = now

    viewModelScope.launch {
      try {
        val sevenDaysAgo = now - 7L * 24L * 60L * 60L * 1000L
        val sinceMillis =
          if (notifConfig.lastAutoScanAtMillis > 0L) {
            maxOf(sevenDaysAgo, notifConfig.lastAutoScanAtMillis - 60L * 60L * 1000L)
          } else {
            sevenDaysAgo
          }
        val result = smsInboxReader.scanInboxSince(sinceMillis)
        preferencesRepository.setLastAutoScanAtMillis(now)
        preferencesRepository.setInitialScanCompleted(true)
        if (result.summary.importedCount > 0) {
          if (notifConfig.transactionAlertsEnabled) {
            transactionNotificationHelper.notifyBatchAutoScan(result.importedAlerts)
          }
          actionState.update {
            it.copy(
              lastScanSummary = result.summary,
              autoScanBanner =
                "Auto-scanned SMS on open: ${result.summary.importedCount} new transaction(s) imported.",
            )
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Background open auto-scan failed gracefully", e)
      }
    }
  }

  fun dismissAutoScanBanner() {
    actionState.update { it.copy(autoScanBanner = null) }
  }

  fun detectRecentSenders() {
    viewModelScope.launch {
      actionState.update { it.copy(isDetectingSenders = true, senderActionBanner = null) }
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

  fun inspectDetectedSender(senderAddress: String) {
    val clean = senderAddress.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      actionState.update {
        it.copy(
          inspectingSenderAddress = clean,
          isLoadingSenderMessages = true,
          inspectingSenderMessages = emptyList(),
        )
      }
      try {
        val messages = smsInboxReader.readMessagesForSender(clean)
        actionState.update {
          it.copy(isLoadingSenderMessages = false, inspectingSenderMessages = messages)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        actionState.update { it.copy(isLoadingSenderMessages = false) }
      }
    }
  }

  fun closeSenderInspector() {
    actionState.update {
      it.copy(
        inspectingSenderAddress = null,
        inspectingSenderMessages = emptyList(),
        isLoadingSenderMessages = false,
      )
    }
  }

  fun importSingleSmsMessage(senderAddress: String, rawBody: String, receivedAtMillis: Long) {
    viewModelScope.launch {
      val outcome =
        ingestionCoordinator.ingestSms(
          senderAddress = senderAddress.trim(),
          rawBody = rawBody,
          receivedAtMillis = receivedAtMillis,
        )
      val msg =
        when (outcome) {
          is IngestOutcome.Imported ->
            "Imported transaction #${outcome.transactionId}. Tap it below to assign a category."
          is IngestOutcome.Duplicate -> "Already imported (${outcome.reason})."
          is IngestOutcome.Ignored -> "Skipped (${outcome.reason})."
          is IngestOutcome.Unparsed ->
            "Unrecognized format for auto-parser — use \"Add & Categorize Manually\" on that message."
        }
      actionState.update { it.copy(senderActionBanner = msg) }
    }
  }

  fun importAllFromSender(senderAddress: String, messages: List<DetectedSmsMessage>) {
    if (messages.isEmpty()) return
    viewModelScope.launch {
      var imported = 0
      var duplicates = 0
      var unparsed = 0
      messages
        .sortedBy { it.timestampMillis }
        .forEach { msg ->
          when (ingestionCoordinator.ingestSms(msg.address, msg.body, msg.timestampMillis)) {
            is IngestOutcome.Imported -> imported++
            is IngestOutcome.Duplicate -> duplicates++
            is IngestOutcome.Unparsed -> unparsed++
            is IngestOutcome.Ignored -> Unit
          }
        }
      actionState.update {
        it.copy(
          senderActionBanner =
            "Processed $senderAddress: $imported imported, $duplicates already saved, $unparsed need manual categorization."
        )
      }
    }
  }

  fun bindSenderToChannel(senderAddress: String, target: SenderType) {
    viewModelScope.launch {
      val current = uiState.value.senderConfiguration
      val clean = senderAddress.trim()
      if (clean.isEmpty()) return@launch

      val nextTelebirr = current.telebirrSenders.toMutableSet()
      val nextBoa = current.boaSenders.toMutableSet()
      val nextCbe = current.cbeSenders.toMutableSet()

      val wasAlreadyInTarget =
        when (target) {
          SenderType.TELEBIRR -> nextTelebirr.any { it.equals(clean, ignoreCase = true) }
          SenderType.BOA -> nextBoa.any { it.equals(clean, ignoreCase = true) }
          SenderType.CBE -> nextCbe.any { it.equals(clean, ignoreCase = true) }
          SenderType.CUSTOM -> false
        }

      nextTelebirr.removeAll { it.equals(clean, ignoreCase = true) }
      nextBoa.removeAll { it.equals(clean, ignoreCase = true) }
      nextCbe.removeAll { it.equals(clean, ignoreCase = true) }

      if (!wasAlreadyInTarget) {
        when (target) {
          SenderType.TELEBIRR -> nextTelebirr += clean
          SenderType.BOA -> nextBoa += clean
          SenderType.CBE -> nextCbe += clean
          SenderType.CUSTOM -> Unit
        }
      }

      preferencesRepository.updateSenderIds(nextTelebirr, nextBoa, nextCbe)
      val feedback =
        if (wasAlreadyInTarget) {
          "Removed \"$clean\" from ${target.name}."
        } else {
          "Bound \"$clean\" as ${target.name}. Tap the sender card to import & categorize its messages."
        }
      actionState.update { it.copy(senderActionBanner = feedback) }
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
      if (!CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
        actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Idle) }
        return@launch
      }
      actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Syncing) }
      val result = cloudSyncRepository.syncAndRestoreLedger(userId)
      result
        .onSuccess { summary ->
          initialRestoreCompleted = true
          actionState.update { it.copy(cloudSyncState = CloudSyncUiState.Success(summary)) }
        }
        .onFailure { error ->
          if (isTransientCloudSyncError(error)) {
            if (CloudSyncGuard.isSyncEnabled(preferencesRepository)) {
              cloudSyncScheduler.enqueueConnectedSync()
            }
            actionState.update {
              it.copy(
                cloudSyncState =
                  CloudSyncUiState.OfflineQueued(uiState.value.pendingSyncCount.coerceAtLeast(1))
              )
            }
          } else {
            actionState.update {
              it.copy(
                cloudSyncState =
                  CloudSyncUiState.Error(
                    error.localizedMessage ?: "Failed to sync backup to Firestore."
                  )
              )
            }
          }
        }
    }
  }

  fun suggestCategoryWithAi(transaction: Transaction) {
    viewModelScope.launch {
      val snapshot = uiState.value
      val payload =
        birrAiRepository.prepareCategorySuggestionPayload(
          transaction = transaction,
          categories = snapshot.categories,
          rules = snapshot.rules,
        )
      actionState.update {
        it.copy(
          aiSuggestionError = null,
          pendingAiConfirmation =
            PendingAiConfirmation(
              payload = payload,
              kind = PendingAiActionKind.CategorySuggestion(transaction.id),
            ),
        )
      }
    }
  }

  fun previewAiInsightsPayload(question: String): String {
    val snapshot = uiState.value
    return birrAiRepository.buildSpendingInsightsPromptPreview(
      userQuestion = question.ifBlank { "Summarize my spending and fees in ETB." },
      accounts = snapshot.accounts,
      transactions = snapshot.allTransactions,
      categories = snapshot.categories,
    )
  }

  fun askGeminiInsights(question: String) {
    val cleanQuestion = question.trim()
    if (cleanQuestion.isEmpty()) return
    val snapshot = uiState.value
    viewModelScope.launch {
      val payload =
        birrAiRepository.prepareSpendingInsightsPayload(
          userQuestion = cleanQuestion,
          accounts = snapshot.accounts,
          transactions = snapshot.allTransactions,
          categories = snapshot.categories,
        )
      actionState.update {
        it.copy(
          pendingAiConfirmation =
            PendingAiConfirmation(
              payload = payload,
              kind = PendingAiActionKind.SpendingInsights,
            )
        )
      }
    }
  }

  fun cancelPendingAiRequest() {
    val pending = actionState.value.pendingAiConfirmation ?: return
    actionState.update { it.copy(pendingAiConfirmation = null) }
    when (val kind = pending.kind) {
      is PendingAiActionKind.ManualSmartParse ->
        kind.onError("Cancelled — nothing sent to AI.")
      is PendingAiActionKind.VoiceTranscript,
      is PendingAiActionKind.VoiceAudio ->
        if (voiceState.value is VoiceEntryUiState.Parsing) {
          voiceState.value = VoiceEntryUiState.Idle
        }
      else -> Unit
    }
  }

  fun confirmAndSendPendingAiRequest() {
    val pending = actionState.value.pendingAiConfirmation ?: return
    actionState.update { it.copy(pendingAiConfirmation = null) }
    when (val kind = pending.kind) {
      PendingAiActionKind.SpendingInsights -> {
        aiStreamJob?.cancel()
        aiStreamJob =
          viewModelScope.launch {
            birrAiRepository
              .executePreparedSpendingInsights(pending.payload)
              .collect { streamState ->
                actionState.update { it.copy(aiInsightState = streamState) }
              }
          }
      }
      is PendingAiActionKind.CategorySuggestion -> {
        viewModelScope.launch {
          actionState.update {
            it.copy(
              isSuggestingCategoryForId = kind.transactionId,
              aiSuggestionError = null,
              aiCategorySuggestion = null,
            )
          }
          birrAiRepository
            .executePreparedCategorySuggestion(pending.payload)
            .onSuccess { suggestion ->
              actionState.update {
                it.copy(
                  isSuggestingCategoryForId = null,
                  aiCategorySuggestion = kind.transactionId to suggestion,
                )
              }
            }
            .onFailure { error ->
              actionState.update {
                it.copy(
                  isSuggestingCategoryForId = null,
                  aiSuggestionError =
                    error.message ?: error.localizedMessage ?: "AI category suggestion failed.",
                )
              }
            }
        }
      }
      PendingAiActionKind.VoiceTranscript -> {
        voiceParseJob?.cancel()
        voiceParseJob =
          viewModelScope.launch {
            voiceState.value = VoiceEntryUiState.Parsing
            birrAiRepository
              .executePreparedVoiceTranscript(pending.payload)
              .onSuccess { draft -> voiceState.value = VoiceEntryUiState.DraftReady(draft) }
              .onFailure { error ->
                SecureLogger.e(TAG, "Voice transcript AI parsing failed", error)
                voiceState.value =
                  VoiceEntryUiState.Error(
                    error.message
                      ?: error.localizedMessage
                      ?: "AI parsing failed across configured providers."
                  )
              }
          }
      }
      PendingAiActionKind.VoiceAudio -> {
        voiceParseJob?.cancel()
        voiceParseJob =
          viewModelScope.launch {
            voiceState.value = VoiceEntryUiState.Parsing
            birrAiRepository
              .executePreparedVoiceAudio(pending.payload)
              .onSuccess { draft -> voiceState.value = VoiceEntryUiState.DraftReady(draft) }
              .onFailure { error ->
                SecureLogger.e(TAG, "Voice audio parsing failed", error)
                voiceState.value =
                  VoiceEntryUiState.Error(
                    error.message
                      ?: error.localizedMessage
                      ?: "Audio parsing failed across configured providers."
                  )
              }
          }
      }
      is PendingAiActionKind.ManualSmartParse -> {
        viewModelScope.launch {
          birrAiRepository
            .executePreparedVoiceTranscript(pending.payload)
            .onSuccess(kind.onDraftReady)
            .onFailure { err ->
              kind.onError(
                err.message ?: err.localizedMessage ?: "AI extraction failed across configured providers."
              )
            }
        }
      }
    }
  }

  // --- Phase 4 Voice Entry Actions ---

  fun startVoiceRecording() {
    voiceParseJob?.cancel()
    voiceAmplitudeJob?.cancel()
    voiceAmplitudeState.value = 0
    voiceAudioRecorder
      .startRecording()
      .onSuccess {
        voiceState.value = VoiceEntryUiState.Recording
        voiceAmplitudeJob =
          viewModelScope.launch {
            while (voiceState.value is VoiceEntryUiState.Recording) {
              voiceAmplitudeState.value = voiceAudioRecorder.currentAmplitude()
              delay(70L)
            }
            voiceAmplitudeState.value = 0
          }
      }
      .onFailure { error ->
        voiceState.value =
          VoiceEntryUiState.Error(
            error.localizedMessage ?: "Unable to start microphone recording."
          )
      }
  }

  fun stopVoiceRecordingAndParse() {
    voiceAmplitudeJob?.cancel()
    voiceAmplitudeState.value = 0
    val bytesResult = voiceAudioRecorder.stopAndReadBytes()
    bytesResult
      .onFailure { error ->
        voiceState.value =
          VoiceEntryUiState.Error(
            error.localizedMessage ?: "Failed to read recorded audio clip."
          )
      }
      .onSuccess { audioBytes ->
        val snapshot = uiState.value
        voiceParseJob?.cancel()
        voiceParseJob =
          viewModelScope.launch {
            birrAiRepository
              .prepareVoiceAudioPayload(
                audioBytes = audioBytes,
                mimeType = "audio/mp4",
                categories = snapshot.categories,
                accounts = snapshot.accounts,
                rules = snapshot.rules,
              )
              .onSuccess { payload ->
                actionState.update {
                  it.copy(
                    pendingAiConfirmation =
                      PendingAiConfirmation(payload = payload, kind = PendingAiActionKind.VoiceAudio)
                  )
                }
              }
              .onFailure { error ->
                voiceState.value =
                  VoiceEntryUiState.Error(
                    error.message ?: error.localizedMessage ?: "Unable to prepare audio request."
                  )
              }
          }
      }
  }

  fun cancelVoiceRecording() {
    voiceAmplitudeJob?.cancel()
    voiceAmplitudeState.value = 0
    voiceParseJob?.cancel()
    voiceAudioRecorder.cancelRecording()
    voiceState.value = VoiceEntryUiState.Idle
  }

  fun parseVoiceText(spokenText: String) {
    val cleanText = spokenText.trim()
    if (cleanText.isEmpty()) {
      voiceState.value = VoiceEntryUiState.Error("Speak or enter an English/Amharic phrase first.")
      return
    }
    val snapshot = uiState.value
    voiceParseJob?.cancel()
    voiceParseJob =
      viewModelScope.launch {
        birrAiRepository
          .prepareVoiceTranscriptPayload(
            spokenText = cleanText,
            categories = snapshot.categories,
            accounts = snapshot.accounts,
            rules = snapshot.rules,
          )
          .onSuccess { payload ->
            actionState.update {
              it.copy(
                pendingAiConfirmation =
                  PendingAiConfirmation(
                    payload = payload,
                    kind = PendingAiActionKind.VoiceTranscript,
                  )
              )
            }
          }
          .onFailure { error ->
            voiceState.value =
              VoiceEntryUiState.Error(
                error.message ?: error.localizedMessage ?: "Unable to prepare AI request."
              )
          }
      }
  }

  fun fillVoiceOfflineFallback(spokenText: String) {
    val cleanText = spokenText.trim()
    if (cleanText.isEmpty()) {
      voiceState.value = VoiceEntryUiState.Error("Enter text before running offline Quick Fill.")
      return
    }
    val snapshot = uiState.value
    birrAiRepository
      .parseOfflineSmartFallback(cleanText, snapshot.categories, snapshot.accounts, snapshot.rules)
      .onSuccess { draft -> voiceState.value = VoiceEntryUiState.DraftReady(draft) }
      .onFailure { err ->
        voiceState.value =
          VoiceEntryUiState.Error(err.localizedMessage ?: "Offline parser could not find a positive ETB amount.")
      }
  }

  fun resetVoiceEntryState() {
    voiceParseJob?.cancel()
    voiceAudioRecorder.cancelRecording()
    voiceState.value = VoiceEntryUiState.Idle
  }

  fun confirmAndSaveVoiceEntry(
    accountId: Long?,
    type: TransactionType,
    amountText: String,
    categoryId: Long?,
    counterparty: String,
    notes: String,
    confidenceLabel: String,
  ): String? {
    val parsedAmount = Money.parseEtb(amountText)
    if (parsedAmount == null || parsedAmount <= BigDecimal.ZERO) {
      return "Enter a valid positive ETB amount."
    }
    val normalizedType =
      if (type == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
    val normalizedAmount = Money.normalizeScale(parsedAmount)
    val confidence =
      runCatching { ParseConfidence.valueOf(confidenceLabel.uppercase()) }
        .getOrDefault(ParseConfidence.MEDIUM)

    viewModelScope.launch {
      val resolvedAccount =
        accountId?.let { id -> uiState.value.accounts.firstOrNull { it.id == id } }
          ?: accountRepository.getOrCreateAccount(
            senderType = SenderType.CUSTOM,
            senderKey = "CASH",
            maskedNumber = null,
            defaultDisplayName = "Cash Wallet",
          )
      val now = System.currentTimeMillis()
      val dedupeHash =
        TextNormalizer.sha256("VOICE|${resolvedAccount.accountKey}|$now|${UUID.randomUUID()}")
      val tx =
        Transaction(
          accountId = resolvedAccount.id,
          categoryId = categoryId,
          amount = normalizedAmount,
          totalDebited = normalizedAmount,
          type = normalizedType,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.VOICE,
          counterpartyName = counterparty.trim().takeIf { it.isNotEmpty() },
          accountMasked = resolvedAccount.maskedNumber,
          dedupeHash = dedupeHash,
          timestamp = now,
          rawSender = "Voice",
          parseConfidence = confidence,
          needsReview = categoryId == null,
          isExcludedFromTotals = false,
          notes = notes.trim().takeIf { it.isNotEmpty() },
        )
      transactionRepository.insertTransaction(tx)
      voiceState.value = VoiceEntryUiState.Idle
      extrasState.update {
        it.copy(
          ruleActionBanner =
            "Saved voice entry: ${Money.formatEtb(normalizedAmount)} (${resolvedAccount.displayName})."
        )
      }
      _snackbarEvents.tryEmit("Saved voice entry: ${Money.formatEtb(normalizedAmount)}")
      evaluateBudgetAlerts(LedgerCalculator.yearMonthOf(now))
    }
    return null
  }

  // --- Phase 5 Monthly Budgets, Insights & 80%/100% Alerts ---

  fun selectInsightsMonth(month: YearMonth) {
    insightsMonthState.value = month
  }

  fun saveBudgetLimit(categoryId: Long, month: YearMonth, limitText: String): String? {
    val parsedLimit = Money.parseEtb(limitText)
    if (parsedLimit == null || parsedLimit <= BigDecimal.ZERO) {
      return "Enter a valid positive ETB budget limit."
    }
    viewModelScope.launch {
      budgetRepository.upsertBudgetLimit(
        categoryId = categoryId,
        yearMonth = month.toString(),
        monthlyLimit = parsedLimit,
      )
      evaluateBudgetAlerts(month)
    }
    return null
  }

  fun deleteBudget(budgetId: Long) {
    viewModelScope.launch { budgetRepository.deleteBudget(budgetId) }
  }

  fun dismissBudgetAlerts() {
    recentBudgetAlertsState.value = emptyList()
  }

  private suspend fun evaluateBudgetAlerts(month: YearMonth) {
    val newAlerts = budgetAlertEvaluator.evaluateForMonth(month)
    if (newAlerts.isNotEmpty()) {
      recentBudgetAlertsState.update { current ->
        (newAlerts + current).distinctBy { it.budgetId to it.level }
      }
    }
  }

  // --- Phase 6 Financial Reports & CSV/PDF Export ---

  fun selectReportMonth(month: YearMonth?) {
    reportStateFlow.update {
      it.copy(
        selectedMonth = month,
        filterSpec = it.filterSpec.copy(month = month, year = month?.year ?: it.filterSpec.year),
        exportStatusMessage = null,
        exportError = null,
      )
    }
  }

  fun selectReportGroupingPeriod(period: ReportGroupingPeriod) {
    reportStateFlow.update {
      it.copy(groupingPeriod = period, exportStatusMessage = null, exportError = null)
    }
  }

  fun setIncludeOwnTransfersInReport(include: Boolean) {
    reportStateFlow.update {
      it.copy(
        includeOwnTransfersInRows = include,
        filterSpec = it.filterSpec.copy(includeOwnTransfersInRows = include),
        exportStatusMessage = null,
        exportError = null,
      )
    }
  }

  fun updateReportFilterSpec(filterSpec: ReportFilterSpec) {
    reportStateFlow.update {
      it.copy(
        selectedMonth = filterSpec.month,
        includeOwnTransfersInRows = filterSpec.includeOwnTransfersInRows,
        filterSpec = filterSpec,
        exportStatusMessage = null,
        exportError = null,
      )
    }
  }

  fun resetReportFilters() {
    reportStateFlow.update {
      it.copy(
        selectedMonth = null,
        includeOwnTransfersInRows = true,
        filterSpec = ReportFilterSpec(),
        exportStatusMessage = null,
        exportError = null,
      )
    }
  }

  fun setIncludeTaxSummaryInCsv(enabled: Boolean) {
    reportStateFlow.update {
      it.copy(
        includeTaxSummaryInCsv = enabled,
        exportStatusMessage = null,
        exportError = null,
      )
    }
  }

  fun exportCsvToUri(uri: Uri) {
    val snapshot = uiState.value.reportSnapshot
    viewModelScope.launch {
      reportStateFlow.update {
        it.copy(isExporting = true, exportStatusMessage = null, exportError = null)
      }
      reportFileExporter
        .writeCsvToUri(snapshot, uri)
        .onSuccess { byteCount ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportStatusMessage =
                "Saved CSV report (${snapshot.rows.size} rows, ${formatByteSummary(byteCount)}).",
            )
          }
        }
        .onFailure { error ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportError = error.localizedMessage ?: "Failed writing CSV report.",
            )
          }
        }
    }
  }

  fun exportPdfToUri(uri: Uri) {
    val snapshot = uiState.value.reportSnapshot
    viewModelScope.launch {
      reportStateFlow.update {
        it.copy(isExporting = true, exportStatusMessage = null, exportError = null)
      }
      reportFileExporter
        .writePdfToUri(snapshot, uri)
        .onSuccess { byteCount ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportStatusMessage =
                "Saved PDF statement (${snapshot.rows.size} rows, ${formatByteSummary(byteCount)}).",
            )
          }
        }
        .onFailure { error ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportError = error.localizedMessage ?: "Failed writing PDF statement.",
            )
          }
        }
    }
  }

  fun prepareCsvShare() {
    val snapshot = uiState.value.reportSnapshot
    viewModelScope.launch {
      reportStateFlow.update {
        it.copy(isExporting = true, exportStatusMessage = null, exportError = null)
      }
      reportFileExporter
        .prepareCsvShareUri(snapshot)
        .onSuccess { (uri, byteCount) ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              pendingShareUri = uri,
              pendingShareMimeType = "text/csv",
              pendingShareTitle = "Birr Tracker CSV · ${snapshot.periodLabel}",
              exportStatusMessage =
                "Prepared CSV share (${snapshot.rows.size} rows, ${formatByteSummary(byteCount)}).",
            )
          }
        }
        .onFailure { error ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportError = error.localizedMessage ?: "Failed preparing CSV for sharing.",
            )
          }
        }
    }
  }

  fun preparePdfShare() {
    val snapshot = uiState.value.reportSnapshot
    viewModelScope.launch {
      reportStateFlow.update {
        it.copy(isExporting = true, exportStatusMessage = null, exportError = null)
      }
      reportFileExporter
        .preparePdfShareUri(snapshot)
        .onSuccess { (uri, byteCount) ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              pendingShareUri = uri,
              pendingShareMimeType = "application/pdf",
              pendingShareTitle = "Birr Tracker PDF · ${snapshot.periodLabel}",
              exportStatusMessage =
                "Prepared PDF statement (${snapshot.rows.size} rows, ${formatByteSummary(byteCount)}).",
            )
          }
        }
        .onFailure { error ->
          reportStateFlow.update {
            it.copy(
              isExporting = false,
              exportError = error.localizedMessage ?: "Failed preparing PDF for sharing.",
            )
          }
        }
    }
  }

  fun consumePendingShare() {
    reportStateFlow.update {
      it.copy(pendingShareUri = null, pendingShareMimeType = null, pendingShareTitle = null)
    }
  }

  fun clearReportStatus() {
    reportStateFlow.update { it.copy(exportStatusMessage = null, exportError = null) }
  }

  fun setReportError(message: String) {
    reportStateFlow.update { it.copy(exportError = message) }
  }

  private fun formatByteSummary(bytes: Long): String =
    if (bytes < 1024L) "${bytes} B" else "${(bytes + 512L) / 1024L} KB"

  // --- Phase 7 App Lock, Biometrics & FLAG_SECURE Hardening ---

  fun configureAppPin(newPin: String): String? {
    if (!PinHashManager.isValidPinFormat(newPin)) {
      return "PIN must be 4 to 7 numeric digits."
    }
    viewModelScope.launch { preferencesRepository.saveAppPin(newPin, enableAppLock = true) }
    return null
  }

  fun removeAppPin(currentPin: String): String? {
    val currentConfig = uiState.value.securitySettings
    if (!PinHashManager.verifyPin(currentPin, currentConfig.pinHashB64, currentConfig.pinSaltB64)) {
      return "Incorrect current PIN."
    }
    viewModelScope.launch { preferencesRepository.clearAppPin() }
    return null
  }

  fun setAppLockEnabled(enabled: Boolean): String? {
    val currentConfig = uiState.value.securitySettings
    if (enabled && !currentConfig.hasPinConfigured) {
      return "Set an App PIN first."
    }
    viewModelScope.launch { preferencesRepository.setAppLockEnabled(enabled) }
    return if (enabled) "App Lock enabled." else "App Lock paused."
  }

  fun setBiometricUnlockEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setBiometricEnabled(enabled) }
  }

  fun setFlagSecureEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setFlagSecureEnabled(enabled) }
  }

  fun setAutoLockTimeoutSeconds(seconds: Int) {
    viewModelScope.launch { preferencesRepository.setAutoLockTimeoutSeconds(seconds) }
  }

  fun toggleBalanceMasked() {
    val next = !uiState.value.securitySettings.balanceMasked
    viewModelScope.launch { preferencesRepository.setBalanceMasked(next) }
  }

  fun toggleItemBalanceMask(itemKey: String) {
    viewModelScope.launch { preferencesRepository.toggleItemBalanceMask(itemKey) }
  }

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setAppLanguage(language: AppLanguage) {
    viewModelScope.launch { preferencesRepository.setAppLanguage(language) }
  }

  fun setReduceMotionEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setReduceMotionEnabled(enabled) }
  }

  fun setAnimationMode(mode: AnimationMode) {
    viewModelScope.launch { preferencesRepository.setAnimationMode(mode) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setHapticsEnabled(enabled) }
  }

  fun setNumberFormat(format: BirrNumberFormat) {
    viewModelScope.launch { preferencesRepository.setNumberFormat(format) }
  }

  fun setSenderEnabled(senderId: String, enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setSenderEnabled(senderId, enabled) }
  }

  fun setOwnTransferMatchingEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setOwnTransferMatchingEnabled(enabled) }
  }

  fun setLedgerDefaultPeriod(period: LedgerDefaultPeriod) {
    viewModelScope.launch {
      preferencesRepository.setLedgerDefaultPeriod(period)
      filterState.update { it.copy(periodFilter = period, selectedMonth = null) }
    }
  }

  fun setWidgetEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setWidgetEnabled(enabled) }
  }

  fun toggleWidgetAccount(accountId: Long) {
    viewModelScope.launch {
      val allIds = uiState.value.accounts.filter { !it.isArchived }.map { it.id }.toSet()
      preferencesRepository.toggleWidgetAccountId(accountId, allIds)
    }
  }

  fun selectAllWidgetAccounts() {
    viewModelScope.launch { preferencesRepository.setWidgetAccountIds(emptySet()) }
  }

  fun setBudgetAlert80Enabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setBudgetAlert80Enabled(enabled) }
  }

  fun setBudgetAlert100Enabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setBudgetAlert100Enabled(enabled) }
  }

  fun setSummaryDeliveryTime(hour: Int, minute: Int) {
    viewModelScope.launch {
      preferencesRepository.setSummaryDeliveryTime(hour, minute)
      val cfg = uiState.value.notificationSettings
      summaryScheduler.syncSchedules(
        dailyEnabled = cfg.dailySummaryEnabled,
        weeklyEnabled = cfg.weeklySummaryEnabled,
        monthlyEnabled = cfg.monthlySummaryEnabled,
        deliveryHour = hour,
        deliveryMinute = minute,
      )
    }
  }

  fun setAutoScanOnOpenEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setAutoScanOnOpenEnabled(enabled) }
  }

  fun setTransactionAlertsEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setTransactionAlertsEnabled(enabled) }
  }

  fun setDailySummaryEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setDailySummaryEnabled(enabled)
      val cfg = uiState.value.notificationSettings
      summaryScheduler.syncSchedules(
        enabled,
        cfg.weeklySummaryEnabled,
        cfg.monthlySummaryEnabled,
        cfg.summaryHour,
        cfg.summaryMinute,
      )
    }
  }

  fun setWeeklySummaryEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setWeeklySummaryEnabled(enabled)
      val cfg = uiState.value.notificationSettings
      summaryScheduler.syncSchedules(
        cfg.dailySummaryEnabled,
        enabled,
        cfg.monthlySummaryEnabled,
        cfg.summaryHour,
        cfg.summaryMinute,
      )
    }
  }

  fun setMonthlySummaryEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setMonthlySummaryEnabled(enabled)
      val cfg = uiState.value.notificationSettings
      summaryScheduler.syncSchedules(
        cfg.dailySummaryEnabled,
        cfg.weeklySummaryEnabled,
        enabled,
        cfg.summaryHour,
        cfg.summaryMinute,
      )
    }
  }

  fun sendSummaryNotificationNow(period: SummaryPeriod): String {
    val snapshot = uiState.value
    val report =
      SummaryCalculator.compute(
        period = period,
        transactions = snapshot.allTransactions,
        categories = snapshot.categories,
      )
    return if (transactionNotificationHelper.hasNotificationPermission()) {
      transactionNotificationHelper.notifyPeriodSummary(report)
      "${period.label} notification posted: ${report.toNotificationBody()}"
    } else {
      "${report.toNotificationTitle()}: ${report.toNotificationBody()}"
    }
  }

  // --- Loan Ledger & Weekly Reminders ---

  fun addLoanEntry(
    personName: String,
    amountText: String,
    direction: LoanDirection,
    loanDateMillis: Long,
    dueDateMillis: Long?,
    notes: String,
  ): String? {
    val cleanName = personName.trim()
    if (cleanName.isEmpty()) {
      return "Enter the person's name."
    }
    val parsedAmount = Money.parseEtb(amountText)
    if (parsedAmount == null || parsedAmount <= BigDecimal.ZERO) {
      return "Enter a valid positive ETB amount."
    }
    viewModelScope.launch {
      loanRepository.insertLoan(
        LoanEntry(
          personName = cleanName,
          amount = Money.normalizeScale(parsedAmount),
          direction = direction,
          loanDateMillis = loanDateMillis,
          dueDateMillis = dueDateMillis,
          isPaid = false,
          notes = notes.trim().takeIf { it.isNotEmpty() },
        )
      )
    }
    return null
  }

  fun markLoanAsPaid(loanId: Long) {
    viewModelScope.launch {
      loanRepository.markAsPaid(loanId, System.currentTimeMillis())
    }
  }

  fun reopenLoan(loanId: Long) {
    viewModelScope.launch {
      loanRepository.markAsOpen(loanId)
    }
  }

  fun deleteLoan(loanId: Long) {
    viewModelScope.launch {
      loanRepository.deleteLoan(loanId)
    }
  }

  fun setWeeklyLoanRemindersEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setWeeklyLoanRemindersEnabled(enabled)
      loanReminderScheduler.syncSchedule(enabled)
    }
  }

  fun sendWeeklyLoanReminderNow(): String {
    val openLoans = uiState.value.loanSummary.openLoans
    if (openLoans.isEmpty()) {
      return "All loans are paid — no open entries to remind."
    }
    val (title, body) = LoanAndCashCalculator.buildWeeklyLoanReminderText(openLoans)
    return if (transactionNotificationHelper.hasNotificationPermission()) {
      transactionNotificationHelper.notifyWeeklyLoanReminder(openLoans)
      "$title notification posted."
    } else {
      "$title: $body"
    }
  }

  // --- Quick Cash Expense Log ---

  fun logQuickCashExpense(
    amountText: String,
    presetLabel: String,
    categoryId: Long?,
    notes: String,
  ): String? {
    val parsedAmount = Money.parseEtb(amountText)
    if (parsedAmount == null || parsedAmount <= BigDecimal.ZERO) {
      return "Enter a valid positive ETB cash amount."
    }
    val normalizedAmount = Money.normalizeScale(parsedAmount)
    val cleanLabel = presetLabel.trim().ifEmpty { "Cash Expense" }
    val cleanNotes = notes.trim().takeIf { it.isNotEmpty() } ?: cleanLabel

    viewModelScope.launch {
      val cashAccount =
        accountRepository.getOrCreateAccount(
          senderType = SenderType.CUSTOM,
          senderKey = "CASH",
          maskedNumber = null,
          defaultDisplayName = "Cash Wallet",
        )
      val now = System.currentTimeMillis()
      val dedupeHash =
        TextNormalizer.sha256("CASH|${cashAccount.accountKey}|$now|${UUID.randomUUID()}")
      val tx =
        Transaction(
          accountId = cashAccount.id,
          categoryId = categoryId,
          amount = normalizedAmount,
          totalDebited = normalizedAmount,
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.MANUAL,
          counterpartyName = cleanLabel,
          accountMasked = cashAccount.maskedNumber,
          dedupeHash = dedupeHash,
          timestamp = now,
          rawSender = "Cash",
          parseConfidence = ParseConfidence.HIGH,
          needsReview = categoryId == null,
          isExcludedFromTotals = false,
          notes = cleanNotes,
        )
      val insertedId = transactionRepository.insertTransaction(tx)
      if (categoryId != null) {
        preferencesRepository.recordRecentCashCategory(categoryId)
      }
      if (insertedId > 0L) {
        _quickCashUndoEvents.tryEmit(
          QuickCashUndoEvent(
            message = "Logged cash expense: ${Money.formatEtb(normalizedAmount)}",
            transactionId = insertedId,
          )
        )
      } else {
        _snackbarEvents.tryEmit("Logged cash expense: ${Money.formatEtb(normalizedAmount)}")
      }
      evaluateBudgetAlerts(LedgerCalculator.yearMonthOf(now))
    }
    return null
  }

  fun undoQuickCashTransaction(transactionId: Long) {
    viewModelScope.launch {
      transactionRepository.softDeleteTransactions(listOf(transactionId))
    }
  }

  // --- Multi-Provider AI Keystore & App Check Diagnostics ---

  fun testAiProviderKey(provider: AiProvider, candidateKey: String) {
    viewModelScope.launch {
      testingAiProviderState.value = provider
      val result = aiProviderClient.testProviderKey(provider, candidateKey)
      aiTestResultsState.update { current -> current + (provider to result) }
      testingAiProviderState.value = null
    }
  }

  fun saveAiProviderKey(provider: AiProvider, rawKey: String) {
    val clean = rawKey.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      aiKeySecureStorage.saveKey(provider, clean)
      preferencesRepository.setAiProviderEnabled(provider, true)
      aiKeyVersion.update { it + 1 }
    }
  }

  fun clearAiProviderKey(provider: AiProvider) {
    viewModelScope.launch {
      aiKeySecureStorage.clearKey(provider)
      if (provider != AiProvider.GEMINI) {
        preferencesRepository.setAiProviderEnabled(provider, false)
      }
      aiTestResultsState.update { current -> current - provider }
      aiKeyVersion.update { it + 1 }
    }
  }

  fun setAiProviderEnabled(provider: AiProvider, enabled: Boolean) {
    viewModelScope.launch {
      preferencesRepository.setAiProviderEnabled(provider, enabled)
    }
  }

  fun moveAiProvider(provider: AiProvider, delta: Int) {
    viewModelScope.launch {
      preferencesRepository.moveAiProvider(provider, delta)
    }
  }

  fun verifyAppCheckToken() {
    viewModelScope.launch {
      probingAppCheckState.value = true
      val res = AppCheckDiagnostics.probeAppCheckToken(forceRefresh = true)
      appCheckProbeState.value = res
      probingAppCheckState.value = false
    }
  }

  override fun onCleared() {
    super.onCleared()
    stopCloudListeners()
    aiStreamJob?.cancel()
    voiceParseJob?.cancel()
    voiceAmplitudeJob?.cancel()
    voiceAudioRecorder.cancelRecording()
  }

  private companion object {
    const val TAG = "BirrTrackerVM"
  }
}

private data class AiConfigUiBundle(
  val configs: List<AiProviderConfigUi>,
  val testResults: Map<AiProvider, AiKeyTestResult>,
  val testingProvider: AiProvider?,
  val appCheckStatus: AppCheckStatusInfo,
  val appCheckProbeResult: AppCheckProbeResult?,
  val isProbingAppCheck: Boolean,
)

private data class Phase4To6UiBundle(
  val extras: Phase3ExtrasState,
  val voice: VoiceEntryUiState,
  val insightsMonth: YearMonth,
  val monthBudgets: List<Budget>,
  val alerts: List<BudgetAlertEvent>,
  val reportUi: ReportUiState,
  val aiConfigUi: AiConfigUiBundle,
)
