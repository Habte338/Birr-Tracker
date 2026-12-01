package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.logging.SecureLogger
import com.example.domain.ledger.LoanAndCashCalculator
import com.example.domain.model.LoanEntry
import com.example.domain.model.Money
import com.example.domain.model.TransactionType
import com.example.domain.notifications.PeriodSummaryReport
import com.example.domain.notifications.SummaryPeriod
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

data class ImportedTransactionAlertInfo(
  val transactionId: Long,
  val amount: BigDecimal,
  val totalDebited: BigDecimal,
  val type: TransactionType,
  val counterpartyName: String?,
  val billerName: String?,
  val accountName: String,
  val categoryName: String?,
  val isExcludedFromTotals: Boolean,
)

@Singleton
class TransactionNotificationHelper @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {

  fun hasNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

  fun showQuickAddCashNotification() {
    if (!hasNotificationPermission()) return
    ensureChannels()

    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra("EXTRA_START_DESTINATION", "cash_log")
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      9901,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(context, CHANNEL_TRANSACTIONS)
      .setSmallIcon(R.drawable.ic_budget_alert)
      .setContentTitle("Quick Cash Log")
      .setContentText("Tap to record a cash expense instantly in Birr Tracker.")
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setOngoing(true)
      .setContentIntent(pendingIntent)
      .build()

    runCatching { NotificationManagerCompat.from(context).notify(99_001, notification) }
  }

  fun dismissQuickAddCashNotification() {
    runCatching { NotificationManagerCompat.from(context).cancel(99_001) }
  }

  fun notifyTransactionPerformed(info: ImportedTransactionAlertInfo) {
    if (!hasNotificationPermission()) return
    ensureChannels()

    val isIncome =
      info.type == TransactionType.INCOME || info.type == TransactionType.TRANSFER_IN
    val title =
      when {
        info.isExcludedFromTotals || info.type == TransactionType.OWN_ACCOUNT_TRANSFER ->
          "Own Account Transfer · ${Money.formatEtb(info.amount)}"
        isIncome -> "Money Received · +${Money.formatEtb(info.amount)}"
        else -> "Expense Recorded · -${Money.formatEtb(info.totalDebited)}"
      }

    val who =
      info.counterpartyName?.takeIf { it.isNotBlank() }
        ?: info.billerName?.takeIf { it.isNotBlank() }
        ?: info.accountName
    val catLabel = info.categoryName ?: "Needs Category"
    val body = "$who via ${info.accountName} · Category: $catLabel"

    postNotification(
      channelId = CHANNEL_TRANSACTIONS,
      notificationId = 20_000 + (info.transactionId.toInt() and 0x3FFF),
      title = title,
      body = body,
      highPriority = true,
    )
  }

  fun notifyBatchAutoScan(items: List<ImportedTransactionAlertInfo>) {
    if (items.isEmpty() || !hasNotificationPermission()) return
    if (items.size <= 2) {
      items.forEach { notifyTransactionPerformed(it) }
      return
    }
    ensureChannels()

    var totalIn = Money.ZERO
    var totalOut = Money.ZERO
    items.forEach { item ->
      if (!item.isExcludedFromTotals && item.type != TransactionType.OWN_ACCOUNT_TRANSFER) {
        if (item.type == TransactionType.INCOME || item.type == TransactionType.TRANSFER_IN) {
          totalIn += item.amount
        } else {
          totalOut += item.totalDebited
        }
      }
    }

    val title = "${items.size} New SMS Transactions Imported"
    val body =
      "In +${Money.formatEtb(totalIn)} · Out -${Money.formatEtb(totalOut)}. Tap to review categories."
    postNotification(
      channelId = CHANNEL_TRANSACTIONS,
      notificationId = 29_900,
      title = title,
      body = body,
      highPriority = true,
    )
  }

  fun notifyPeriodSummary(report: PeriodSummaryReport) {
    if (!hasNotificationPermission()) return
    ensureChannels()

    val id =
      when (report.period) {
        SummaryPeriod.DAILY -> 30_001
        SummaryPeriod.WEEKLY -> 30_002
        SummaryPeriod.MONTHLY -> 30_003
      }
    postNotification(
      channelId = CHANNEL_SUMMARIES,
      notificationId = id,
      title = report.toNotificationTitle(),
      body = report.toNotificationBody(),
      highPriority = false,
    )
  }

  fun notifyWeeklyLoanReminder(
    openLoans: List<LoanEntry>,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    if (openLoans.isEmpty() || !hasNotificationPermission()) return
    ensureChannels()
    val (title, body) = LoanAndCashCalculator.buildWeeklyLoanReminderText(openLoans, nowMillis)
    postNotification(
      channelId = CHANNEL_LOAN_REMINDERS,
      notificationId = 30_100,
      title = title,
      body = body,
      highPriority = false,
    )
  }

  private fun postNotification(
    channelId: String,
    notificationId: Int,
    title: String,
    body: String,
    highPriority: Boolean,
  ) {
    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_budget_alert)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(
          if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
        )
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
      .onFailure { err ->
        SecureLogger.w("TxNotif", "Unable to post notification", err)
      }
  }

  private fun ensureChannels() {
    val manager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (manager.getNotificationChannel(CHANNEL_TRANSACTIONS) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_TRANSACTIONS,
          context.getString(R.string.tx_channel_name),
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = context.getString(R.string.tx_channel_description)
        }
      )
    }
    if (manager.getNotificationChannel(CHANNEL_SUMMARIES) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_SUMMARIES,
          context.getString(R.string.summary_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = context.getString(R.string.summary_channel_description)
        }
      )
    }
    if (manager.getNotificationChannel(CHANNEL_LOAN_REMINDERS) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_LOAN_REMINDERS,
          context.getString(R.string.loan_channel_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = context.getString(R.string.loan_channel_description)
        }
      )
    }
  }

  companion object {
    const val CHANNEL_TRANSACTIONS = "birr_transactions"
    const val CHANNEL_SUMMARIES = "birr_summaries"
    const val CHANNEL_LOAN_REMINDERS = "birr_loan_reminders"
  }
}
