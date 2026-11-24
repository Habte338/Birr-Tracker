package com.example.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.core.logging.SecureLogger

class SmsBroadcastReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if (messages.isNullOrEmpty()) return

    // Group multipart SMS chunks by originating address.
    val grouped = linkedMapOf<String, Pair<StringBuilder, Long>>()
    for (sms in messages) {
      val sender = sms.displayOriginatingAddress?.trim().orEmpty()
      if (sender.isEmpty()) continue
      val entry = grouped.getOrPut(sender) { StringBuilder() to sms.timestampMillis }
      entry.first.append(sms.displayMessageBody.orEmpty())
    }

    val workManager = WorkManager.getInstance(context.applicationContext)
    grouped.forEach { (sender, pair) ->
      val (bodyBuilder, timestamp) = pair
      val inputData =
        Data.Builder()
          .putString(SmsIngestWorker.KEY_SENDER, sender)
          .putString(SmsIngestWorker.KEY_BODY, bodyBuilder.toString())
          .putLong(SmsIngestWorker.KEY_TIMESTAMP, timestamp)
          .build()

      val request = OneTimeWorkRequestBuilder<SmsIngestWorker>().setInputData(inputData).build()
      workManager.enqueue(request)
      SecureLogger.d("SmsReceiver", "Enqueued incoming SMS worker")
    }
  }
}
