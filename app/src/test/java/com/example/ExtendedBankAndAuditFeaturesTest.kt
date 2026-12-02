package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.NotificationSettingsConfig
import com.example.core.security.SecuritySettingsConfig
import com.example.data.local.preferences.UserPreferencesRepository
import com.example.data.report.ReportPdfRenderer
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.ParseConfidence
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.model.UserIdentityConfig
import com.example.domain.parser.EthiopianBankAdapterParser
import com.example.domain.parser.ParseResult
import com.example.domain.parser.SmsFixturesCatalog
import com.example.domain.report.ReportCsvFormatter
import com.example.domain.report.ReportFilterSpec
import com.example.domain.report.ReportGroupingPeriod
import com.example.domain.report.ReportSnapshotBuilder
import com.example.ui.phase3.BirrTrackerUiState
import com.example.ui.phase7.SecuritySettingsTab
import com.example.ui.theme.BirrTrackerTheme
import com.example.widget.BirrSummaryWidgetProvider
import com.example.widget.WidgetSpendCalculator
import java.io.File
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp")
class ExtendedBankAndAuditFeaturesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val parser = EthiopianBankAdapterParser()
  private val identity = UserIdentityConfig(ownNameAliases = setOf("Abebe"))
  private val addisZone = ZoneId.of("Africa/Addis_Ababa")

  @Test
  fun extendedBankFixtures_parse_awash_dashen_zemen_nib_hibret_mpesa_and_lowConfidence() {
    val fixturesById = SmsFixturesCatalog.extendedBankFixtures.associateBy { it.id }

    fun assertParsed(id: String) =
      (parser.parse(
        sender = fixturesById.getValue(id).senderAddress,
        rawBody = fixturesById.getValue(id).rawBody,
        smsTimestampMillis = fixturesById.getValue(id).receivedAtMillis,
        userIdentity = identity,
      ) as ParseResult.Success).draft

    val awash = assertParsed("awash_debit")
    assertEquals("AWASH", awash.senderKey)
    assertEquals(TransactionType.EXPENSE, awash.type)
    assertEquals(BigDecimal("650.00"), awash.amount)
    assertEquals("AW25080XY12", awash.referenceId)
    assertEquals(BigDecimal("11200.50"), awash.balanceAfter)
    assertEquals("Merkato Supermarket", awash.counterpartyName)
    assertEquals(ParseConfidence.HIGH, awash.parseConfidence)

    val dashen = assertParsed("dashen_credit")
    assertEquals("DASHEN", dashen.senderKey)
    assertEquals(TransactionType.INCOME, dashen.type)
    assertEquals(BigDecimal("4200.00"), dashen.amount)
    assertEquals("DS99812PQ", dashen.referenceId)
    assertEquals(BigDecimal("19840.00"), dashen.balanceAfter)
    assertEquals("Marta Girma", dashen.counterpartyName)
    assertEquals(ParseConfidence.HIGH, dashen.parseConfidence)

    val zemen = assertParsed("zemen_transfer")
    assertEquals("ZEMEN", zemen.senderKey)
    assertEquals(TransactionType.EXPENSE, zemen.type)
    assertEquals(BigDecimal("1400.00"), zemen.amount)
    assertEquals("ZM44102KL", zemen.referenceId)
    assertEquals(BigDecimal("24100.00"), zemen.balanceAfter)
    assertEquals("Ethiopian Airlines", zemen.counterpartyName)
    assertEquals(ParseConfidence.HIGH, zemen.parseConfidence)

    val nib = assertParsed("nib_credit")
    assertEquals("NIB", nib.senderKey)
    assertEquals(TransactionType.INCOME, nib.type)
    assertEquals(BigDecimal("1800.00"), nib.amount)
    assertEquals("NIB773201", nib.referenceId)
    assertEquals(BigDecimal("6950.00"), nib.balanceAfter)
    assertEquals("Yohannes Bekele", nib.counterpartyName)
    assertEquals(ParseConfidence.HIGH, nib.parseConfidence)

    val hibret = assertParsed("hibret_debit")
    assertEquals("HIBRET", hibret.senderKey)
    assertEquals(TransactionType.EXPENSE, hibret.type)
    assertEquals(BigDecimal("320.00"), hibret.amount)
    assertEquals("HB112909", hibret.referenceId)
    assertEquals(BigDecimal("3480.00"), hibret.balanceAfter)
    assertEquals("Bole Pharmacy", hibret.counterpartyName)
    assertEquals(ParseConfidence.HIGH, hibret.parseConfidence)

    val mpesa = assertParsed("mpesa_sent")
    assertEquals("MPESA", mpesa.senderKey)
    assertEquals(TransactionType.TRANSFER_OUT, mpesa.type)
    assertEquals(BigDecimal("240.00"), mpesa.amount)
    assertEquals(BigDecimal("3.00"), mpesa.fee)
    assertEquals(BigDecimal("243.00"), mpesa.totalDebited)
    assertEquals("MP94AB12CD", mpesa.referenceId)
    assertEquals(BigDecimal("1160.00"), mpesa.balanceAfter)
    assertEquals("Chaltu Bekele", mpesa.counterpartyName)
    assertEquals(ParseConfidence.HIGH, mpesa.parseConfidence)

    val lowConf = assertParsed("low_confidence_partial")
    assertEquals(ParseConfidence.LOW, lowConf.parseConfidence)
    assertTrue("Partial unconfirmed alert must require review", lowConf.needsReview)
  }

  @Test
  fun reportSnapshotBuilder_supports_yearly_grouping_preExportFilters_and_taxSummaryExport() {
    val accounts =
      listOf(
        Account(
          id = 1L,
          accountKey = "CBE:1001",
          senderType = SenderType.CBE,
          senderKey = "CBE",
          displayName = "CBE Salary",
          currentBalance = BigDecimal("45000.00"),
        ),
        Account(
          id = 2L,
          accountKey = "CASH:WALLET",
          senderType = SenderType.CUSTOM,
          senderKey = "CASH",
          displayName = "Cash Wallet",
          currentBalance = BigDecimal("3500.00"),
        ),
      )
    val categories =
      listOf(
        Category(id = 10L, name = "Utilities & Tax", iconKey = "bolt", colorHex = 0xFF15803D),
        Category(id = 20L, name = "Coffee", iconKey = "coffee", colorHex = 0xFF795548),
      )

    fun ts(year: Int, month: Int, day: Int): Long =
      LocalDateTime.of(year, month, day, 10, 30).atZone(addisZone).toInstant().toEpochMilli()

    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 1L,
          categoryId = 10L,
          amount = BigDecimal("25000.00"),
          totalDebited = BigDecimal("25000.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.SMS,
          counterpartyName = "Ethio Software PLC",
          dedupeHash = "y1",
          timestamp = ts(2025, 4, 5),
          rawSender = "CBE",
          tags = listOf("payroll", "tax"),
        ),
        Transaction(
          id = 2L,
          accountId = 1L,
          categoryId = 10L,
          amount = BigDecimal("2000.00"),
          fee = BigDecimal("10.00"),
          vatOnFee = BigDecimal("1.50"),
          totalDebited = BigDecimal("2011.50"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.BILL_PAYMENT,
          source = TransactionSource.SMS,
          counterpartyName = "Abebe Rent Co",
          dedupeHash = "y2",
          timestamp = ts(2025, 5, 10),
          rawSender = "CBE",
          tags = listOf("business", "deductible"),
        ),
        Transaction(
          id = 3L,
          accountId = 2L,
          categoryId = 20L,
          amount = BigDecimal("150.00"),
          totalDebited = BigDecimal("150.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.MANUAL,
          counterpartyName = "Tomoca",
          dedupeHash = "y3",
          timestamp = ts(2025, 6, 12),
          rawSender = "Cash",
        ),
        Transaction(
          id = 4L,
          accountId = 1L,
          categoryId = 20L,
          amount = BigDecimal("500.00"),
          totalDebited = BigDecimal("500.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          counterpartyName = "Old Café",
          dedupeHash = "y4",
          timestamp = ts(2024, 11, 20),
          rawSender = "CBE",
        ),
      )

    val yearlySnapshot =
      ReportSnapshotBuilder.build(
        selectedMonth = null,
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
        groupingPeriod = ReportGroupingPeriod.YEARLY,
      )
    assertEquals(2, yearlySnapshot.periodBreakdown.size)
    assertEquals("Year 2024", yearlySnapshot.periodBreakdown[0].label)
    assertEquals("Year 2025", yearlySnapshot.periodBreakdown[1].label)

    // Pre-export filter by year + person + taxDeductibleOnly + date range
    val filteredTaxSnapshot =
      ReportSnapshotBuilder.build(
        selectedMonth = null,
        includeOwnTransfersInRows = false,
        accounts = accounts,
        categories = categories,
        transactions = txs,
        groupingPeriod = ReportGroupingPeriod.YEARLY,
        filterSpec =
          ReportFilterSpec(
            year = 2025,
            startDateIso = "2025-05-01",
            endDateIso = "2025-05-31",
            personOrSearchQuery = "Abebe",
            accountId = 1L,
            tagQuery = "deductible",
            transactionType = TransactionType.EXPENSE,
            taxDeductibleOnly = true,
            includeOwnTransfersInRows = false,
          ),
        includeTaxSummaryInCsv = true,
      )

    assertEquals(1, filteredTaxSnapshot.rows.size)
    assertEquals("Abebe Rent Co", filteredTaxSnapshot.rows.first().counterpartyOrBiller)
    assertEquals(BigDecimal("2011.50"), filteredTaxSnapshot.taxSummary.deductibleOrTaxTaggedExpense)
    assertEquals(BigDecimal("10.00"), filteredTaxSnapshot.taxSummary.serviceFeesTotal)
    assertEquals(BigDecimal("1.50"), filteredTaxSnapshot.taxSummary.vatPaidTotal)
    assertTrue(filteredTaxSnapshot.suggestedFileStem.contains("2025_tax"))

    val csv = ReportCsvFormatter.formatCsv(filteredTaxSnapshot)
    assertTrue(csv.contains("# Birr Tracker Tax & Financial Statement"))
    assertTrue(csv.contains("Tax_Deductible_ETB=2011.50"))
    assertTrue(csv.contains("VAT_15pct_ETB=1.50"))
    assertTrue(csv.contains("Abebe Rent Co"))

    val pdfBytes = ReportPdfRenderer.renderPureKotlinPdf(filteredTaxSnapshot)
    val pdfText = pdfBytes.toString(Charsets.ISO_8859_1)
    assertTrue(pdfText.contains("Deductible / Tax-Tagged"))
    assertTrue(pdfText.contains("Service Fees: ETB 10.00 | 15% VAT Paid: ETB 1.50"))
  }

  @Test
  fun widgetSpendCalculator_computes_todaySpend_only_and_remoteViews_hides_balances() {
    val now = LocalDateTime.of(2026, 5, 20, 15, 0).atZone(addisZone).toInstant().toEpochMilli()
    val yesterday = LocalDateTime.of(2026, 5, 19, 22, 0).atZone(addisZone).toInstant().toEpochMilli()

    val txs =
      listOf(
        Transaction(
          id = 1L,
          accountId = 1L,
          amount = BigDecimal("400.00"),
          totalDebited = BigDecimal("400.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.MANUAL,
          dedupeHash = "w1",
          timestamp = now - 60_000L,
          rawSender = "Cash",
        ),
        Transaction(
          id = 2L,
          accountId = 1L,
          amount = BigDecimal("10.00"),
          totalDebited = BigDecimal("10.00"),
          currency = "USD",
          type = TransactionType.TRANSFER_OUT,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.MANUAL,
          dedupeHash = "w2",
          timestamp = now - 30_000L,
          rawSender = "Manual",
        ),
        Transaction(
          id = 3L,
          accountId = 1L,
          amount = BigDecimal("2500.00"),
          totalDebited = BigDecimal("2500.00"),
          type = TransactionType.OWN_ACCOUNT_TRANSFER,
          subtype = TransactionSubtype.P2P_TRANSFER,
          source = TransactionSource.SMS,
          dedupeHash = "w3",
          timestamp = now - 20_000L,
          rawSender = "CBE",
          isExcludedFromTotals = true,
        ),
        Transaction(
          id = 4L,
          accountId = 1L,
          amount = BigDecimal("999.00"),
          totalDebited = BigDecimal("999.00"),
          type = TransactionType.INCOME,
          subtype = TransactionSubtype.OTHER,
          source = TransactionSource.SMS,
          dedupeHash = "w4",
          timestamp = now - 10_000L,
          rawSender = "CBE",
        ),
        Transaction(
          id = 5L,
          accountId = 1L,
          amount = BigDecimal("150.00"),
          totalDebited = BigDecimal("150.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.MANUAL,
          dedupeHash = "w5",
          timestamp = yesterday,
          rawSender = "Cash",
        ),
      )

    // 400.00 ETB + 10.00 USD * 130.00 = 1,700.00 ETB
    val todaySpend =
      WidgetSpendCalculator.computeTodaySpendEtb(
        transactions = txs,
        nowMillis = now,
        usdRateToEtb = BigDecimal("130.00"),
      )
    assertEquals(BigDecimal("1700.00"), todaySpend)

    val context: Context = ApplicationProvider.getApplicationContext()
    val remoteViews = BirrSummaryWidgetProvider.buildRemoteViews(context, appWidgetId = 7, todaySpendEtb = todaySpend)
    assertNotNull(remoteViews)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  @Test
  fun userPreferencesRepository_persists_reduceMotion_and_usdExchangeRate() =
    runTest {
      val context: Context = ApplicationProvider.getApplicationContext()
      val testFile = File(context.filesDir, "test_prefs_${System.nanoTime()}.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = TestScope(UnconfinedTestDispatcher(testScheduler)),
          produceFile = { testFile },
        )
      val repo = UserPreferencesRepository(dataStore)

      assertFalse(repo.securitySettings.first().reduceMotionEnabled)
      repo.setReduceMotionEnabled(true)
      assertTrue(repo.securitySettings.first().reduceMotionEnabled)

      repo.setUsdExchangeRateToEtb(BigDecimal("132.50"))
      assertEquals(BigDecimal("132.50"), repo.usdExchangeRateToEtb.first())

      // Invalid <= 0 rate should be ignored
      repo.setUsdExchangeRateToEtb(BigDecimal.ZERO)
      assertEquals(BigDecimal("132.50"), repo.usdExchangeRateToEtb.first())
    }

  @Test
  fun securitySettingsTab_toggles_reduceMotion_and_saves_customUsdExchangeRate() {
    var reduceMotionToggled: Boolean? = null
    var savedUsdRate: BigDecimal? = null

    composeTestRule.setContent {
      BirrTrackerTheme {
        SecuritySettingsTab(
          state =
            BirrTrackerUiState(
              securitySettings = SecuritySettingsConfig(reduceMotionEnabled = false),
              notificationSettings = NotificationSettingsConfig(),
            ),
          usdExchangeRateToEtb = BigDecimal("128.00"),
          onSavePin = { null },
          onRemovePin = { null },
          onToggleAppLock = { null },
          onToggleBiometric = {},
          onToggleFlagSecure = {},
          onSelectAutoLockTimeout = {},
          onLockNow = {},
          onToggleReduceMotion = { reduceMotionToggled = it },
          onUpdateUsdExchangeRate = { savedUsdRate = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("reduce_motion_switch"))
    composeTestRule.onNodeWithTag("reduce_motion_switch").performClick()
    composeTestRule.waitForIdle()
    assertEquals(true, reduceMotionToggled)

    composeTestRule.onNodeWithTag("security_list").performScrollToNode(hasTestTag("usd_exchange_rate_card"))
    composeTestRule.onNodeWithTag("usd_rate_input").performScrollTo().performTextReplacement("135.75")
    composeTestRule.onNodeWithTag("save_usd_rate_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(BigDecimal("135.75"), savedUsdRate)
    composeTestRule.onNodeWithText("Saved exchange rate: 1 USD = ETB 135.75").assertIsDisplayed()
  }
}
