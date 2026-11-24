package com.example.data.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.logging.SecureLogger
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.repository.LoanRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@HiltWorker
class LoanReminderWorker @AssistedInject constructor(
  @Assisted appContext: Context,
  @Assisted workerParams: WorkerParameters,
  private val loanRepository: LoanRepository,
  private val preferencesRepository: UserPreferencesRepository,
  private val notificationHelper: TransactionNotificationHelper,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    return runCatching {
        val prefs = preferencesRepository.notificationSettings.first()
        if (!prefs.weeklyLoanRemindersEnabled) return@runCatching Result.success()

        val openLoans = loanRepository.getOpenLoansOnce()
        if (openLoans.isNotEmpty()) {
          notificationHelper.notifyWeeklyLoanReminder(openLoans)
        }
        Result.success()
      }
      .getOrElse { err ->
        SecureLogger.w("LoanReminderWorker", "Failed running weekly loan reminder", err)
        Result.success()
      }
  }
}

@Singleton
class LoanReminderScheduler @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {
  fun syncSchedule(enabled: Boolean) {
    runCatching {
      val workManager = WorkManager.getInstance(context)
      if (!enabled) {
        workManager.cancelUniqueWork(WORK_WEEKLY_LOANS)
        return
      }
      val request =
        PeriodicWorkRequestBuilder<LoanReminderWorker>(7L, TimeUnit.DAYS)
          .setInitialDelay(minutesUntilNextMondayMorning(9), TimeUnit.MINUTES)
          .build()
      workManager.enqueueUniquePeriodicWork(
        WORK_WEEKLY_LOANS,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }.onFailure { err ->
      SecureLogger.w("LoanReminderScheduler", "Unable to schedule weekly loan reminder", err)
    }
  }

  private fun minutesUntilNextMondayMorning(targetHour: Int): Long {
    val zone = ZoneId.of("Africa/Addis_Ababa")
    val now = ZonedDateTime.now(zone)
    var nextRun =
      now.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
        .withHour(targetHour)
        .withMinute(0)
        .withSecond(0)
        .withNano(0)
    if (!nextRun.isAfter(now)) {
      nextRun = nextRun.plusWeeks(1)
    }
    return Duration.between(now, nextRun).toMinutes().coerceAtLeast(15L)
  }

  companion object {
    private const val WORK_WEEKLY_LOANS = "birr_weekly_loan_reminder"
  }
}
