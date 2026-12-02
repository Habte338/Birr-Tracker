package com.example.data.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.model.Money
import com.example.domain.report.FinancialReportSnapshot
import com.example.domain.report.ReportCsvFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReportPdfRenderer {

  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 36f
  private const val BOTTOM_LIMIT = 790f

  fun renderPdf(snapshot: FinancialReportSnapshot): ByteArray {
    val nativeBytes = runCatching { renderWithAndroidPdfDocument(snapshot) }.getOrNull()
    if (nativeBytes != null && nativeBytes.size >= 5) {
      return nativeBytes
    }
    return renderPureKotlinPdf(snapshot)
  }

  private fun renderWithAndroidPdfDocument(snapshot: FinancialReportSnapshot): ByteArray {
    val document = PdfDocument()
    try {
      val headerBgPaint = Paint().apply { color = Color.rgb(15, 92, 70) }
      val cardBgPaint = Paint().apply { color = Color.rgb(241, 246, 243) }
      val altRowPaint = Paint().apply { color = Color.rgb(248, 250, 249) }
      val dividerPaint =
        Paint().apply {
          color = Color.rgb(205, 215, 210)
          strokeWidth = 0.8f
        }
      val titlePaint =
        Paint().apply {
          color = Color.WHITE
          textSize = 18f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          isAntiAlias = true
        }
      val subtitlePaint =
        Paint().apply {
          color = Color.rgb(215, 242, 232)
          textSize = 10f
          isAntiAlias = true
        }
      val sectionPaint =
        Paint().apply {
          color = Color.rgb(15, 92, 70)
          textSize = 12f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          isAntiAlias = true
        }
      val labelPaint =
        Paint().apply {
          color = Color.rgb(75, 89, 83)
          textSize = 9.5f
          isAntiAlias = true
        }
      val bodyPaint =
        Paint().apply {
          color = Color.rgb(20, 29, 26)
          textSize = 9.5f
          isAntiAlias = true
        }
      val boldBodyPaint =
        Paint().apply {
          color = Color.rgb(20, 29, 26)
          textSize = 9.5f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          isAntiAlias = true
        }
      val incomePaint =
        Paint().apply {
          color = Color.rgb(21, 128, 61)
          textSize = 10.5f
          typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
          isAntiAlias = true
        }
      val expensePaint =
        Paint().apply {
          color = Color.rgb(185, 28, 28)
          textSize = 10.5f
          typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
          isAntiAlias = true
        }
      val monoPaint =
        Paint().apply {
          color = Color.rgb(20, 29, 26)
          textSize = 9f
          typeface = Typeface.MONOSPACE
          isAntiAlias = true
        }

      var pageNumber = 1
      var page =
        document.startPage(
          PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
      var canvas = page.canvas

      // Header Banner
      canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, headerBgPaint)
      canvas.drawText("Birr Tracker · Financial Statement", MARGIN, 32f, titlePaint)
      canvas.drawText(
        truncateText("Scope: ${snapshot.activeFilterSummary}  |  Generated: ${snapshot.generatedAtLabel}", 92),
        MARGIN,
        54f,
        subtitlePaint,
      )

      var y = 94f

      // Summary Box
      canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 98f, cardBgPaint)
      canvas.drawText("Executive & Tax Summary", MARGIN + 12f, y + 18f, sectionPaint)

      val col1 = MARGIN + 12f
      val col2 = MARGIN + 190f
      val col3 = MARGIN + 365f

      canvas.drawText("Total Income", col1, y + 36f, labelPaint)
      canvas.drawText("+${Money.formatEtb(snapshot.summary.totalIncome)}", col1, y + 50f, incomePaint)

      canvas.drawText("Total Expense (incl. fees)", col2, y + 36f, labelPaint)
      canvas.drawText(
        "-${Money.formatEtb(snapshot.summary.totalExpense)}",
        col2,
        y + 50f,
        expensePaint,
      )

      canvas.drawText("Net Cashflow", col3, y + 36f, labelPaint)
      val netPaint = if (snapshot.summary.netCashflow >= Money.ZERO) incomePaint else expensePaint
      canvas.drawText(
        Money.formatEtb(snapshot.summary.netCashflow, includeSign = true),
        col3,
        y + 50f,
        netPaint,
      )

      canvas.drawText(
        "Fees: ${Money.formatEtb(snapshot.taxSummary.serviceFeesTotal)} | 15% VAT: ${Money.formatEtb(snapshot.taxSummary.vatPaidTotal)} | Deductible/Tax-Tagged (${snapshot.taxSummary.deductibleCount}): ${Money.formatEtb(snapshot.taxSummary.deductibleOrTaxTaggedExpense)}",
        col1,
        y + 68f,
        labelPaint,
      )
      canvas.drawText(
        "Excluded Own Transfers: ${Money.formatEtb(snapshot.summary.excludedTransferTotal)}   |   Counted Entries: ${snapshot.summary.includedCount}",
        col1,
        y + 84f,
        labelPaint,
      )
      y += 116f

      // Account Balances
      if (snapshot.accounts.isNotEmpty()) {
        canvas.drawText("Accounts Snapshot", MARGIN, y, sectionPaint)
        y += 14f
        for (acc in snapshot.accounts.take(6)) {
          val label =
            if (acc.maskedNumber != null) "${acc.displayName} (${acc.maskedNumber})"
            else acc.displayName
          val balanceText = acc.currentBalance?.let { Money.formatEtb(it) } ?: "Balance pending"
          canvas.drawText(truncateText(label, 42), MARGIN, y, bodyPaint)
          canvas.drawText(balanceText, PAGE_WIDTH - MARGIN - 130f, y, monoPaint)
          y += 13f
        }
        y += 8f
      }

      // Category Breakdown
      if (snapshot.categoryBreakdown.isNotEmpty()) {
        canvas.drawText("Expense Breakdown by Category", MARGIN, y, sectionPaint)
        y += 14f
        for (slice in snapshot.categoryBreakdown.take(8)) {
          canvas.drawText(
            "${slice.categoryName} (${slice.transactionCount} tx)",
            MARGIN,
            y,
            bodyPaint,
          )
          canvas.drawText(
            "${Money.formatEtb(slice.amount)} (${slice.percentOfTotal}%)",
            PAGE_WIDTH - MARGIN - 160f,
            y,
            monoPaint,
          )
          y += 13f
        }
        y += 10f
      }

      // Transaction Ledger Table Header helper
      fun drawLedgerTableHeader() {
        canvas.drawText("Transaction Ledger (${snapshot.rows.size} rows)", MARGIN, y, sectionPaint)
        y += 14f
        canvas.drawLine(MARGIN, y - 9f, PAGE_WIDTH - MARGIN, y - 9f, dividerPaint)
        canvas.drawText("Date", MARGIN, y, boldBodyPaint)
        canvas.drawText("Counterparty / Category", MARGIN + 66f, y, boldBodyPaint)
        canvas.drawText("Account", MARGIN + 265f, y, boldBodyPaint)
        canvas.drawText("Type", MARGIN + 355f, y, boldBodyPaint)
        canvas.drawText("Amount (ETB)", PAGE_WIDTH - MARGIN - 96f, y, boldBodyPaint)
        y += 6f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
        y += 12f
      }

      fun finishCurrentAndStartNewPage() {
        canvas.drawText(
          "Birr Tracker · Page $pageNumber",
          MARGIN,
          PAGE_HEIGHT - 20f,
          labelPaint,
        )
        document.finishPage(page)
        pageNumber++
        page =
          document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
          )
        canvas = page.canvas
        y = MARGIN + 8f
        drawLedgerTableHeader()
      }

      if (y > BOTTOM_LIMIT - 48f) {
        canvas.drawText("Birr Tracker · Page $pageNumber", MARGIN, PAGE_HEIGHT - 20f, labelPaint)
        document.finishPage(page)
        pageNumber++
        page =
          document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
          )
        canvas = page.canvas
        y = MARGIN + 8f
      }

      drawLedgerTableHeader()

      if (snapshot.rows.isEmpty()) {
        canvas.drawText("No transactions recorded for this period.", MARGIN, y, labelPaint)
      } else {
        snapshot.rows.forEachIndexed { idx, row ->
          if (y > BOTTOM_LIMIT) {
            finishCurrentAndStartNewPage()
          }
          if (idx % 2 == 1) {
            canvas.drawRect(MARGIN, y - 10f, PAGE_WIDTH - MARGIN, y + 5f, altRowPaint)
          }
          canvas.drawText(row.dateIso, MARGIN, y, bodyPaint)
          val detail = truncateText("${row.counterpartyOrBiller} (${row.categoryName})", 34)
          canvas.drawText(detail, MARGIN + 66f, y, bodyPaint)
          canvas.drawText(truncateText(row.accountName, 14), MARGIN + 265f, y, bodyPaint)
          val typeShort =
            when {
              row.isExcludedOwnTransfer -> "OWN_XFER"
              row.type == "TRANSFER_OUT" -> "OUT"
              row.type == "TRANSFER_IN" -> "IN"
              else -> row.type
            }
          canvas.drawText(typeShort, MARGIN + 355f, y, bodyPaint)
          val amountDisplay =
            if (row.type == "INCOME" || row.type == "TRANSFER_IN") "+${row.amount.toPlainString()}"
            else row.totalDebited.toPlainString()
          canvas.drawText(amountDisplay, PAGE_WIDTH - MARGIN - 96f, y, monoPaint)
          y += 15f
        }
      }

      canvas.drawText(
        "Birr Tracker · Page $pageNumber · Offline BigDecimal Report",
        MARGIN,
        PAGE_HEIGHT - 20f,
        labelPaint,
      )
      document.finishPage(page)

      val out = ByteArrayOutputStream()
      document.writeTo(out)
      return out.toByteArray()
    } finally {
      runCatching { document.close() }
    }
  }

  /**
   * Spec-compliant pure-Kotlin PDF 1.4 writer used automatically whenever Android's native
   * Skia PdfDocument is unavailable (for example, under JVM Robolectric tests).
   */
  internal fun renderPureKotlinPdf(snapshot: FinancialReportSnapshot): ByteArray {
    val lines = buildList {
      add("Birr Tracker - Financial & Tax Statement")
      add("Period: ${snapshot.periodLabel} | Generated: ${snapshot.generatedAtLabel} | Currency: ETB")
      add("Filters: ${snapshot.activeFilterSummary}")
      add("----------------------------------------------------------------------")
      add("EXECUTIVE & TAX SUMMARY")
      add("  Total Income: +${Money.formatEtb(snapshot.summary.totalIncome)}")
      add("  Total Expense (incl. fees): -${Money.formatEtb(snapshot.summary.totalExpense)}")
      add("  Deductible / Tax-Tagged (${snapshot.taxSummary.deductibleCount}): ${Money.formatEtb(snapshot.taxSummary.deductibleOrTaxTaggedExpense)}")
      add("  Service Fees: ${Money.formatEtb(snapshot.taxSummary.serviceFeesTotal)} | 15% VAT Paid: ${Money.formatEtb(snapshot.taxSummary.vatPaidTotal)}")
      add("  Net Cashflow: ${Money.formatEtb(snapshot.summary.netCashflow, includeSign = true)}")
      add("  Excluded Own Transfers: ${Money.formatEtb(snapshot.summary.excludedTransferTotal)}")
      add("  Counted Entries: ${snapshot.summary.includedCount}")
      add("")
      if (snapshot.accounts.isNotEmpty()) {
        add("ACCOUNTS SNAPSHOT")
        snapshot.accounts.take(8).forEach { acc ->
          val bal = acc.currentBalance?.let { Money.formatEtb(it) } ?: "Pending"
          add("  ${acc.displayName} : $bal")
        }
        add("")
      }
      if (snapshot.categoryBreakdown.isNotEmpty()) {
        add("EXPENSE BREAKDOWN")
        snapshot.categoryBreakdown.take(10).forEach { slice ->
          add("  ${slice.categoryName} (${slice.transactionCount} tx): ${Money.formatEtb(slice.amount)} (${slice.percentOfTotal}%)")
        }
        add("")
      }
      add("TRANSACTION LEDGER (${snapshot.rows.size} rows)")
      if (snapshot.rows.isEmpty()) {
        add("  No transactions recorded for this period.")
      } else {
        snapshot.rows.forEach { row ->
          val ownTag = if (row.isExcludedOwnTransfer) " [OWN]" else ""
          val amt =
            if (row.type == "INCOME" || row.type == "TRANSFER_IN") "+${row.amount.toPlainString()}"
            else row.totalDebited.toPlainString()
          add("${row.dateIso} | ${truncateText(row.counterpartyOrBiller, 24)} | ${truncateText(row.categoryName, 14)} | $amt ETB$ownTag")
        }
      }
    }

    val linesPerPage = 46
    val pages = lines.chunked(linesPerPage).ifEmpty { listOf(listOf("Empty report")) }

    val objects = mutableListOf<String>()
    // Obj 1: Catalog, Obj 2: Pages (placeholder updated after page ids known), Obj 3: Courier font
    objects.add("<< /Type /Catalog /Pages 2 0 R >>")
    val pageIds = pages.indices.map { idx -> 4 + idx * 2 }
    objects.add("<< /Type /Pages /Kids [${pageIds.joinToString(" ") { "$it 0 R" }}] /Count ${pages.size} >>")
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>")

    pages.forEachIndexed { idx, pageLines ->
      val pageObjId = 4 + idx * 2
      val contentObjId = pageObjId + 1
      val streamContent = buildString {
        append("BT\n/F1 9 Tf\n")
        var yPos = 795
        pageLines.forEach { line ->
          append("1 0 0 1 36 $yPos Tm (${escapePdfLiteral(line)}) Tj\n")
          yPos -= 16
        }
        append("1 0 0 1 36 28 Tm (Birr Tracker - Page ${idx + 1} of ${pages.size}) Tj\n")
        append("ET\n")
      }
      val streamBytes = streamContent.toByteArray(Charsets.ISO_8859_1)
      objects.add(
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjId 0 R >>"
      )
      objects.add("<< /Length ${streamBytes.size} >>\nstream\n${streamContent}endstream")
    }

    val pdf = ByteArrayOutputStream()
    fun writeAscii(s: String) = pdf.write(s.toByteArray(Charsets.ISO_8859_1))

    writeAscii("%PDF-1.4\n")
    val offsets = mutableListOf<Int>()
    objects.forEachIndexed { index, body ->
      offsets.add(pdf.size())
      writeAscii("${index + 1} 0 obj\n$body\nendobj\n")
    }
    val xrefOffset = pdf.size()
    writeAscii("xref\n0 ${objects.size + 1}\n")
    writeAscii("0000000000 65535 f \n")
    offsets.forEach { offset ->
      writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offset))
    }
    writeAscii("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
    return pdf.toByteArray()
  }

  private fun escapePdfLiteral(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      val safe = if (ch.code in 32..126) ch else ' '
      when (safe) {
        '\\' -> sb.append("\\\\")
        '(' -> sb.append("\\(")
        ')' -> sb.append("\\)")
        else -> sb.append(safe)
      }
    }
    return sb.toString()
  }

  private fun truncateText(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.take(maxChars - 1) + "..."
}

