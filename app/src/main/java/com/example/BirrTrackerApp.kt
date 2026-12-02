package com.example

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.core.logging.SecureLogger
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.LoanReminderScheduler
import com.example.data.notifications.SummaryScheduler
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import com.example.widget.BirrSummaryWidgetProvider
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class BirrTrackerApp : Application(), Configuration.Provider {

  @Inject lateinit var workerFactory: HiltWorkerFactory

  @Inject lateinit var categoryRepository: CategoryRepository

  @Inject lateinit var transactionRepository: TransactionRepository

  @Inject lateinit var preferencesRepository: UserPreferencesRepository

  @Inject lateinit var summaryScheduler: SummaryScheduler

  @Inject lateinit var loanReminderScheduler: LoanReminderScheduler

  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

  @OptIn(FlowPreview::class)
  override fun onCreate() {
    super.onCreate()
    applicationScope.launch {
      runCatching {
          categoryRepository.seedDefaultsIfEmpty()
          val notifPrefs = preferencesRepository.notificationSettings.first()
          summaryScheduler.syncSchedules(
            dailyEnabled = notifPrefs.dailySummaryEnabled,
            weeklyEnabled = notifPrefs.weeklySummaryEnabled,
            monthlyEnabled = notifPrefs.monthlySummaryEnabled,
          )
          loanReminderScheduler.syncSchedule(notifPrefs.weeklyLoanRemindersEnabled)
        }
        .onFailure { SecureLogger.e("AppInit", "Failed seeding defaults or schedules", it) }
    }
    applicationScope.launch {
      runCatching {
        combine(
            transactionRepository.observeAllTransactions(),
            preferencesRepository.usdExchangeRateToEtb,
          ) { txs, usdRate -> txs to usdRate }
          .debounce(250L)
          .collectLatest { (txs, usdRate) ->
            BirrSummaryWidgetProvider.updateWidgetsWithTransactions(
              context = this@BirrTrackerApp,
              transactions = txs,
              usdRateToEtb = usdRate,
            )
          }
      }
        .onFailure { SecureLogger.w("AppInit", "Widget reactive refresh observer stopped", it) }
    }
  }
}
