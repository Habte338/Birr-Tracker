package com.example.data.sms

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.core.logging.SecureLogger
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.notifications.TransactionNotificationHelper
import com.example.domain.ingestion.IngestOutcome
import com.example.domain.ingestion.TransactionIngestionCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class SmsIngestWorker @AssistedInject constructor(
  @Assisted appContext: Context,
  @Assisted workerParams: WorkerParameters,
  private val coordinator: TransactionIngestionCoordinator,
  private val preferencesRepository: UserPreferencesRepository,
  private val transactionNotificationHelper: TransactionNotificationHelper,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val sender = inputData.getString(KEY_SENDER)?.trim().orEmpty()
    val body = inputData.getString(KEY_BODY).orEmpty()
    val timestamp = inputData.getLong(KEY_TIMESTAMP, System.currentTimeMillis())

    if (sender.isEmpty() || body.isBlank()) {
      return Result.success()
    }

    return runCatching {
        val outcome = coordinator.ingestSms(sender, body, timestamp)
        if (outcome is IngestOutcome.Imported && outcome.alertInfo != null) {
          val notifPrefs = preferencesRepository.notificationSettings.first()
          if (notifPrefs.transactionAlertsEnabled) {
            transactionNotificationHelper.notifyTransactionPerformed(outcome.alertInfo)
          }
        }
        Result.success()
      }
      .getOrElse { err ->
        SecureLogger.e("SmsWorker", "Failed processing SMS worker", err)
        Result.retry()
      }
  }

  companion object {
    const val KEY_SENDER = "sms_sender"
    const val KEY_BODY = "sms_body"
    const val KEY_TIMESTAMP = "sms_timestamp"
  }
}