@Singleton
class ReportFileExporter @Inject constructor(
  @param:ApplicationContext private val context: Context,
) {

  suspend fun writeCsvToUri(snapshot: FinancialReportSnapshot, uri: Uri): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = ReportCsvFormatter.formatCsv(snapshot).toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.write(bytes)
          stream.flush()
        } ?: throw IllegalStateException("Unable to open destination file for writing.")
        bytes.size.toLong()
      }
    }

  suspend fun writePdfToUri(snapshot: FinancialReportSnapshot, uri: Uri): Result<Long> =
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = ReportPdfRenderer.renderPdf(snapshot)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.write(bytes)
          stream.flush()
        } ?: throw IllegalStateException("Unable to open destination file for writing.")
        bytes.size.toLong()
      }
    }

  suspend fun prepareCsvShareUri(snapshot: FinancialReportSnapshot): Result<Pair<Uri, Long>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = ReportCsvFormatter.formatCsv(snapshot).toByteArray(Charsets.UTF_8)
        writeCacheShareFile("${snapshot.suggestedFileStem}.csv", bytes)
      }
    }

  suspend fun preparePdfShareUri(snapshot: FinancialReportSnapshot): Result<Pair<Uri, Long>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val bytes = ReportPdfRenderer.renderPdf(snapshot)
        writeCacheShareFile("${snapshot.suggestedFileStem}.pdf", bytes)
      }
    }

  private fun writeCacheShareFile(fileName: String, bytes: ByteArray): Pair<Uri, Long> {
    val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
    // Clean stale exported files older than 24h to keep cache lean
    val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
    reportsDir.listFiles()?.forEach { existing ->
      if (existing.lastModified() < cutoff) {
        existing.delete()
      }
    }
    val outFile = File(reportsDir, fileName)
    outFile.writeBytes(bytes)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    return uri to bytes.size.toLong()
  }
}
