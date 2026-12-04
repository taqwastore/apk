package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object BengaliFormatter {

    private val bengaliDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun toBengaliDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(bengaliDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toAsciiDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val idx = bengaliDigits.indexOf(ch)
            if (idx >= 0) {
                sb.append(('0'.code + idx).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseAmount(input: String): Double? {
        val normalized = toAsciiDigits(input).replace(",", "").trim()
        return normalized.toDoubleOrNull()
    }

    fun formatInt(value: Int): String = toBengaliDigits(formatBangladeshiInteger(value.toLong()))

    fun formatLong(value: Long): String = toBengaliDigits(formatBangladeshiInteger(value))

    fun formatTaka(amount: Double, includeSymbol: Boolean = true): String {
        val negative = amount < 0
        val absVal = abs(amount)
        val whole = absVal.toLong()
        val fraction = ((absVal - whole) * 100.0).roundToLong()
        val formattedWhole = formatBangladeshiInteger(whole)
        val raw = if (fraction > 0L) {
            val fracStr = fraction.toString().padStart(2, '0').trimEnd('0')
            "$formattedWhole.$fracStr"
        } else {
            formattedWhole
        }
        val bn = toBengaliDigits(raw)
        val prefix = if (negative) "-" else ""
        return if (includeSymbol) "${prefix}৳ $bn" else "$prefix$bn"
    }

    fun formatTakaPlain(amount: Double): String {
        val absVal = abs(amount)
        val whole = absVal.toLong()
        val fraction = ((absVal - whole) * 100.0).roundToLong()
        val formattedWhole = formatBangladeshiInteger(whole)
        val raw = if (fraction > 0L) {
            val fracStr = fraction.toString().padStart(2, '0').trimEnd('0')
            "$formattedWhole.$fracStr"
        } else {
            formattedWhole
        }
        return toBengaliDigits(if (amount < 0) "-$raw" else raw)
    }

    private fun formatBangladeshiInteger(value: Long): String {
        val s = abs(value).toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        val remaining = s.dropLast(3)
        val groups = mutableListOf<String>()
        var idx = remaining.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            groups.add(0, remaining.substring(start, idx))
            idx = start
        }
        return groups.joinToString(",") + "," + lastThree
    }

    private val bnMonths = arrayOf(
        "জানু", "ফেব্রু", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টে", "অক্টো", "নভে", "ডিসে"
    )

    fun formatDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "কখনো হয়নি"
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = bnMonths[cal.get(Calendar.MONTH)]
        val year = cal.get(Calendar.YEAR)
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val period = when (hour24) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..18 -> "বিকেল"
            in 19..20 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val timePart = "$period ${toBengaliDigits(hour12.toString())}:${toBengaliDigits(minute.toString().padStart(2, '0'))}"
        return "${toBengaliDigits(day.toString())} $month ${toBengaliDigits(year.toString())}, $timePart"
    }

    fun formatDateOnly(epochMillis: Long): String {
        if (epochMillis <= 0L) return "-"
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = bnMonths[cal.get(Calendar.MONTH)]
        val year = cal.get(Calendar.YEAR)
        return "${toBengaliDigits(day.toString())} $month ${toBengaliDigits(year.toString())}"
    }

    fun formatShortDay(epochMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = bnMonths[cal.get(Calendar.MONTH)]
        return "${toBengaliDigits(day.toString())} $month"
    }

    fun formatRelativeDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "কখনো হয়নি"
        val todayStart = startOfDayMillis(System.currentTimeMillis())
        val yesterdayStart = todayStart - 86_400_000L
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val period = when (hour24) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..18 -> "বিকেল"
            in 19..20 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val timeStr = "$period ${toBengaliDigits(hour12.toString())}:${toBengaliDigits(minute.toString().padStart(2, '0'))}"
        return when {
            epochMillis >= todayStart -> "আজ, $timeStr"
            epochMillis >= yesterdayStart -> "গতকাল, $timeStr"
            else -> formatDateTime(epochMillis)
        }
    }

    fun startOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun normalizeBdPhoneForWhatsApp(rawPhone: String): String {
        val digits = toAsciiDigits(rawPhone).filter { it.isDigit() }
        return when {
            digits.startsWith("880") && digits.length >= 13 -> digits
            digits.startsWith("01") && digits.length == 11 -> "88$digits"
            digits.startsWith("1") && digits.length == 10 -> "880$digits"
            else -> digits
        }
    }

    fun cleanPhoneNumber(rawPhone: String): String {
        val ascii = toAsciiDigits(rawPhone).trim()
        val hasPlus = ascii.startsWith("+")
        val digits = ascii.filter { it.isDigit() }
        return if (hasPlus) "+$digits" else digits
    }

    fun formatIsoDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US)
        return sdf.format(Date(epochMillis))
    }
}
