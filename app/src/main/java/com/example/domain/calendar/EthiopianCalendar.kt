package com.example.domain.calendar

import com.example.domain.model.CalendarMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class EthiopianDate(
  val year: Int,
  val month: Int, // 1..13 (13 = Pagume)
  val day: Int,   // 1..30 (1..5/6 in Pagume)
) {
  val monthKey: String
    get() = String.format(Locale.US, "%04d-%02d", year, month)

  fun monthName(amharic: Boolean): String {
    val idx = (month - 1).coerceIn(0, 12)
    return if (amharic) AMHARIC_MONTHS[idx] else ENGLISH_MONTHS[idx]
  }

  fun formatShort(amharic: Boolean = false): String =
    "${monthName(amharic)} $day, $year"

  fun formatMonthYear(amharic: Boolean = false): String =
    "${monthName(amharic)} $year"

  companion object {
    val ENGLISH_MONTHS =
      listOf(
        "Meskerem",
        "Tikimt",
        "Hidar",
        "Tahsas",
        "Tir",
        "Yekatit",
        "Megabit",
        "Miazia",
        "Ginbot",
        "Sene",
        "Hamle",
        "Nehase",
        "Pagume",
      )

    val AMHARIC_MONTHS =
      listOf(
        "መስከረም",
        "ጥቅምት",
        "ኅዳር",
        "ታኅሣሥ",
        "ጥር",
        "የካቲት",
        "መጋቢት",
        "ሚያዝያ",
        "ግንቦት",
        "ሰኔ",
        "ሐምሌ",
        "ነሐሴ",
        "ጳጉሜ",
      )
  }
}

/**
 * Pure-Kotlin Julian Day Number (JDN) conversion between Gregorian dates and the Ethiopian
 * (Ge'ez) 13-month calendar, respecting leap years (`year % 4 == 3` in Ethiopian reckoning).
 */
object EthiopianCalendar {
  private const val ETHIOPIC_EPOCH_JDN = 1_723_856L
  private val addisZone: ZoneId = ZoneId.of("Africa/Addis_Ababa")

  private val gregorianShortFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)
  private val gregorianMonthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
  private val gregorianDayTimeFmt = DateTimeFormatter.ofPattern("dd MMM · HH:mm", Locale.US)

  fun isEthiopianLeapYear(ethiopianYear: Int): Boolean =
    Math.floorMod(ethiopianYear, 4) == 3

  fun daysInEthiopianMonth(year: Int, month: Int): Int =
    when (month) {
      in 1..12 -> 30
      13 -> if (isEthiopianLeapYear(year)) 6 else 5
      else -> 30
    }

  fun toEthiopian(date: LocalDate): EthiopianDate {
    val jdn = gregorianToJdn(date.year, date.monthValue, date.dayOfMonth)
    return jdnToEthiopian(jdn)
  }

  fun toEthiopian(timestampMillis: Long): EthiopianDate =
    toEthiopian(Instant.ofEpochMilli(timestampMillis).atZone(addisZone).toLocalDate())

  fun toGregorian(eth: EthiopianDate): LocalDate {
    val jdn = ethiopianToJdn(eth.year, eth.month, eth.day)
    return jdnToGregorian(jdn)
  }

  fun formatDate(
    timestampMillis: Long,
    mode: CalendarMode,
    amharic: Boolean = false,
  ): String {
    val dt = Instant.ofEpochMilli(timestampMillis).atZone(addisZone)
    val greg = dt.toLocalDate().format(gregorianShortFmt)
    val eth = toEthiopian(dt.toLocalDate()).formatShort(amharic)
    return when (mode) {
      CalendarMode.GREGORIAN -> greg
      CalendarMode.ETHIOPIAN -> "$eth (${if (amharic) "ዓ.ም." else "E.C."})"
      CalendarMode.BOTH -> "$eth · $greg"
    }
  }

  fun formatDateWithTime(
    timestampMillis: Long,
    mode: CalendarMode,
    amharic: Boolean = false,
  ): String {
    val dt = Instant.ofEpochMilli(timestampMillis).atZone(addisZone)
    val gregTime = dt.format(gregorianDayTimeFmt)
    val timeOnly = String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)
    val eth = toEthiopian(dt.toLocalDate()).formatShort(amharic)
    return when (mode) {
      CalendarMode.GREGORIAN -> gregTime
      CalendarMode.ETHIOPIAN -> "$eth · $timeOnly"
      CalendarMode.BOTH -> "$eth ($gregTime)"
    }
  }

  fun formatMonthHeader(
    yearMonth: YearMonth,
    mode: CalendarMode,
    amharic: Boolean = false,
  ): String {
    val gregLabel = yearMonth.format(gregorianMonthFmt)
    val midEth = toEthiopian(yearMonth.atDay(15))
    val ethLabel = "${midEth.formatMonthYear(amharic)} ${if (amharic) "ዓ.ም." else "E.C."}"
    return when (mode) {
      CalendarMode.GREGORIAN -> gregLabel
      CalendarMode.ETHIOPIAN -> ethLabel
      CalendarMode.BOTH -> "$gregLabel · $ethLabel"
    }
  }

  fun ethiopianMonthGroupKey(timestampMillis: Long): Pair<String, Int> {
    val eth = toEthiopian(timestampMillis)
    val sortKey = eth.year * 13 + eth.month
    return eth.monthKey to sortKey
  }

  internal fun gregorianToJdn(year: Int, month: Int, day: Int): Long {
    val a = (14 - month) / 12
    val y = year + 4800 - a
    val m = month + 12 * a - 3
    return day + (153 * m + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32045
  }

  internal fun jdnToGregorian(jdn: Long): LocalDate {
    val a = jdn + 32044
    val b = (4 * a + 3) / 146097
    val c = a - (146097 * b) / 4
    val d = (4 * c + 3) / 1461
    val e = c - (1461 * d) / 4
    val m = (5 * e + 2) / 153
    val day = (e - (153 * m + 2) / 5 + 1).toInt()
    val month = (m + 3 - 12 * (m / 10)).toInt()
    val year = (100 * b + d - 4800 + (m / 10)).toInt()
    return LocalDate.of(year, month, day)
  }

  internal fun ethiopianToJdn(year: Int, month: Int, day: Int): Long {
    return ETHIOPIC_EPOCH_JDN + 365L * (year - 1) + (year / 4).toLong() + 30L * (month - 1) + day
  }

  internal fun jdnToEthiopian(jdn: Long): EthiopianDate {
    val r = Math.floorMod(jdn - ETHIOPIC_EPOCH_JDN, 1461L)
    val n = Math.floorMod(r, 365L) + 365L * (r / 1460L)
    val year = (4L * ((jdn - ETHIOPIC_EPOCH_JDN) / 1461L) + (r / 365L) - (r / 1460L)).toInt() + 1
    val month = (n / 30L).toInt() + 1
    val day = (Math.floorMod(n, 30L)).toInt() + 1
    return EthiopianDate(year = year, month = month.coerceIn(1, 13), day = day.coerceIn(1, 30))
  }
}
