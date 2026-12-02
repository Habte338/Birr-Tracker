package com.example.domain.model

import com.example.core.security.BirrNumberFormat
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
  const val CURRENCY_USD = "USD"
  const val CURRENCY_EUR = "EUR"
  const val CURRENCY_GBP = "GBP"

  val SUPPORTED_CURRENCIES: List<String> = listOf(DEFAULT_CURRENCY, CURRENCY_USD, CURRENCY_EUR, CURRENCY_GBP)
  val ZERO: BigDecimal = BigDecimal("0.00")
  val BALANCE_TOLERANCE: BigDecimal = BigDecimal("0.05")
  val DEFAULT_USD_RATE_ETB: BigDecimal = BigDecimal("125.00")

  @Volatile var activeNumberFormat: BirrNumberFormat = BirrNumberFormat.STANDARD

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
        .removePrefix("USD")
        .removePrefix("usd")
        .removePrefix("EUR")
        .removePrefix("GBP")
        .removePrefix("$")
        .trim()
        .trimEnd('.', ',')
    val match = amountNumberRegex.matchEntire(normalized) ?: return null
    val cleaned = match.value.replace(",", "")
    return cleaned.toBigDecimalOrNull()?.let { parsed ->
      if (parsed.scale() < 2) parsed.setScale(2, RoundingMode.UNNECESSARY) else parsed
    }
  }

  fun toEtbEquivalent(
    amount: BigDecimal,
    currency: String,
    customRateToEtb: BigDecimal? = null,
    defaultUsdRateToEtb: BigDecimal = DEFAULT_USD_RATE_ETB,
  ): BigDecimal {
    val cleanCurrency = currency.trim().uppercase(Locale.US)
    if (cleanCurrency == DEFAULT_CURRENCY || cleanCurrency.isEmpty()) {
      return normalizeScale(amount)
    }
    val rate =
      customRateToEtb?.takeIf { it > BigDecimal.ZERO }
        ?: when (cleanCurrency) {
          CURRENCY_USD -> defaultUsdRateToEtb
          CURRENCY_EUR -> defaultUsdRateToEtb.multiply(BigDecimal("1.08"))
          CURRENCY_GBP -> defaultUsdRateToEtb.multiply(BigDecimal("1.26"))
          else -> BigDecimal.ONE
        }
    return normalizeScale(amount.multiply(rate))
  }

  private val standardFormatter: ThreadLocal<DecimalFormat> =
    ThreadLocal.withInitial {
      DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).apply {
        roundingMode = RoundingMode.HALF_UP
      }
    }

  private val spaceFormatter: ThreadLocal<DecimalFormat> =
    ThreadLocal.withInitial {
      DecimalFormat(
          "#,##0.00",
          DecimalFormatSymbols(Locale.US).apply { groupingSeparator = ' ' },
        )
        .apply { roundingMode = RoundingMode.HALF_UP }
    }

  private val compactFormatter: ThreadLocal<DecimalFormat> =
    ThreadLocal.withInitial {
      DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US)).apply {
        roundingMode = RoundingMode.HALF_UP
      }
    }

  private fun cachedFormatter(numberFormat: BirrNumberFormat): DecimalFormat =
    when (numberFormat) {
      BirrNumberFormat.COMPACT_WHOLE -> compactFormatter.get()!!
      BirrNumberFormat.SPACE_GROUPED -> spaceFormatter.get()!!
      BirrNumberFormat.STANDARD -> standardFormatter.get()!!
    }

  fun formatEtb(
    amount: BigDecimal,
    currency: String = DEFAULT_CURRENCY,
    includeSign: Boolean = false,
    numberFormat: BirrNumberFormat = activeNumberFormat,
  ): String {
    val valueToFormat =
      if (numberFormat == BirrNumberFormat.COMPACT_WHOLE) {
        amount.setScale(0, RoundingMode.HALF_UP)
      } else {
        amount
      }
    val formatter = cachedFormatter(numberFormat)
    val prefix =
      when {
        includeSign && amount > BigDecimal.ZERO -> "+"
        else -> ""
      }
    return "$prefix$currency ${formatter.format(valueToFormat)}"
  }

  fun formatDisplayEtb(
    amount: BigDecimal,
    masked: Boolean,
    currency: String = DEFAULT_CURRENCY,
    includeSign: Boolean = false,
    numberFormat: BirrNumberFormat = activeNumberFormat,
  ): String {
    if (!masked) return formatEtb(amount, currency, includeSign, numberFormat)
    val prefix =
      when {
        !includeSign -> ""
        amount >= BigDecimal.ZERO -> "+"
        else -> "-"
      }
    return "$prefix$currency ••••••"
  }

  fun formatDisplayEtbDouble(
    amount: Double,
    masked: Boolean,
    currency: String = DEFAULT_CURRENCY,
    includeSign: Boolean = false,
    numberFormat: BirrNumberFormat = activeNumberFormat,
  ): String {
    if (masked) {
      val prefix =
        when {
          !includeSign -> ""
          amount >= 0.0 -> "+"
          else -> "-"
        }
      return "$prefix$currency ••••••"
    }
    val formatter = cachedFormatter(numberFormat)
    val prefix =
      when {
        includeSign && amount > 0.0 -> "+"
        else -> ""
      }
    return "$prefix$currency ${formatter.format(amount)}"
  }

  fun sum(values: Iterable<BigDecimal>): BigDecimal =
    values.fold(ZERO) { acc, item -> acc + item }

  fun approximatelyEqual(
    a: BigDecimal,
    b: BigDecimal,
    tolerance: BigDecimal = BALANCE_TOLERANCE,
  ): Boolean = (a - b).abs() <= tolerance
}
