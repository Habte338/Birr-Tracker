package com.example.data.sms

import android.content.Context
import android.provider.Telephony
import com.example.core.logging.SecureLogger
import com.example.data.notifications.ImportedTransactionAlertInfo
import com.example.domain.ingestion.IngestOutcome
import com.example.domain.ingestion.TransactionIngestionCoordinator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DetectedSenderSummary(
  val address: String,
  val messageCount: Int,
  val latestTimestampMillis: Long,
  val samplePreviewRedacted: String,
)

data class DetectedSmsMessage(
  val address: String,
  val body: String,
  val timestampMillis: Long,
  val redactedPreview: String,
)

data class InboxScanSummary(
  val scannedCount: Int,
  val importedCount: Int,
  val duplicateCount: Int,
  val ignoredCount: Int,
  val unparsedCount: Int,
)

data class IncrementalScanResult(
  val summary: InboxScanSummary,
  val importedAlerts: List<ImportedTransactionAlertInfo>,
)

enum class InboxScanRange(val label: String, val daysBack: Int?) {
  LAST_30_DAYS("Last 30 days", 30),
  LAST_90_DAYS("Last 90 days", 90),
  ALL_HISTORY("All history", null),
}

@Singleton
class SmsInboxReader @Inject constructor(
  @ApplicationContext private val context: Context,
  private val ingestionCoordinator: TransactionIngestionCoordinator,
) {

  suspend fun detectRecentSenders(maxMessages: Int = 2000): List<DetectedSenderSummary> =
    withContext(Dispatchers.IO) {
      val grouped = linkedMapOf<String, MutableList<Pair<Long, String>>>()
      val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
      runCatching {
          context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
          )?.use { cursor ->
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            var count = 0
            while (cursor.moveToNext() && count < maxMessages) {
              val address = cursor.getString(addrIdx)?.trim().orEmpty()
              val body = cursor.getString(bodyIdx).orEmpty()
              val date = cursor.getLong(dateIdx)
              if (address.isNotEmpty()) {
                grouped.getOrPut(address) { mutableListOf() }.add(date to body)
              }
              count++
            }
          }
        }
        .onFailure { SecureLogger.e("SmsReader", "Failed reading SMS inbox for sender detection", it) }

      grouped
        .map { (address, messages) ->
          val latest = messages.maxByOrNull { it.first }
          val preview =
            latest?.second
              ?.replace(Regex("""\d"""), "•")
              ?.take(72)
              .orEmpty()
          DetectedSenderSummary(
            address = address,
            messageCount = messages.size,
            latestTimestampMillis = latest?.first ?: 0L,
            samplePreviewRedacted = preview,
          )
        }
        .sortedByDescending { it.latestTimestampMillis }
    }

  suspend fun readMessagesForSender(
    senderAddress: String,
    maxCount: Int = 60,
  ): List<DetectedSmsMessage> =
    withContext(Dispatchers.IO) {
      val target = senderAddress.trim()
      if (target.isEmpty()) return@withContext emptyList()
      val result = mutableListOf<DetectedSmsMessage>()
      val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
      runCatching {
          context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
          )?.use { cursor ->
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            var scanned = 0
            while (cursor.moveToNext() && result.size < maxCount && scanned < 2500) {
              scanned++
              val address = cursor.getString(addrIdx)?.trim().orEmpty()
              if (address.equals(target, ignoreCase = true)) {
                val body = cursor.getString(bodyIdx).orEmpty()
                val date = cursor.getLong(dateIdx)
                if (body.isNotBlank()) {
                  result +=
                    DetectedSmsMessage(
                      address = address,
                      body = body,
                      timestampMillis = date,
                      redactedPreview = body.replace(Regex("""\d"""), "•").take(110),
                    )
                }
              }
            }
          }
        }
        .onFailure { SecureLogger.e("SmsReader", "Failed reading sender messages", it) }
      result
    }

  suspend fun scanInbox(range: InboxScanRange): InboxScanSummary {
    val minTimestamp =
      range.daysBack?.let { days ->
        System.currentTimeMillis() - days.toLong() * 24L * 60L * 60L * 1000L
      }
    return scanInboxInternal(minTimestamp).summary
  }

  suspend fun scanInboxSince(minTimestampMillis: Long): IncrementalScanResult =
    scanInboxInternal(minTimestampMillis)

  private suspend fun scanInboxInternal(minTimestamp: Long?): IncrementalScanResult =
    withContext(Dispatchers.IO) {
      val selection = minTimestamp?.let { "${Telephony.Sms.DATE} >= ?" }
      val selectionArgs = minTimestamp?.let { arrayOf(it.toString()) }
      val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)

      val messages = mutableListOf<Triple<String, String, Long>>()
      runCatching {
          context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            // Chronological order ensures previousBalance sanity checks evaluate accurately.
            "${Telephony.Sms.DATE} ASC",
          )?.use { cursor ->
            val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (cursor.moveToNext()) {
              val address = cursor.getString(addrIdx)?.trim().orEmpty()
              val body = cursor.getString(bodyIdx).orEmpty()
              val date = cursor.getLong(dateIdx)
              if (address.isNotEmpty() && body.isNotBlank()) {
                messages += Triple(address, body, date)
              }
            }
          }
        }
        .onFailure { SecureLogger.e("SmsReader", "Failed scanning historical SMS inbox", it) }

      var imported = 0
      var duplicates = 0
      var ignored = 0
      var unparsed = 0
      val alerts = mutableListOf<ImportedTransactionAlertInfo>()

      messages.forEach { (sender, body, timestamp) ->
        when (val outcome = ingestionCoordinator.ingestSms(sender, body, timestamp)) {
          is IngestOutcome.Imported -> {
            imported++
            outcome.alertInfo?.let { alerts += it }
          }
          is IngestOutcome.Duplicate -> duplicates++
          is IngestOutcome.Ignored -> ignored++
          is IngestOutcome.Unparsed -> unparsed++
        }
      }

      IncrementalScanResult(
        summary =
          InboxScanSummary(
            scannedCount = messages.size,
            importedCount = imported,
            duplicateCount = duplicates,
            ignoredCount = ignored,
            unparsedCount = unparsed,
          ),
        importedAlerts = alerts,
      )
    }
}
