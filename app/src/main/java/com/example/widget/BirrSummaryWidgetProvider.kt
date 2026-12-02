package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.db.dao.TransactionDao
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.domain.model.Money
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionType
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BirrWidgetEntryPoint {
  fun transactionDao(): TransactionDao

  fun preferencesRepository(): UserPreferencesRepository
}

object WidgetSpendCalculator {
  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")

  /**
   * Computes today's total spend in ETB without exposing any account balance.
   * Excludes own-account transfers and explicitly excluded entries.
   */
  fun computeTodaySpendEtb(
    transactions: List<Transaction>,
    nowMillis: Long = System.currentTimeMillis(),
    usdRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
    allowedAccountIds: Set<Long> = emptySet(),
  ): BigDecimal {
    val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(addisZone).toLocalDate()
    val total =
      transactions
        .asSequence()
        .filter { !it.isExcludedFromTotals && it.type != TransactionType.OWN_ACCOUNT_TRANSFER }
        .filter { allowedAccountIds.isEmpty() || it.accountId in allowedAccountIds }
        .filter { it.type == TransactionType.EXPENSE || it.type == TransactionType.TRANSFER_OUT }
        .filter { Instant.ofEpochMilli(it.timestamp).atZone(addisZone).toLocalDate() == today }
        .fold(Money.ZERO) { acc, tx -> acc + tx.etbEquivalentTotal(usdRateToEtb) }
    return Money.normalizeScale(total)
  }
}

class BirrSummaryWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val widgetPayload =
          runCatching {
            val entryPoint =
              EntryPointAccessors.fromApplication(
                context.applicationContext,
                BirrWidgetEntryPoint::class.java,
              )
            val prefsRepo = entryPoint.preferencesRepository()
            WidgetSnapshot(
              transactions = entryPoint.transactionDao().observeAll().first().map { it.toDomain() },
              usdRate = prefsRepo.usdExchangeRateToEtb.first(),
              widgetEnabled = prefsRepo.widgetEnabled.first(),
              allowedAccountIds = prefsRepo.widgetAccountIds.first(),
            )
          }
            .getOrDefault(
              WidgetSnapshot(
                transactions = emptyList(),
                usdRate = Money.DEFAULT_USD_RATE_ETB,
                widgetEnabled = true,
                allowedAccountIds = emptySet(),
              )
            )

        updateWidgetsWithTransactions(
          context = context,
          transactions = widgetPayload.transactions,
          usdRateToEtb = widgetPayload.usdRate,
          widgetEnabled = widgetPayload.widgetEnabled,
          allowedAccountIds = widgetPayload.allowedAccountIds,
          appWidgetManager = appWidgetManager,
          targetWidgetIds = appWidgetIds,
        )
      } finally {
        pendingResult?.finish()
      }
    }
  }

  private data class WidgetSnapshot(
    val transactions: List<Transaction>,
    val usdRate: BigDecimal,
    val widgetEnabled: Boolean,
    val allowedAccountIds: Set<Long>,
  )

  companion object {
    const val EXTRA_START_DESTINATION = "EXTRA_START_DESTINATION"
    const val DEST_QUICK_CASH = "cash_log"

    fun buildRemoteViews(
      context: Context,
      appWidgetId: Int,
      todaySpendEtb: BigDecimal,
      widgetEnabled: Boolean = true,
    ): RemoteViews {
      val openAppIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      val openAppPendingIntent =
        PendingIntent.getActivity(
          context,
          appWidgetId * 10 + 1,
          openAppIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val quickCashIntent =
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_START_DESTINATION, DEST_QUICK_CASH)
        }
      val quickCashPendingIntent =
        PendingIntent.getActivity(
          context,
          appWidgetId * 10 + 2,
          quickCashIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      return RemoteViews(context.packageName, R.layout.widget_birr_summary).apply {
        if (widgetEnabled) {
          setTextViewText(R.id.widgetTitleText, "Birr Tracker · Today Spend")
          setTextViewText(R.id.widgetTodaySpendText, Money.formatEtb(todaySpendEtb))
          setTextViewText(R.id.widgetSubtitleText, "Balances hidden for privacy")
          setTextViewText(R.id.widgetQuickCashButton, "+ Quick Cash")
          setOnClickPendingIntent(R.id.widgetQuickCashButton, quickCashPendingIntent)
        } else {
          setTextViewText(R.id.widgetTitleText, "Birr Tracker Widget")
          setTextViewText(R.id.widgetTodaySpendText, "Paused")
          setTextViewText(R.id.widgetSubtitleText, "Turn on in Settings -> Home widget")
          setTextViewText(R.id.widgetQuickCashButton, "Open App")
          setOnClickPendingIntent(R.id.widgetQuickCashButton, openAppPendingIntent)
        }
        setOnClickPendingIntent(R.id.widgetRootLayout, openAppPendingIntent)
      }
    }

    fun updateWidgetsWithTransactions(
      context: Context,
      transactions: List<Transaction>,
      usdRateToEtb: BigDecimal = Money.DEFAULT_USD_RATE_ETB,
      widgetEnabled: Boolean = true,
      allowedAccountIds: Set<Long> = emptySet(),
      appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context),
      targetWidgetIds: IntArray? = null,
      nowMillis: Long = System.currentTimeMillis(),
    ) {
      val ids =
        targetWidgetIds
          ?: runCatching {
              appWidgetManager.getAppWidgetIds(
                ComponentName(context, BirrSummaryWidgetProvider::class.java)
              )
            }
            .getOrDefault(intArrayOf())
      if (ids.isEmpty()) return

      val todaySpend =
        if (widgetEnabled) {
          WidgetSpendCalculator.computeTodaySpendEtb(
            transactions = transactions,
            nowMillis = nowMillis,
            usdRateToEtb = usdRateToEtb,
            allowedAccountIds = allowedAccountIds,
          )
        } else {
          Money.ZERO
        }
      for (appWidgetId in ids) {
        val views = buildRemoteViews(context, appWidgetId, todaySpend, widgetEnabled = widgetEnabled)
        appWidgetManager.updateAppWidget(appWidgetId, views)
      }
    }

    fun updateAppWidget(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int,
      todaySpendEtb: BigDecimal = Money.ZERO,
      widgetEnabled: Boolean = true,
    ) {
      val views = buildRemoteViews(context, appWidgetId, todaySpendEtb, widgetEnabled = widgetEnabled)
      appWidgetManager.updateAppWidget(appWidgetId, views)
    }
  }
}
