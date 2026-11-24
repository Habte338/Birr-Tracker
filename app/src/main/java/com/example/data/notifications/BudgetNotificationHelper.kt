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
import com.example.domain.ledger.BudgetAlertLevel
import com.example.domain.model.Money
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

fun interface BudgetNotifier {
  fun notifyThresholdCrossed(
    budgetId: Long,
    categoryName: String,
    yearMonth: YearMonth,
    spent: BigDecimal,
    limit: BigDecimal,
    percentUsed: Int,
    level: BudgetAlertLevel,
  )
}

@Singleton
class BudgetNotificationHelper @Inject constructor(
  @param:ApplicationContext private val context: Context,
) : BudgetNotifier {

  override fun notifyThresholdCrossed(
    budgetId: Long,
    categoryName: String,
    yearMonth: YearMonth,
    spent: BigDecimal,
    limit: BigDecimal,
    percentUsed: Int,
    level: BudgetAlertLevel,
  ) {
    if (level == BudgetAlertLevel.NORMAL) return
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      return
    }

    ensureChannel()

    val isExceeded = level == BudgetAlertLevel.EXCEEDED_100
    val title =
      if (isExceeded) {
        "Budget Exceeded: $categoryName ($percentUsed%)"
      } else {
        "80% Budget Warning: $categoryName ($percentUsed%)"
      }
    val body =
      if (isExceeded) {
        "Spent ${Money.formatEtb(spent)} of ${Money.formatEtb(limit)} for $yearMonth."
      } else {
        "Reached ${Money.formatEtb(spent)} out of your ${Money.formatEtb(limit)} limit for $yearMonth."
      }

    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        budgetId.toInt(),
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_budget_alert)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(
          if (isExceeded) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT
        )
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    val notificationId =
      (budgetId.toInt() * 10) + if (isExceeded) 2 else 1
    runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
      .onFailure { err ->
        SecureLogger.w("BudgetNotif", "Unable to post budget notification", err)
      }
  }

  private fun ensureChannel() {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        context.getString(R.string.budget_channel_name),
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = context.getString(R.string.budget_channel_description)
      }
    manager.createNotificationChannel(channel)
  }

  companion object {
    const val CHANNEL_ID = "budget_alerts"
  }
}
