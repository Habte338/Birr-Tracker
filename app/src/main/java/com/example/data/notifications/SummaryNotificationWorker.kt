package com.example.data.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.logging.SecureLogger
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.notifications.SummaryCalculator
import com.example.domain.notifications.SummaryPeriod
import com.example.domain.repository.CategoryRepository
import com.example.domain.repository.TransactionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.ZonedDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@HiltWorker
class SummaryNotificationWorker @AssistedInject constructor(
  @Assisted appContext: Context,
  @Assisted workerParams: WorkerParameters,
  private val transactionRepository: TransactionRepository,
  private val categoryRepository: CategoryRepository,
  private val preferencesRepository: UserPreferencesRepository,
  private val notificationHelper: TransactionNotificationHelper,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val periodKey = inputData.getString(KEY_PERIOD) ?: SummaryPeriod.DAILY.storageKey
    val period =
      SummaryPeriod.entries.firstOrNull { it.storageKey == periodKey } ?: SummaryPeriod.DAILY

    return runCatching {
        val prefs = preferencesRepository.notificationSettings.first()
        val isEnabled =
          when (period) {
            SummaryPeriod.DAILY -> prefs.dailySummaryEnabled
            SummaryPeriod.WEEKLY -> prefs.weeklySummaryEnabled
            SummaryPeriod.MONTHLY -> prefs.monthlySummaryEnabled
          }
        if (!isEnabled) return@runCatching Result.success()

        val transactions = transactionRepository.observeAllTransactions().first()
        val categories = categoryRepository.observeCategories().first()
        val report = SummaryCalculator.compute(period, transactions, categories)
        if (report.transactionCount > 0) {
          notificationHelper.notifyPeriodSummary(report)
        }
        Result.success()
      }
      .getOrElse { err ->
        SecureLogger.w("SummaryWorker", "Failed building $periodKey summary", err)
        Result.success()
      }
  }

  companion object {
    const val KEY_PERIOD = "summary_period"
  }
}

@Singleton
class SummaryScheduler @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {
  fun syncSchedules(
    dailyEnabled: Boolean,
    weeklyEnabled: Boolean,
    monthlyEnabled: Boolean,
    deliveryHour: Int = 20,
    deliveryMinute: Int = 0,
  ) {
    val targetHour = deliveryHour.coerceIn(0, 23)
    val targetMinute = deliveryMinute.coerceIn(0, 59)
    runCatching {
      val workManager = WorkManager.getInstance(context)
      syncSingle(
        workManager = workManager,
        workName = WORK_DAILY,
        period = SummaryPeriod.DAILY,
        enabled = dailyEnabled,
        intervalDays = 1L,
        initialDelayMinutes = minutesUntilEveningHour(targetHour, targetMinute),
      )
      syncSingle(
        workManager = workManager,
        workName = WORK_WEEKLY,
        period = SummaryPeriod.WEEKLY,
        enabled = weeklyEnabled,
        intervalDays = 7L,
        initialDelayMinutes = minutesUntilWeeklySundayEvening(targetHour, targetMinute),
      )
      syncSingle(
        workManager = workManager,
        workName = WORK_MONTHLY,
        period = SummaryPeriod.MONTHLY,
        enabled = monthlyEnabled,
        intervalDays = 30L,
        initialDelayMinutes = minutesUntilMonthEndEvening(targetHour, targetMinute),
      )
    }.onFailure { err ->
      SecureLogger.w("SummaryScheduler", "Unable to sync periodic summary workers", err)
    }
  }

  private fun syncSingle(
    workManager: WorkManager,
    workName: String,
    period: SummaryPeriod,
    enabled: Boolean,
    intervalDays: Long,
    initialDelayMinutes: Long,
  ) {
    if (!enabled) {
      workManager.cancelUniqueWork(workName)
      return
    }
    val data = Data.Builder().putString(SummaryNotificationWorker.KEY_PERIOD, period.storageKey).build()
    val request =
      PeriodicWorkRequestBuilder<SummaryNotificationWorker>(intervalDays, TimeUnit.DAYS)
        .setInitialDelay(initialDelayMinutes.coerceAtLeast(15L), TimeUnit.MINUTES)
        .setInputData(data)
        .build()
    workManager.enqueueUniquePeriodicWork(
      workName,
      ExistingPeriodicWorkPolicy.UPDATE,
      request,
    )
  }

  private fun minutesUntilEveningHour(targetHour: Int, targetMinute: Int = 0): Long {
    val zone = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.now(zone)
    var nextRun = now.withHour(targetHour).withMinute(targetMinute).withSecond(0).withNano(0)
    if (!nextRun.isAfter(now)) {
      nextRun = nextRun.plusDays(1)
    }
    return Duration.between(now, nextRun).toMinutes().coerceAtLeast(15L)
  }

  private fun minutesUntilWeeklySundayEvening(targetHour: Int, targetMinute: Int = 0): Long {
    val zone = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.now(zone)
    var nextRun =
      now.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY))
        .withHour(targetHour)
        .withMinute(targetMinute)
        .withSecond(0)
        .withNano(0)
    if (!nextRun.isAfter(now)) {
      nextRun = nextRun.plusWeeks(1)
    }
    return Duration.between(now, nextRun).toMinutes().coerceAtLeast(15L)
  }

  private fun minutesUntilMonthEndEvening(targetHour: Int, targetMinute: Int = 0): Long {
    val zone = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.now(zone)
    var nextRun =
      now.with(java.time.temporal.TemporalAdjusters.lastDayOfMonth())
        .withHour(targetHour)
        .withMinute(targetMinute)
        .withSecond(0)
        .withNano(0)
    if (!nextRun.isAfter(now)) {
      nextRun =
        now.plusMonths(1)
          .with(java.time.temporal.TemporalAdjusters.lastDayOfMonth())
          .withHour(targetHour)
          .withMinute(targetMinute)
          .withSecond(0)
          .withNano(0)
    }
    return Duration.between(now, nextRun).toMinutes().coerceAtLeast(15L)
  }

  companion object {
    private const val WORK_DAILY = "birr_summary_daily"
    private const val WORK_WEEKLY = "birr_summary_weekly"
    private const val WORK_MONTHLY = "birr_summary_monthly"
  }
}
