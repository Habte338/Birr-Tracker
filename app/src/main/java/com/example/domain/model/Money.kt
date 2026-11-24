package com.example.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact monetary helpers built strictly on [BigDecimal] (never Double/Float).
 */
object Money {
  const val DEFAULT_CURRENCY = "ETB"
  val ZERO: BigDecimal = BigDecimal("0.00")
  val BALANCE_TOLERANCE: BigDecimal = BigDecimal("0.05")

  private val amountNumberRegex = Regex("""[-+]?\d[\d,]*(\.\d+)?""")

  fun normalizeScale(value: BigDecimal): BigDecimal =
    value.setScale(2, RoundingMode.HALF_UP)

  fun parseEtb(raw: String?): BigDecimal? {
    if (raw.isNullOrBlank()) return null
    val normalized =
      raw
        .trim()
        .removePrefix("ETB")
        .removePrefix("etb")
        .trim()
        .trimEnd('.', ',')
    val match = amountNumberRegex.matchEntire(normalized) ?: return null
    val cleaned = match.value.replace(",", "")
    return cleaned.toBigDecimalOrNull()?.let { parsed ->
      if (parsed.scale() < 2) parsed.setScale(2, RoundingMode.UNNECESSARY) else parsed
    }
  }

  fun formatEtb(
    amount: BigDecimal,
    currency: String = DEFAULT_CURRENCY,
    includeSign: Boolean = false,
  ): String {
    val symbols = DecimalFormatSymbols(Locale.US)
    val formatter = DecimalFormat("#,##0.00", symbols)
    val prefix =
      when {
        includeSign && amount > BigDecimal.ZERO -> "+"
        else -> ""
      }
    return "$prefix$currency ${formatter.format(amount)}"
  }

  fun formatDisplayEtb(
    amount: BigDecimal,
    masked: Boolean,
    currency: String = DEFAULT_CURRENCY,
    includeSign: Boolean = false,
  ): String {
    if (!masked) return formatEtb(amount, currency, includeSign)
    val prefix =
      when {
        !includeSign -> ""
        amount >= BigDecimal.ZERO -> "+"
        else -> "-"
      }
    return "$prefix$currency ••••••"
  }

  fun sum(values: Iterable<BigDecimal>): BigDecimal =
    values.fold(ZERO) { acc, item -> acc + item }

  fun approximatelyEqual(
    a: BigDecimal,
    b: BigDecimal,
    tolerance: BigDecimal = BALANCE_TOLERANCE,
  ): Boolean = (a - b).abs() <= tolerance
}
