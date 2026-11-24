package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.report.ReportFileExporter
import com.example.data.report.ReportPdfRenderer
import com.example.domain.model.Account
import com.example.domain.model.Category
import com.example.domain.model.SenderType
import com.example.domain.model.Transaction
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import com.example.domain.report.ReportCsvFormatter
import com.example.domain.report.ReportSnapshotBuilder
import java.io.File
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ReportsExportTest {

  private lateinit var context: Context
  private val addisZone = ZoneId.of("Africa/Addis_Ababa")

  private val accounts =
    listOf(
      Account(
        id = 1L,
        accountKey = "TELEBIRR:DEFAULT",
        senderType = SenderType.TELEBIRR,
        senderKey = "TELEBIRR",
        displayName = "Telebirr E-Money",
        currentBalance = BigDecimal("9314.17"),
      ),
      Account(
        id = 2L,
        accountKey = "CBE:1000****45",
        senderType = SenderType.CBE,
        senderKey = "CBE",
        maskedNumber = "1000****45",
        displayName = "CBE Checking",
        currentBalance = BigDecimal("14250.00"),
      ),
    )

  private val categories =
    listOf(
      Category(id = 10L, name = "Food & Dining", iconKey = "restaurant", colorHex = 0xFF15803D),
      Category(
        id = 11L,
        name = "Internal Transfer",
        iconKey = "swap_horiz",
        colorHex = 0xFF475569,
        isInternalTransfer = true,
      ),
    )

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
  }

  private fun sampleTransactions(): List<Transaction> {
    val mar01 = LocalDateTime.of(2025, 3, 1, 9, 15).atZone(addisZone).toInstant().toEpochMilli()
    val mar12 = LocalDateTime.of(2025, 3, 12, 14, 30).atZone(addisZone).toInstant().toEpochMilli()
    val mar15 = LocalDateTime.of(2025, 3, 15, 16, 45).atZone(addisZone).toInstant().toEpochMilli()
    val feb20 = LocalDateTime.of(2025, 2, 20, 11, 0).atZone(addisZone).toInstant().toEpochMilli()

    return listOf(
      Transaction(
        id = 1L,
        accountId = 2L,
        categoryId = null,
        amount = BigDecimal("14250.00"),
        totalDebited = BigDecimal("14250.00"),
        type = TransactionType.INCOME,
        subtype = TransactionSubtype.P2P_TRANSFER,
        source = TransactionSource.SMS,
        counterpartyName = "Addis Tech PLC",
        referenceId = "FT25060XYZ",
        dedupeHash = "r1",
        timestamp = mar01,
        rawSender = "CBE",
      ),
      Transaction(
        id = 2L,
        accountId = 1L,
        categoryId = 10L,
        amount = BigDecimal("1000.00"),
        fee = BigDecimal("0.53"),
        vatOnFee = BigDecimal("0.08"),
        totalDebited = BigDecimal("1000.61"),
        balanceAfter = BigDecimal("9314.17"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.MERCHANT,
        source = TransactionSource.SMS,
        counterpartyName = "Kaldi's, \"Bole\"",
        referenceId = "TXN998811",
        dedupeHash = "r2",
        timestamp = mar12,
        rawSender = "127",
        notes = "=1+1 suspicious formula",
      ),
      Transaction(
        id = 3L,
        accountId = 1L,
        categoryId = 11L,
        amount = BigDecimal("2500.00"),
        totalDebited = BigDecimal("2500.00"),
        type = TransactionType.OWN_ACCOUNT_TRANSFER,
        subtype = TransactionSubtype.P2P_TRANSFER,
        source = TransactionSource.SMS,
        counterpartyName = "A/r Tele Birr",
        dedupeHash = "r3",
        timestamp = mar15,
        rawSender = "BOA",
        isExcludedFromTotals = true,
      ),
      Transaction(
        id = 4L,
        accountId = 1L,
        categoryId = 10L,
        amount = BigDecimal("200.00"),
        totalDebited = BigDecimal("200.00"),
        type = TransactionType.EXPENSE,
        subtype = TransactionSubtype.MERCHANT,
        source = TransactionSource.VOICE,
        counterpartyName = "Tomoca",
        dedupeHash = "r4",
        timestamp = feb20,
        rawSender = "Voice",
      ),
    )
  }

  @Test
  fun `snapshot builder scopes by month vs all-time and excludes own transfers from BigDecimal totals`() {
    val txs = sampleTransactions()
    val march = YearMonth.of(2025, 3)

    val marchWithOwn =
      ReportSnapshotBuilder.build(
        selectedMonth = march,
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
      )

    assertEquals(BigDecimal("14250.00"), marchWithOwn.summary.totalIncome)
    assertEquals(BigDecimal("1000.61"), marchWithOwn.summary.totalExpense)
    assertEquals(BigDecimal("0.61"), marchWithOwn.summary.totalFees)
    assertEquals(BigDecimal("13249.39"), marchWithOwn.summary.netCashflow)
    assertEquals(BigDecimal("2500.00"), marchWithOwn.summary.excludedTransferTotal)
    assertEquals(3, marchWithOwn.rows.size)
    assertEquals(1, marchWithOwn.categoryBreakdown.size)
    assertEquals("birr_tracker_2025-03", marchWithOwn.suggestedFileStem)

    val marchWithoutOwn =
      ReportSnapshotBuilder.build(
        selectedMonth = march,
        includeOwnTransfersInRows = false,
        accounts = accounts,
        categories = categories,
        transactions = txs,
      )
    assertEquals(2, marchWithoutOwn.rows.size)
    assertFalse(marchWithoutOwn.rows.any { it.isExcludedOwnTransfer })
    assertEquals(BigDecimal("14250.00"), marchWithoutOwn.summary.totalIncome)
    assertEquals(BigDecimal("1000.61"), marchWithoutOwn.summary.totalExpense)

    val allTime =
      ReportSnapshotBuilder.build(
        selectedMonth = null,
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
      )
    assertEquals(4, allTime.rows.size)
    assertEquals(BigDecimal("1200.61"), allTime.summary.totalExpense)
    assertEquals("birr_tracker_all_time", allTime.suggestedFileStem)
  }

  @Test
  fun `csv formatter writes UTF8 BOM, RFC4180 quotes, neutralizes formulas, and preserves BigDecimal scale`() {
    val snapshot =
      ReportSnapshotBuilder.build(
        selectedMonth = YearMonth.of(2025, 3),
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = sampleTransactions(),
      )

    val csv = ReportCsvFormatter.formatCsv(snapshot)
    assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
    assertTrue("RFC-4180 escaping must double-quote embedded quotes and commas", csv.contains("\"Kaldi's, \"\"Bole\"\"\""))
    assertTrue("Leading '=' in text field must be neutralized", csv.contains("'=1+1 suspicious formula"))
    assertTrue("Exact BigDecimal income must be preserved", csv.contains(",14250.00,"))
    assertTrue("Exact BigDecimal fee + VAT must be preserved", csv.contains(",0.53,0.08,0.00,1000.61,9314.17,"))

    val nonEmptyLines = csv.lines().filter { it.isNotBlank() }
    // 1 header + 3 March rows
    assertEquals(4, nonEmptyLines.size)
  }

  @Test
  fun `pdf renderer creates valid multi-page PDF bytes across more than 35 rows`() {
    val baseTs = LocalDateTime.of(2025, 3, 1, 8, 0).atZone(addisZone).toInstant().toEpochMilli()
    val manyTxs =
      (1..42).map { index ->
        Transaction(
          id = index.toLong(),
          accountId = 1L,
          categoryId = 10L,
          amount = BigDecimal("125.50"),
          fee = BigDecimal("0.50"),
          totalDebited = BigDecimal("126.00"),
          type = TransactionType.EXPENSE,
          subtype = TransactionSubtype.MERCHANT,
          source = TransactionSource.SMS,
          counterpartyName = "Merchant #$index",
          dedupeHash = "pdf_$index",
          timestamp = baseTs + index * 60_000L,
          rawSender = "127",
        )
      }

    val snapshot =
      ReportSnapshotBuilder.build(
        selectedMonth = YearMonth.of(2025, 3),
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = manyTxs,
      )

    val pdfBytes = ReportPdfRenderer.renderPdf(snapshot)
    assertTrue("PDF byte output should be substantial", pdfBytes.size > 1_000)
    val pdfText = pdfBytes.toString(Charsets.ISO_8859_1)
    assertTrue("PDF must start with %PDF- header", pdfText.startsWith("%PDF-"))
    assertTrue("PDF must end with %%EOF", pdfText.trimEnd().endsWith("%%EOF"))
    assertTrue("42 rows plus summary must paginate across 2 pages", pdfText.contains("/Count 2"))
    assertTrue("First merchant row must appear in PDF", pdfText.contains("Merchant #1"))
    assertTrue("Last merchant row must appear on page 2", pdfText.contains("Merchant #42"))
  }

  @Test
  fun `file exporter writes SAF URIs, shares via registered FileProvider, and uses zero storage permissions`() =
    runTest {
      val pm = context.packageManager
      @Suppress("DEPRECATION")
      val pkgInfo =
        pm.getPackageInfo(
          context.packageName,
          PackageManager.GET_PROVIDERS or PackageManager.GET_PERMISSIONS,
        )
      val providerAuthorities = pkgInfo.providers?.map { it.authority }.orEmpty()
      assertTrue(
        "FileProvider must be registered for ${context.packageName}.fileprovider",
        providerAuthorities.contains("${context.packageName}.fileprovider"),
      )
      val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
      assertFalse(permissions.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE))
      assertFalse(permissions.contains(android.Manifest.permission.WRITE_EXTERNAL_STORAGE))

      val snapshot =
        ReportSnapshotBuilder.build(
          selectedMonth = YearMonth.of(2025, 3),
          includeOwnTransfersInRows = true,
          accounts = accounts,
          categories = categories,
          transactions = sampleTransactions(),
        )
      val exporter = ReportFileExporter(context)

      // Share URIs via FileProvider
      val (csvShareUri, csvShareBytes) = exporter.prepareCsvShareUri(snapshot).getOrThrow()
      assertEquals("content", csvShareUri.scheme)
      assertEquals("${context.packageName}.fileprovider", csvShareUri.authority)
      assertTrue(csvShareBytes > 0L)

      val (pdfShareUri, pdfShareBytes) = exporter.preparePdfShareUri(snapshot).getOrThrow()
      assertEquals("content", pdfShareUri.scheme)
      assertEquals("${context.packageName}.fileprovider", pdfShareUri.authority)
      assertTrue(pdfShareBytes > 0L)

      val cachedCsv = File(context.cacheDir, "reports/birr_tracker_2025-03.csv")
      val cachedPdf = File(context.cacheDir, "reports/birr_tracker_2025-03.pdf")
      assertTrue(cachedCsv.exists())
      assertTrue(cachedPdf.exists())
      assertTrue(cachedCsv.readText(Charsets.UTF_8).startsWith("\uFEFF"))
      assertEquals("%PDF-", cachedPdf.readBytes().copyOfRange(0, 5).toString(Charsets.US_ASCII))

      // SAF output stream write simulation
      val outCsv = File(context.cacheDir, "saf_test.csv")
      val outPdf = File(context.cacheDir, "saf_test.pdf")
      exporter.writeCsvToUri(snapshot, Uri.fromFile(outCsv)).getOrThrow()
      exporter.writePdfToUri(snapshot, Uri.fromFile(outPdf)).getOrThrow()
      assertTrue(outCsv.readText(Charsets.UTF_8).contains("Kaldi's"))
      assertEquals("%PDF-", outPdf.readBytes().copyOfRange(0, 5).toString(Charsets.US_ASCII))
    }

  @Test
  fun `snapshot builder produces daily, weekly, and monthly period breakdown buckets`() {
    val txs = sampleTransactions()
    val dailySnap =
      ReportSnapshotBuilder.build(
        selectedMonth = YearMonth.of(2025, 3),
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
        groupingPeriod = com.example.domain.report.ReportGroupingPeriod.DAILY,
      )
    assertEquals(2, dailySnap.periodBreakdown.size)

    val weeklySnap =
      ReportSnapshotBuilder.build(
        selectedMonth = null,
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
        groupingPeriod = com.example.domain.report.ReportGroupingPeriod.WEEKLY,
      )
    assertTrue(weeklySnap.periodBreakdown.size >= 2)

    val monthlySnap =
      ReportSnapshotBuilder.build(
        selectedMonth = null,
        includeOwnTransfersInRows = true,
        accounts = accounts,
        categories = categories,
        transactions = txs,
        groupingPeriod = com.example.domain.report.ReportGroupingPeriod.MONTHLY,
      )
    assertEquals(2, monthlySnap.periodBreakdown.size)
  }
}
