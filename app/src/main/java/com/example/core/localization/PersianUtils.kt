package com.example.core.localization

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class NumeralStyle {
  PERSIAN,
  LATIN,
}

enum class CalendarPreference {
  SHAMSI,
  GREGORIAN,
}

object PersianUtils {

  private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

  private val shamsiMonths =
    arrayOf(
      "فروردین",
      "اردیبهشت",
      "خرداد",
      "تیر",
      "مرداد",
      "شهریور",
      "مهر",
      "آبان",
      "آذر",
      "دی",
      "بهمن",
      "اسفند",
    )

  private val gregorianPersianMonths =
    arrayOf(
      "ژانویه",
      "فوریه",
      "مارس",
      "آوریل",
      "مه",
      "ژوئن",
      "ژوئیه",
      "اوت",
      "سپتامبر",
      "اکتبر",
      "نوامبر",
      "دسامبر",
    )

  fun formatDigits(text: String, style: NumeralStyle = NumeralStyle.PERSIAN): String {
    if (style == NumeralStyle.LATIN) return toLatinDigits(text)
    val sb = StringBuilder(text.length)
    for (ch in text) {
      if (ch in '0'..'9') {
        sb.append(persianDigits[ch - '0'])
      } else {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun toLatinDigits(text: String): String {
    val sb = StringBuilder(text.length)
    for (ch in text) {
      when (ch) {
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        '٫' -> sb.append('.')
        '٬' -> sb.append(',')
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun parseLocalizedDouble(raw: String): Double? {
    val normalized = toLatinDigits(raw).trim().replace(",", "").replace(" ", "")
    if (normalized.isEmpty()) return null
    val parsed = normalized.toDoubleOrNull() ?: return null
    return parsed.takeIf { it.isFinite() }
  }

  fun parseLocalizedInt(raw: String): Int? {
    val normalized = toLatinDigits(raw).trim().replace(",", "").replace(" ", "")
    if (normalized.isEmpty()) return null
    return normalized.toIntOrNull()
  }

  fun isValidOptionalDouble(raw: String): Boolean = raw.isBlank() || parseLocalizedDouble(raw) != null

  fun isValidOptionalPositiveDouble(raw: String): Boolean {
    if (raw.isBlank()) return true
    val v = parseLocalizedDouble(raw) ?: return false
    return v > 0.0
  }

  fun isValidOptionalInt(raw: String): Boolean = raw.isBlank() || parseLocalizedInt(raw) != null

  fun formatInt(value: Int, style: NumeralStyle = NumeralStyle.PERSIAN): String {
    return formatDigits(value.toString(), style)
  }

  fun formatNumber(
    value: Double,
    decimals: Int = 2,
    style: NumeralStyle = NumeralStyle.PERSIAN,
    grouping: Boolean = true,
  ): String {
    if (value.isNaN() || value.isInfinite()) return "—"
    val symbols = DecimalFormatSymbols(Locale.US)
    val pattern = buildString {
      append(if (grouping) "#,##0" else "0")
      if (decimals > 0) {
        append(".")
        repeat(decimals) { append("#") }
      }
    }
    val df = DecimalFormat(pattern, symbols)
    val formatted = df.format(if (abs(value) < 1e-9) 0.0 else value)
    return formatDigits(formatted, style)
  }

  fun formatMoney(
    amount: Double,
    currency: String,
    decimals: Int = 2,
    style: NumeralStyle = NumeralStyle.PERSIAN,
    signed: Boolean = false,
  ): String {
    if (amount.isNaN() || amount.isInfinite()) return "—"
    val absStr = formatNumber(abs(amount), decimals, style, grouping = true)
    val sign =
      when {
        amount < -1e-9 -> "-"
        signed && amount > 1e-9 -> "+"
        else -> ""
      }
    val currLabel = currencyLabel(currency)
    return if (sign.isEmpty()) "$absStr $currLabel" else "$sign$absStr $currLabel"
  }

  fun formatPercent(
    value: Double,
    decimals: Int = 1,
    style: NumeralStyle = NumeralStyle.PERSIAN,
  ): String {
    return "${formatNumber(value, decimals, style, grouping = false)}٪"
  }

  fun currencyLabel(code: String): String =
    when (code.uppercase(Locale.US)) {
      "USDT" -> "تتر (USDT)"
      "USD" -> "دلار"
      "EUR" -> "یورو"
      "IRT" -> "تومان"
      "IRR" -> "ریال"
      else -> code
    }

  data class JalaliDate(val year: Int, val month: Int, val day: Int)

  /** Standard Kazem/Borkowski Gregorian -> Jalali conversion algorithm. */
  fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
    val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days =
      355666 +
        365 * gy +
        ((gy2 + 3) / 4) -
        ((gy2 + 99) / 100) +
        ((gy2 + 399) / 400) +
        gd +
        gdm[gm - 1]
    var jy = -1595 + 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      jy += (days - 1) / 365
      days = (days - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (days < 186) {
      jm = 1 + days / 31
      jd = 1 + (days % 31)
    } else {
      jm = 7 + (days - 186) / 30
      jd = 1 + ((days - 186) % 30)
    }
    return JalaliDate(jy, jm, jd)
  }

  fun formatDate(
    epochMillis: Long,
    calendarPref: CalendarPreference = CalendarPreference.SHAMSI,
    numeralStyle: NumeralStyle = NumeralStyle.PERSIAN,
    includeTime: Boolean = false,
  ): String {
    val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = epochMillis }
    val gy = cal.get(Calendar.YEAR)
    val gm = cal.get(Calendar.MONTH) + 1
    val gd = cal.get(Calendar.DAY_OF_MONTH)
    val hh = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val mm = cal.get(Calendar.MINUTE).toString().padStart(2, '0')

    val datePart =
      if (calendarPref == CalendarPreference.SHAMSI) {
        val j = gregorianToJalali(gy, gm, gd)
        val monthName = shamsiMonths.getOrElse(j.month - 1) { "" }
        "${j.day} $monthName ${j.year}"
      } else {
        val monthName = gregorianPersianMonths.getOrElse(gm - 1) { "" }
        "$gd $monthName $gy"
      }

    val full = if (includeTime) "$datePart • $hh:$mm" else datePart
    return formatDigits(full, numeralStyle)
  }

  fun formatShortDate(
    epochMillis: Long,
    calendarPref: CalendarPreference = CalendarPreference.SHAMSI,
    numeralStyle: NumeralStyle = NumeralStyle.PERSIAN,
  ): String {
    val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = epochMillis }
    val gy = cal.get(Calendar.YEAR)
    val gm = cal.get(Calendar.MONTH) + 1
    val gd = cal.get(Calendar.DAY_OF_MONTH)
    val raw =
      if (calendarPref == CalendarPreference.SHAMSI) {
        val j = gregorianToJalali(gy, gm, gd)
        "${j.year}/${j.month.toString().padStart(2, '0')}/${j.day.toString().padStart(2, '0')}"
      } else {
        "$gy/${gm.toString().padStart(2, '0')}/${gd.toString().padStart(2, '0')}"
      }
    return formatDigits(raw, numeralStyle)
  }

  fun formatRelativeTime(epochMillis: Long, numeralStyle: NumeralStyle = NumeralStyle.PERSIAN): String {
    val diffSec = ((System.currentTimeMillis() - epochMillis) / 1000L).coerceAtLeast(0L)
    val text =
      when {
        diffSec < 60 -> "لحظاتی پیش"
        diffSec < 3600 -> "${diffSec / 60} دقیقه پیش"
        diffSec < 86400 -> "${diffSec / 3600} ساعت پیش"
        diffSec < 604800 -> "${diffSec / 86400} روز پیش"
        else -> formatShortDate(epochMillis, CalendarPreference.SHAMSI, numeralStyle)
      }
    return formatDigits(text, numeralStyle)
  }

  fun formatDurationSeconds(seconds: Long, numeralStyle: NumeralStyle = NumeralStyle.PERSIAN): String {
    val s = seconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    val raw =
      if (h > 0) {
        "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
      } else {
        "${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
      }
    return formatDigits(raw, numeralStyle)
  }

  /** Canonical local calendar date key (YYYY-MM-DD) in the given timeZone. */
  fun formatLocalDateKey(
    epochMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
    val y = cal.get(Calendar.YEAR)
    val m = cal.get(Calendar.MONTH) + 1
    val d = cal.get(Calendar.DAY_OF_MONTH)
    return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
  }

  fun todayLocalDateKey(
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String = formatLocalDateKey(nowMillis, timeZone)

  fun localDateKeyToEpochNoon(
    dateKey: String,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): Long? {
    val parts = dateKey.split("-")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    val cal =
      Calendar.getInstance(timeZone).apply {
        isLenient = false
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m - 1)
        set(Calendar.DAY_OF_MONTH, d)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    return runCatching { cal.timeInMillis }.getOrNull()
  }

  fun shiftLocalDateKey(
    dateKey: String,
    deltaDays: Int,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String {
    val millis = localDateKeyToEpochNoon(dateKey, timeZone) ?: return dateKey
    val cal =
      Calendar.getInstance(timeZone).apply {
        timeInMillis = millis
        add(Calendar.DAY_OF_MONTH, deltaDays)
      }
    return formatLocalDateKey(cal.timeInMillis, timeZone)
  }

  fun formatLocalDateKeyForDisplay(
    dateKey: String,
    calendarPref: CalendarPreference = CalendarPreference.SHAMSI,
    numeralStyle: NumeralStyle = NumeralStyle.PERSIAN,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): String {
    val millis = localDateKeyToEpochNoon(dateKey, timeZone) ?: return formatDigits(dateKey, numeralStyle)
    return formatDate(millis, calendarPref, numeralStyle, includeTime = false)
  }
}
